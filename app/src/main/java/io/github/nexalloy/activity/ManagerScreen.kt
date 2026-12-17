package io.github.nexalloy.activity

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import io.github.neoruaa.glasmio.scaffold.GlasmioScaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.libxposed.service.XposedService
import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.*
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.Patch
import io.github.nexalloy.R
import io.github.nexalloy.appPatchConfigurations
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

private sealed interface ManagerSubRoute {
    data object Main : ManagerSubRoute
    data class AppDetail(val info: AppPatchInfo, val highlightPatch: String? = null) : ManagerSubRoute
    data object About : ManagerSubRoute
}

private val SubRouteSaver = Saver<ManagerSubRoute, String>(
    save = { route ->
        when (route) {
            ManagerSubRoute.Main -> "main"
            ManagerSubRoute.About -> "about"
            is ManagerSubRoute.AppDetail -> "detail:${route.info.packageName}\n${route.highlightPatch.orEmpty()}"
        }
    },
    restore = { raw ->
        when {
            raw == "about" -> ManagerSubRoute.About
            raw.startsWith("detail:") -> {
                val payload = raw.removePrefix("detail:")
                val sep = payload.indexOf('\n')
                val pkg = if (sep >= 0) payload.substring(0, sep) else payload
                val patch = if (sep >= 0 && sep + 1 < payload.length) payload.substring(sep + 1) else null
                val info = appPatchConfigurations.find { it.packageName == pkg }
                if (info != null) ManagerSubRoute.AppDetail(info, patch) else ManagerSubRoute.Main
            }
            else -> ManagerSubRoute.Main
        }
    },
)

internal data class SessionEdits(
    val modified: Set<String> = emptySet(),
    val pending: Set<String> = emptySet(),
) {
    fun saved(pkg: String) = SessionEdits(modified + pkg, pending + pkg)
    fun dismiss(pkg: String) = copy(pending = pending - pkg)
    fun dismissAll() = copy(pending = emptySet())
}

private val SessionEditsSaver = Saver<SessionEdits, ArrayList<ArrayList<String>>>(
    save = { arrayListOf(ArrayList(it.modified), ArrayList(it.pending)) },
    restore = { SessionEdits(it[0].toSet(), it[1].toSet()) },
)

private const val ManagerTabCount = 3

@Composable
internal fun ManagerRoot(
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
    val serviceApiVersion = serviceInfo?.apiVersion?.takeIf { it > 0 }
    var totalPatches by remember { mutableIntStateOf(0) }
    val searchReady = produceState(initialValue = false) {
        // Publish the count first. Racing two warmups can initialize the same
        // patch providers twice while the first page is being drawn.
        totalPatches = withContext(Dispatchers.Default) {
            appPatchConfigurations.sumOf { visiblePatches(it).size }
        }
        withContext(Dispatchers.Default) { catalogSearchIndex.values.forEach { it.patches } }
        value = true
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

    var subRoute by rememberSaveable(stateSaver = SubRouteSaver) { mutableStateOf<ManagerSubRoute>(ManagerSubRoute.Main) }
    var edits by rememberSaveable(stateSaver = SessionEditsSaver) { mutableStateOf(SessionEdits()) }
    val catalogSort = uiPrefs.effectiveCatalogSort()
    var appsFilterIndex by rememberSaveable { mutableIntStateOf(0) }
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

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { ManagerTabCount })
    val pagerFling = PagerDefaults.flingBehavior(pagerState, snapAnimationSpec = ManagerPagerSpring)
    val mainState = rememberSaveableStateHolder()
    var searchRequest by rememberSaveable { mutableIntStateOf(0) }
    var tabNavigation by remember { mutableStateOf<Job?>(null) }
    fun navigateToTab(target: Int, focusSearch: Boolean = false) {
        subRoute = ManagerSubRoute.Main
        tabNavigation?.cancel()
        tabNavigation = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (pagerState.currentPage != target || pagerState.isScrollInProgress || pagerState.currentPageOffsetFraction != 0f) {
                pagerState.animateManagerPage(target)
            }
            // Let the pager finish before the IME begins resizing the window.
            // Cancelling navigation also cancels the pending focus request.
            if (focusSearch && pagerState.settledPage == target && subRoute == ManagerSubRoute.Main) {
                searchRequest++
            }
        }
    }

    val toggleQuickDark: () -> Unit = {
        val nextTheme = if (isDark) ForkAlloyThemeMode.Light else ForkAlloyThemeMode.Dark
        onUpdatePrefs(uiPrefs.copy(themeMode = nextTheme))
    }

    BackHandler(enabled = true) {
        when {
            subRoute != ManagerSubRoute.Main -> subRoute = ManagerSubRoute.Main
            pagerState.currentPage != 0 || pagerState.isScrollInProgress || tabNavigation?.isActive == true -> navigateToTab(0)
            else -> onExitRoot()
        }
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = subRoute,
            transitionSpec = {
                val enteringSub = targetState != ManagerSubRoute.Main
                if (enteringSub) {
                    (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(240)) { -it / 6 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(tween(240)) { -it / 5 } + fadeIn(tween(200))) togetherWith
                        (slideOutHorizontally(tween(240)) { it / 3 } + fadeOut(tween(180)))
                }
            },
            label = "manager_root_route",
        ) { currentRoute ->
            when (currentRoute) {
                is ManagerSubRoute.AppDetail -> DetailLayer("detail", uiPrefs.swipeBack, { subRoute = ManagerSubRoute.Main }) {
                    ManagerPatchDetailScreen(
                        info = currentRoute.info,
                        highlightPatch = currentRoute.highlightPatch,
                        service = service,
                        serviceInfo = serviceInfo,
                        restartPending = currentRoute.info.packageName in edits.pending,
                        onRestartPendingChange = { pending ->
                            val pkg = currentRoute.info.packageName
                            edits = if (pending) edits.saved(pkg) else edits.dismiss(pkg)
                        },
                        onNavigateBack = { subRoute = ManagerSubRoute.Main },
                    )
                }

                ManagerSubRoute.About -> DetailLayer("about", uiPrefs.swipeBack, { subRoute = ManagerSubRoute.Main }) {
                    ManagerAboutScreen(
                        service = service,
                        totalPatches = totalPatches,
                        versionLabel = versionLabel,
                        buildStamp = buildStamp,
                        onOpenUrl = onOpenUrl,
                        onNavigateBack = { subRoute = ManagerSubRoute.Main },
                    )
                }

                ManagerSubRoute.Main -> mainState.SaveableStateProvider("main") {
                    val dockPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 90.dp
                    val transitionRunning = transition.isRunning || transition.currentState != transition.targetState
                    val pageScrolling = pagerState.isScrollInProgress
                    var adjacentTabsReady by remember { mutableStateOf(false) }
                    // KernelSU prepares the other tabs after the first settled frame.
                    // Keep the preload while this route is alive and skip it in Lite.
                    LaunchedEffect(transitionRunning, pageScrolling, liteActive) {
                        if (!liteActive && !transitionRunning && !pageScrolling && !adjacentTabsReady) {
                            withFrameNanos { }
                            adjacentTabsReady = true
                        }
                    }
                    val dockBackdrop = if (LocalStudio.current.glass) rememberLayerBackdrop() else null
                    val liveDockSource = if (dockBackdrop == null) Modifier else Modifier.glassBackdropSource(dockBackdrop)
                    Box(Modifier.fillMaxSize()) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize().then(liveDockSource).managerPager(pagerState, uiPrefs.pagerMode),
                            key = { studioPages[it] },
                            beyondViewportPageCount = if (adjacentTabsReady && !liteActive) ManagerTabCount - 1 else 0,
                            overscrollEffect = null,
                            userScrollEnabled = uiPrefs.pagerMode == 0,
                            pageNestedScrollConnection = if (uiPrefs.pagerMode == 1) ManagerPagerNestedScroll
                                else PagerDefaults.pageNestedScrollConnection(pagerState, Orientation.Horizontal),
                            flingBehavior = pagerFling,
                        ) { page ->
                            val active by remember(pagerState, page) {
                                derivedStateOf { pagerState.settledPage == page }
                            }
                            CompositionLocalProvider(LocalStudioAnimations provides (active && subRoute == ManagerSubRoute.Main)) {
                                StudioPage(studioPages[page]) {
                                    when (page) {
                                        0 ->
                                            GlassHome(
                                                active = service != null, api = serviceApiVersion,
                                                installed = nonNullInstalled.size, supported = appPatchConfigurations.size,
                                                total = totalPatches, version = versionLabel, dark = isDark,
                                                bottom = dockPadding,
                                                pending = edits.pending,
                                                dismiss = { edits = edits.dismissAll() },
                                                wallpaper = { showWallpaperSheet = true },
                                                toggleTheme = toggleQuickDark, refresh = refreshInstalled,
                                                about = { subRoute = ManagerSubRoute.About },
                                                diagnostics = { showDiagnosticsSheet = true },
                                                openApps = { installedOnly ->
                                                    appsFilterIndex = if (installedOnly && nonNullInstalled.isNotEmpty()) 1 else 0
                                                    navigateToTab(1)
                                                },
                                            )
                                        1 -> ManagerAppsTab(
                                            searchRequest = searchRequest,
                                            searchReady = searchReady,
                                            nonNullInstalled = nonNullInstalled,
                                            modifiedPackages = edits.modified,
                                            pendingRestarts = edits.pending,
                                            serviceInfo = serviceInfo,
                                            gridLayout = uiPrefs.gridLayout,
                                            sortMode = catalogSort,
                                            filterIndex = appsFilterIndex,
                                            bottomPadding = dockPadding,
                                            onFilterIndexChange = { appsFilterIndex = it },
                                            onSortModeChange = { nextSort ->
                                                onUpdatePrefs(uiPrefs.withCatalogSort(nextSort))
                                            },
                                            onToggleLayout = {
                                                onUpdatePrefs(uiPrefs.copy(gridLayout = !uiPrefs.gridLayout))
                                            },
                                            onRefreshInstalled = refreshInstalled,
                                            onDismissRestarts = { edits = edits.dismissAll() },
                                            onOpenApp = { info, patchName ->
                                                subRoute = ManagerSubRoute.AppDetail(info, patchName)
                                            },
                                        )

                                        else -> ManagerSettingsTab(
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
                                            bottomPadding = dockPadding,
                                            onUpdatePrefs = onUpdatePrefs,
                                            onHideIconChange = onHideIconChange,
                                            onCheckUpdate = onCheckUpdate,
                                            onRefreshInstalled = refreshInstalled,
                                            onOpenWallpaper = { showWallpaperSheet = true },
                                            onOpenDiagnostics = { showDiagnosticsSheet = true },
                                            onOpenAbout = { subRoute = ManagerSubRoute.About },
                                        )
                                    }
                                }
                            }
                        }
                        GlasmioBackdropProvider(dockBackdrop ?: LocalGlassBackdrop.current) {
                            NavigationDock(
                                pagerState, { navigateToTab(it) },
                                search = {
                                    appsFilterIndex = 0
                                    navigateToTab(1, focusSearch = true)
                                },
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }
            }
        }

        ManagerWallpaperSheet(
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

        ManagerDiagnosticsSheet(
            show = showDiagnosticsSheet,
            serviceInfo = serviceInfo,
            installedPackages = nonNullInstalled.keys,
            onRefreshServiceInfo = onRefreshServiceInfo,
            onDismissRequest = { showDiagnosticsSheet = false },
        )
    }
}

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

internal fun deviceDisplayName(): String {
    val brand = Build.BRAND.orEmpty().trim()
    val model = Build.MODEL.orEmpty().trim()
    return when {
        model.isEmpty() -> brand.ifEmpty { "Android" }
        brand.isEmpty() || model.startsWith(brand, ignoreCase = true) -> model
        else -> "${brand.replaceFirstChar { it.uppercase(Locale.ROOT) }} $model"
    }
}

@Composable
private fun ManagerAppsTab(
    searchRequest: Int,
    searchReady: androidx.compose.runtime.State<Boolean>,
    nonNullInstalled: Map<String, String>,
    modifiedPackages: Set<String>,
    pendingRestarts: Set<String>,
    serviceInfo: ForkAlloyServiceInfo? = null,
    gridLayout: Boolean,
    sortMode: ForkAlloyCatalogSort,
    filterIndex: Int,
    bottomPadding: Dp,
    onFilterIndexChange: (Int) -> Unit,
    onSortModeChange: (ForkAlloyCatalogSort) -> Unit,
    onToggleLayout: () -> Unit,
    onRefreshInstalled: () -> Unit,
    onDismissRestarts: () -> Unit,
    onOpenApp: (AppPatchInfo, String?) -> Unit,
) {
    val context = LocalContext.current
    var searchState by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val query by remember { derivedStateOf { searchState.text.trim() } }
    var showSortSheet by remember { mutableStateOf(false) }

    val selectedFilter = ForkAlloyCatalogFilter.entries[filterIndex.coerceIn(0, ForkAlloyCatalogFilter.entries.lastIndex)]
    val index = catalogSearchIndex
    val catalog = remember(nonNullInstalled, sortMode, selectedFilter, index) {
        sortAndFilterApps(
            apps = appPatchConfigurations,
            installedVersions = nonNullInstalled,
            sort = sortMode,
            filter = selectedFilter,
        ).map(index::getValue)
    }
    val terms = remember(query) { searchTerms(query) }
    val displayedApps = remember(catalog, terms) {
        catalog.mapNotNull { if (it.matches(terms)) it.app else null }
    }
    // A cold search must not wait on an index being built on a worker thread.
    val awaitingIndex = shouldSearchPatches(terms) && !searchReady.value
    val patchMatches = remember(catalog, terms, awaitingIndex) {
        if (awaitingIndex) emptyList() else matchingPatches(catalog, terms)
    }
    val gridRows = remember(displayedApps, gridLayout) { if (gridLayout) displayedApps.chunked(2) else emptyList() }
    val availCount = (appPatchConfigurations.size - nonNullInstalled.size).coerceAtLeast(0)
    val filterCounts = listOf(
        stringResource(R.string.fa_filter_all_count, appPatchConfigurations.size),
        stringResource(R.string.fa_filter_installed_count, nonNullInstalled.size),
        stringResource(R.string.fa_filter_available_count, availCount),
    )

    val background = Color.Transparent
    GlasmioScaffold(
        containerColor = background,
        topBar = {
            GlasmioTopBar(
                modifier = Modifier.statusBarsPadding(),
                title = stringResource(R.string.fa_nav_apps),
                actions = {
                    GlasmioIconButton(onClick = onToggleLayout) {
                        SfIcon(
                            systemName = if (gridLayout) "list.bullet" else "square.grid.2x2",
                            contentDescription = stringResource(if (gridLayout) R.string.fa_cd_list_view else R.string.fa_cd_grid_view),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    GlasmioIconButton(onClick = { showSortSheet = true }) {
                        SfIcon("arrow.up.arrow.down", contentDescription = stringResource(R.string.fa_cd_sort_apps), tint = MaterialTheme.colorScheme.onSurface)
                    }
                    GlasmioIconButton(onClick = onRefreshInstalled) {
                        SfIcon("arrow.clockwise", contentDescription = stringResource(R.string.fa_cd_refresh), tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CatalogSearch(searchState, { searchState = it }, stringResource(R.string.fa_search_apps_hint), searchRequest)

                FilterSegments(filterCounts, filterIndex, onFilterIndexChange)
            }

            LazyColumn(
                modifier = Modifier
                    .graphicsLayer()
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(
                    top = 4.dp,
                    bottom = bottomPadding + 20.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (pendingRestarts.isNotEmpty()) {
                    item(key = "apps-modified", contentType = "banner") {
                        val firstPkg = pendingRestarts.first()
                        val firstName = remember(firstPkg) {
                            appPatchConfigurations.find { it.packageName == firstPkg }?.appName ?: firstPkg
                        }
                        ManagerPendingRestartCard(
                            title = if (pendingRestarts.size == 1) {
                                stringResource(R.string.fa_pending_restart_named, firstName)
                            } else {
                                stringResource(R.string.fa_pending_restart_many, pendingRestarts.size)
                            },
                            subtitle = stringResource(R.string.fa_pending_restart_subtitle),
                            actionLabel = stringResource(R.string.fa_action_app_info),
                            onAction = { openAndroidAppInfo(context, firstPkg) },
                            onDismiss = onDismissRestarts,
                        )
                    }
                }

                if (!awaitingIndex && displayedApps.isEmpty() && patchMatches.isEmpty()) {
                    item(key = "apps-empty", contentType = "empty") {
                        PanelCard {
                            ValueRow(
                                title = stringResource(R.string.fa_empty_no_apps_title),
                                summary = if (query.isNotEmpty()) {
                                    stringResource(R.string.fa_empty_no_apps_query)
                                } else {
                                    stringResource(R.string.fa_empty_no_apps_filter, appPatchConfigurations.size)
                                },
                                onClick = {
                                    searchState = TextFieldValue()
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
                                ManagerAppGridCard(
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
                        ManagerAppListCard(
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
                            style = GlasmioTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 6.dp, top = 6.dp),
                        )
                    }
                    items(
                        items = patchMatches,
                        key = { (app, p) -> "match:${app.packageName}:${p.name}" },
                        contentType = { "patch-match" },
                    ) { (app, patch) ->
                        Panel(Modifier.fillMaxWidth()) {
                            DisclosureRow(
                                title = patch.name,
                                summary = if (patch.description.isNotBlank()) "${app.appName} — ${patch.description}" else app.appName,
                                onClick = { onOpenApp(app, patch.name) },
                            )
                        }
                    }
                }
                // Only the tail needs extra scroll range. Keep the viewport stable
                // while the IME animates instead of measuring every visible row.
                item(key = "apps-ime", contentType = "inset") {
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime.exclude(WindowInsets.navigationBars)))
                }
            }
        }
    }

    ManagerSheet(
        show = showSortSheet,
        title = stringResource(R.string.fa_sort_apps_title),
        onDismissRequest = { showSortSheet = false },
    ) {
        Panel(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            ForkAlloyCatalogSort.entries.forEach { mode ->
                ValueRow(
                    title = stringResource(mode.labelRes),
                    endActions = {
                        if (mode == sortMode) {
                            SfIcon(
                                "checkmark",
                                contentDescription = stringResource(R.string.fa_cd_selected),
                                tint = MaterialTheme.colorScheme.primary,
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
internal fun PanelCard(content: @Composable ColumnScope.() -> Unit) {
    StudioCard(Modifier.fillMaxWidth()) { GlasmioGroupedList(framed = false, content = content) }
}

@Composable
private fun ManagerAppListCard(
    info: AppPatchInfo,
    context: Context,
    installedVersion: String?,
    modifiedInSession: Boolean,
    unscoped: Boolean = false,
    onClick: () -> Unit,
) {
    val icon = if (installedVersion != null) rememberAppIcon(context, info.packageName) else null
    val count = remember(info.packageName) { visiblePatches(info).size }
    val isInstalled = installedVersion != null

    Panel(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        id = "app:${info.packageName}",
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
                    style = GlasmioTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isInstalled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = info.packageName,
                    style = GlasmioTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (count == 1) stringResource(R.string.fa_patch_count_one)
                        else stringResource(R.string.fa_patch_count_many, count),
                    style = GlasmioTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when {
                    modifiedInSession -> ManagerTagPill(stringResource(R.string.fa_pill_edited), Color(0xFFD97706), maxWidth = 104.dp)
                    unscoped && isInstalled -> ManagerTagPill(stringResource(R.string.fa_scope_pill_off), Color(0xFFD97706), maxWidth = 104.dp)
                    installedVersion != null -> ManagerTagPill("v${shortVersion(installedVersion)}", MaterialTheme.colorScheme.primary, maxWidth = 104.dp)
                    else -> Unit
                }
                SfIcon(
                    systemName = "chevron.right",
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ManagerAppGridCard(
    info: AppPatchInfo,
    context: Context,
    installedVersion: String?,
    modifiedInSession: Boolean,
    unscoped: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icon = if (installedVersion != null) rememberAppIcon(context, info.packageName) else null
    val count = remember(info.packageName) { visiblePatches(info).size }
    val isInstalled = installedVersion != null

    Panel(
        modifier = modifier.heightIn(min = 118.dp),
        onClick = onClick,
        id = "app:${info.packageName}",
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
                    modifiedInSession -> ManagerTagPill(stringResource(R.string.fa_pill_edited), Color(0xFFD97706))
                    unscoped && isInstalled -> ManagerTagPill(stringResource(R.string.fa_scope_pill_off), Color(0xFFD97706))
                    isInstalled -> ManagerTagPill(stringResource(R.string.fa_pill_on), MaterialTheme.colorScheme.primary)
                }
            }
            Text(
                text = info.appName,
                style = GlasmioTheme.typography.headlineSmall,
                color = if (isInstalled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    installedVersion != null -> "v${shortVersion(installedVersion)} · $count"
                    count == 1 -> stringResource(R.string.fa_patch_count_one)
                    else -> stringResource(R.string.fa_patch_count_many, count)
                },
                style = GlasmioTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ManagerPatchDetailScreen(
    info: AppPatchInfo,
    highlightPatch: String?,
    service: XposedService?,
    serviceInfo: ForkAlloyServiceInfo? = null,
    restartPending: Boolean? = null,
    onRestartPendingChange: ((Boolean) -> Unit)? = null,
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext ?: context }
    val listState: LazyListState = rememberLazyListState()
    val patches = remember(info.packageName) { visiblePatches(info) }
    val appIcon = rememberAppIcon(context, info.packageName)
    val installedVersion by produceState<String?>(initialValue = null, info.packageName) {
        value = withContext(Dispatchers.IO) { installedVersionName(appContext, info.packageName) }
    }
    val isInstalled = installedVersion != null

    var remotePrefs by remember(service, info.packageName) { mutableStateOf<SharedPreferences?>(null) }
    val states = remember(info.packageName) { mutableStateMapOf<String, Boolean>() }
    var filterIndex by rememberSaveable(info.packageName) { mutableIntStateOf(0) }
    var searchState by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val query by remember { derivedStateOf { searchState.text.trim() } }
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
            val values = runCatching { prefs?.all }.getOrNull()
            val initial = patches.associate { p -> p.name to (values?.get(p.name) as? Boolean ?: p.use) }
            prefs.takeIf { values != null } to initial
        }
        remotePrefs = loaded.first
        states.clear()
        states.putAll(loaded.second)
    }

    val currentRemotePrefs by rememberUpdatedState(remotePrefs)
    val currentPendingChange by rememberUpdatedState(onRestartPendingChange)
    // The standalone activity owns its own reminder. In the manager the parent
    // owns it, separately from the Edited badge that survives dismissal.
    val setPending = remember(info.packageName) {
        { pending: Boolean ->
            val update = currentPendingChange
            if (update == null) localModified = pending else update(pending)
        }
    }
    val canEdit = service != null && remotePrefs != null
    val readOnlyMsg = stringResource(R.string.fa_detail_preview_readonly)
    val scopeApprovedTemplate = stringResource(R.string.fa_scope_request_approved)
    val scopeFailedMsg = stringResource(R.string.fa_scope_request_failed)
    var scopeBusy by remember(info.packageName) { mutableStateOf(false) }

    val saveFailed = stringResource(R.string.fa_save_failed)
    fun saveChanges(changes: Map<String, Boolean>) {
        val prefs = currentRemotePrefs
        if (prefs == null) {
            Toast.makeText(context, readOnlyMsg, Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val editor = prefs.edit()
            changes.forEach { (name, value) -> editor.putBoolean(name, value) }
            editor.apply()
        } catch (_: Exception) {
            Toast.makeText(context, saveFailed, Toast.LENGTH_SHORT).show()
            return
        }
        states.putAll(changes)
        setPending(true)
        vibrateTick(appContext)
    }
    val setPatch: (String, Boolean) -> Unit = { name, enabled -> saveChanges(mapOf(name to enabled)) }
    fun setAll(enabled: Boolean) = saveChanges(patches.associate { it.name to enabled })
    fun restoreDefaults() = saveChanges(patches.associate { it.name to it.use })

    val enabledCount by remember(patches, states) {
        derivedStateOf { patches.count { states[it.name] ?: it.use } }
    }
    val searchIndex = remember(info) { catalogSearchIndex[info] ?: SearchableApp(info) }
    val searchResults = remember(query, patches, searchIndex) {
        if (query.isEmpty()) patches else {
            val terms = searchTerms(query)
            searchIndex.patches.mapNotNull { if (it.matches(terms)) it.patch else null }
        }
    }
    val filteredPatches by remember(searchResults, states) {
        derivedStateOf {
            val filter = filterIndex
            if (filter == 0) searchResults else searchResults.filter { patch ->
                (states[patch.name] ?: patch.use) == (filter == 1)
            }
        }
    }

    val showPending = canEdit && (restartPending ?: localModified)
    LaunchedEffect(highlightPatch, patches) {
        if (!highlightPatch.isNullOrBlank()) {
            val idx = patches.indexOfFirst { it.name.equals(highlightPatch, ignoreCase = true) }
            if (idx >= 0) {
                filterIndex = 0
                searchState = TextFieldValue()
                val headerCount = 1 + (if (!canEdit) 1 else 0) + (if (showPending) 1 else 0) + (if (patches.size >= 6) 1 else 0) + (if (patches.size >= 4) 1 else 0)
                listState.animateScrollToItem(headerCount + idx)
            }
        }
    }

    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val background = Color.Transparent
    GlasmioScaffold(
        modifier = Modifier,
        containerColor = background,
        topBar = {
            GlasmioTopBar(
                modifier = Modifier.statusBarsPadding(),
                title = info.appName,
                navigation = {
                    GlasmioIconButton(onClick = onNavigateBack) {
                        SfIcon("chevron.left", contentDescription = stringResource(R.string.fa_cd_back), tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
                actions = {
                    GlasmioIconButton(onClick = { showDetailsSheet = true }) {
                        SfIcon("info.circle", contentDescription = stringResource(R.string.fa_action_app_info), tint = MaterialTheme.colorScheme.onSurface)
                    }
                    GlasmioIconButton(onClick = { showBulkSheet = true }) {
                        SfIcon("ellipsis", contentDescription = stringResource(R.string.fa_cd_actions), tint = MaterialTheme.colorScheme.onSurface)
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
                .padding(top = innerPadding.calculateTopPadding())
                .clipToBounds()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "detail-summary", contentType = "summary") {
                PanelCard {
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
                                        style = GlasmioTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (!canEdit) ManagerTagPill(stringResource(R.string.fa_state_preview_pill), Color(0xFFD97706))
                                }
                                Text(
                                    text = if (isInstalled) {
                                        "v$installedVersion · ${stringResource(info.dexSource.displayLabelRes())}"
                                    } else {
                                        stringResource(R.string.fa_detail_not_installed_pkg, info.packageName)
                                    },
                                    style = GlasmioTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                    ActionButton(
                                        text = stringResource(R.string.fa_action_launch_app),
                                        onClick = { openLaunchableApp(context, info.packageName) },
                                    )
                                    ActionButton(
                                        text = stringResource(R.string.fa_action_app_info),
                                        onClick = { openAndroidAppInfo(context, info.packageName) },
                                    )
                                }
                                if (serviceInfo != null) {
                                    val inScope = info.packageName in serviceInfo.scope
                                    ActionButton(
                                        text = stringResource(if (inScope) R.string.fa_scope_remove else R.string.fa_scope_request),
                                        enabled = !scopeBusy,
                                        onClick = {
                                            scopeBusy = true
                                            if (inScope) {
                                                SettingApplication.removeScopeFor(info.packageName) { removed ->
                                                    scopeBusy = false
                                                    if (!removed) {
                                                        Toast.makeText(appContext, scopeFailedMsg, Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            } else {
                                                SettingApplication.requestScopeFor(info.packageName) { approved, err ->
                                                    scopeBusy = false
                                                    Toast.makeText(
                                                        appContext,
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

                    }
                }
            }

            if (!canEdit) {
                item(key = "detail-preview-banner", contentType = "banner") {
                    val amber = Color(0xFFD97706)
                    Panel(
                        modifier = Modifier.fillMaxWidth(),
                        colors = amber.copy(alpha = 0.12f),
                    ) {
                        ValueRow(
                            title = stringResource(R.string.fa_status_preview),
                            summary = readOnlyMsg,
                            startAction = { ManagerPrefIcon("lock", tint = amber) },
                        )
                    }
                }
            }

            if (showPending) {
                item(key = "detail-pending", contentType = "banner") {
                    ManagerPendingRestartCard(
                        title = stringResource(R.string.fa_detail_force_stop_title),
                        subtitle = if (isInstalled) {
                            stringResource(R.string.fa_detail_changes_saved_installed, info.appName)
                        } else {
                            stringResource(R.string.fa_detail_changes_saved_uninstalled, info.appName)
                        },
                        actionLabel = stringResource(if (isInstalled) R.string.fa_action_app_info else R.string.fa_action_ok),
                        onAction = {
                            if (isInstalled) openAndroidAppInfo(context, info.packageName)
                            else setPending(false)
                        },
                        onDismiss = { setPending(false) },
                    )
                }
            }

            if (patches.size >= 6) {
                item(key = "detail-search", contentType = "search") {
                    CatalogSearch(searchState, { searchState = it }, stringResource(R.string.fa_detail_filter_hint, patches.size))
                }
            }

            if (patches.size >= 4) {
                item(key = "detail-filters", contentType = "chips") {
                    FilterSegments(
                        listOf(
                            stringResource(R.string.fa_filter_all_count, patches.size),
                            stringResource(R.string.fa_detail_chip_on, enabledCount),
                            stringResource(R.string.fa_detail_chip_off, patches.size - enabledCount),
                        ),
                        filterIndex,
                    ) { filterIndex = it }
                }
            }

            if (filteredPatches.isEmpty()) {
                item(key = "detail-empty", contentType = "empty") {
                    PanelCard {
                        ValueRow(
                            title = stringResource(R.string.fa_detail_empty_title),
                            summary = stringResource(R.string.fa_detail_empty_summary),
                            onClick = {
                                searchState = TextFieldValue()
                                filterIndex = 0
                            },
                        )
                    }
                }
            } else {
                items(items = filteredPatches, key = { it.name }, contentType = { "manager-patch-card" }) { patch ->
                    ManagerPatchRowCard(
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
                    style = GlasmioTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        PatchActionSheet(
            show = showBulkSheet,
            title = stringResource(R.string.fa_detail_actions_title),
            onDismissRequest = { showBulkSheet = false },
        ) {
            Panel(Modifier.fillMaxWidth()) {
                DisclosureRow(
                    title = stringResource(R.string.fa_detail_enable_all),
                    enabled = canEdit,
                    startAction = { ManagerPrefIcon("checkmark") },
                    onClick = { showBulkSheet = false; setAll(true) },
                )
                DisclosureRow(
                    title = stringResource(R.string.fa_detail_restore_defaults),
                    enabled = canEdit,
                    startAction = { ManagerPrefIcon("arrow.counterclockwise") },
                    onClick = { showBulkSheet = false; confirmBulkAction = "reset" },
                )
                if (isInstalled) {
                    DisclosureRow(
                        title = stringResource(R.string.fa_action_launch_app),
                        startAction = { ManagerPrefIcon("square.grid.2x2") },
                        onClick = { showBulkSheet = false; openLaunchableApp(context, info.packageName) },
                    )
                    DisclosureRow(
                        title = stringResource(R.string.fa_detail_open_app_info),
                        startAction = { ManagerPrefIcon("info.circle") },
                        onClick = { showBulkSheet = false; openAndroidAppInfo(context, info.packageName) },
                    )
                }
                DisclosureRow(
                    title = stringResource(R.string.fa_detail_disable_all),
                    enabled = canEdit,
                    startAction = { ManagerPrefIcon("xmark") },
                    onClick = { showBulkSheet = false; confirmBulkAction = "disable" },
                )
            }
        }

        ManagerAlert(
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
                ActionButton(
                    text = stringResource(R.string.fa_action_cancel),
                    onClick = { confirmBulkAction = null },
                    modifier = Modifier.weight(1f),
                )
                ActionButton(
                    text = stringResource(if (confirmBulkAction == "disable") R.string.fa_detail_disable_all else R.string.fa_action_restore),
                    onClick = {
                        if (confirmBulkAction == "disable") setAll(false) else restoreDefaults()
                        confirmBulkAction = null
                    },
                    emphasis = GlassEmphasis.Prominent,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        val detail = inspectedPatch
        ManagerSheet(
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
                    PanelCard {
                        ToggleRow(
                            title = stringResource(R.string.fa_sheet_enabled_for, info.appName),
                            checked = active,
                            enabled = canEdit,
                            onCheckedChange = { setPatch(detail.name, it) },
                        )
                        ValueRow(
                            title = stringResource(R.string.fa_sheet_default_state),
                            summary = stringResource(if (detail.use) R.string.fa_sheet_default_on else R.string.fa_sheet_default_off),
                        )
                    }
                    if (detail.description.isNotBlank()) {
                        PanelCard {
                            Text(
                                text = detail.description,
                                style = GlasmioTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
        }

        ManagerSheet(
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
                PanelCard {
                    ValueRow(title = stringResource(R.string.fa_sheet_package), summary = info.packageName)
                    ValueRow(
                        title = stringResource(R.string.fa_sheet_status),
                        summary = if (isInstalled) {
                            stringResource(R.string.fa_sheet_status_installed, installedVersion.orEmpty())
                        } else {
                            stringResource(R.string.fa_sheet_status_not_installed)
                        },
                    )
                    ValueRow(title = stringResource(R.string.fa_sheet_enabled_patches), summary = "$enabledCount / ${patches.size}")
                    ValueRow(title = stringResource(R.string.fa_sheet_dex_loader), summary = stringResource(info.dexSource.displayLabelRes()))
                    ValueRow(
                        title = stringResource(R.string.fa_sheet_lsposed_service),
                        summary = stringResource(if (service != null) R.string.fa_state_connected else R.string.fa_sheet_lsposed_preview),
                    )
                    if (serviceInfo != null) {
                        val inScope = info.packageName in serviceInfo.scope
                        ValueRow(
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
                        ActionButton(
                            text = stringResource(R.string.fa_action_launch_app),
                            onClick = {
                                showDetailsSheet = false
                                openLaunchableApp(context, info.packageName)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        GlasmioButton(
                            onClick = {
                                showDetailsSheet = false
                                openAndroidAppInfo(context, info.packageName)
                            },
                            modifier = Modifier.weight(1f),
                            emphasis = GlassEmphasis.Prominent,
                        ) {
                            Text(stringResource(R.string.fa_detail_open_app_info), color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManagerSettingsTab(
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
    val connectionRequired = stringResource(R.string.fa_status_activate_prompt)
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
                            ForkAlloyConfigBackup.readBackup(it)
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

    val fontLabels = ForkAlloyFontStyle.entries.map { stringResource(it.labelRes) }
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

    val background = Color.Transparent
    GlasmioScaffold(
        containerColor = background,
        topBar = {
            GlasmioTopBar(
                modifier = Modifier.statusBarsPadding(),
                title = stringResource(R.string.fa_nav_settings),
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .clipToBounds()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(
                top = 10.dp,
                bottom = bottomPadding + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "studio") { StudioControls(uiPrefs, liteActive, onUpdatePrefs) }
            // Card 1: Module & Updates (KernelSU top-card style)
            item(key = "manager-settings-module", contentType = "settings-card") {
                PanelCard {
                    ValueRow(
                        title = stringResource(R.string.fa_sheet_lsposed_service),
                        summary = stringResource(
                            if (service != null) R.string.fa_settings_lsposed_active_summary
                            else R.string.module_not_activated_summary,
                        ),
                        startAction = { ManagerPrefIcon(if (service != null) "checkmark" else "lock") },
                        endActions = {
                            ManagerTagPill(
                                text = when {
                                    serviceApiVersion != null -> "API v$serviceApiVersion"
                                    service != null -> stringResource(R.string.fa_state_active_pill)
                                    else -> stringResource(R.string.fa_state_preview_pill)
                                },
                                color = if (service != null) MaterialTheme.colorScheme.primary else Color(0xFFD97706),
                            )
                        },
                    )
                    ToggleRow(
                        title = stringResource(R.string.hide_icon_title),
                        summary = stringResource(R.string.hide_icon_summary),
                        startAction = { ManagerPrefIcon("eye.slash") },
                        checked = isIconHidden,
                        onCheckedChange = onHideIconChange,
                    )
                    ToggleRow(
                        title = stringResource(R.string.disable_auto_check_update_title),
                        summary = stringResource(R.string.fa_settings_disable_auto_update_summary),
                        startAction = { ManagerPrefIcon("arrow.triangle.2.circlepath") },
                        checked = uiPrefs.disableAutoCheckUpdate,
                        onCheckedChange = { onUpdatePrefs(uiPrefs.copy(disableAutoCheckUpdate = it)) },
                    )
                    DisclosureRow(
                        title = stringResource(R.string.fa_action_check_updates),
                        summary = buildStamp,
                        startAction = { ManagerPrefIcon("arrow.triangle.2.circlepath") },
                        endActions = {
                            ManagerTagPill("v${BuildConfig.VERSION_NAME}", MaterialTheme.colorScheme.primary)
                        },
                        onClick = onCheckUpdate,
                    )
                }
            }

            // Card 2: Layout, Font, Theme, Accent & Low-End Performance
            item(key = "manager-settings-ui", contentType = "settings-card") {
                PanelCard {
                    DisclosureRow(
                        title = stringResource(R.string.fa_wallpaper_title),
                        summary = wallpaperSummaryLabel(uiPrefs),
                        startAction = { ManagerPrefIcon("photo") },
                        onClick = onOpenWallpaper,
                    )
                    ChoiceRow(
                        title = stringResource(R.string.fa_settings_typography),
                        summary = stringResource(R.string.fa_settings_typography_summary),
                        items = fontLabels,
                        selectedIndex = ForkAlloyFontStyle.entries.indexOf(uiPrefs.fontStyle),
                        startAction = { ManagerPrefIcon("textformat") },
                        onSelectedIndexChange = { idx ->
                            val picked = ForkAlloyFontStyle.entries.getOrElse(idx) { ForkAlloyFontStyle.HarmonyOs }
                            onUpdatePrefs(uiPrefs.copy(fontStyle = picked))
                        },
                    )
                    ChoiceRow(
                        title = stringResource(R.string.fa_settings_accent),
                        summary = stringResource(R.string.fa_settings_accent_summary),
                        items = accentLabels,
                        selectedIndex = selectedAccentIndex,
                        startAction = { ManagerPrefIcon("photo") },
                        onSelectedIndexChange = { idx ->
                            val argb = ForkAlloyAccentPresets.getOrElse(idx) { ForkAlloyAccentPresets.first() }.argb
                            onUpdatePrefs(uiPrefs.copy(accentArgb = argb))
                        },
                    )
                    ChoiceRow(
                        title = stringResource(R.string.fa_settings_rendering),
                        summary = performanceSummary,
                        items = perfLabels,
                        selectedIndex = ForkAlloyPerformanceMode.entries.indexOf(uiPrefs.performanceMode),
                        startAction = { ManagerPrefIcon("slider.horizontal.3") },
                        onSelectedIndexChange = { idx ->
                            val picked = ForkAlloyPerformanceMode.entries.getOrElse(idx) { ForkAlloyPerformanceMode.Auto }
                            onUpdatePrefs(uiPrefs.copy(performanceMode = picked))
                        },
                    )
                }
            }

            // Card 3: Apps Catalog
            item(key = "manager-settings-catalog", contentType = "settings-card") {
                PanelCard {
                    ChoiceRow(
                        title = stringResource(R.string.fa_settings_catalog_layout),
                        summary = stringResource(R.string.fa_settings_catalog_layout_summary),
                        items = catalogLayoutLabels,
                        selectedIndex = if (uiPrefs.gridLayout) 1 else 0,
                        startAction = { ManagerPrefIcon(if (uiPrefs.gridLayout) "square.grid.2x2" else "list.bullet") },
                        onSelectedIndexChange = { idx ->
                            onUpdatePrefs(uiPrefs.copy(gridLayout = idx == 1))
                        },
                    )
                    ToggleRow(
                        title = stringResource(R.string.fa_settings_installed_first),
                        summary = stringResource(R.string.fa_settings_installed_first_summary),
                        startAction = { ManagerPrefIcon("arrow.up.arrow.down") },
                        checked = uiPrefs.installedFirst,
                        onCheckedChange = { onUpdatePrefs(uiPrefs.withInstalledFirst(it)) },
                    )
                    DisclosureRow(
                        title = stringResource(R.string.fa_settings_scan_packages),
                        summary = stringResource(R.string.fa_settings_scan_summary, installedCount, appPatchConfigurations.size),
                        startAction = { ManagerPrefIcon("arrow.clockwise") },
                        onClick = onRefreshInstalled,
                    )
                }
            }

            // Card 4: Backup & Diagnostics
            item(key = "manager-settings-backup-diag", contentType = "settings-card") {
                PanelCard {
                    DisclosureRow(
                        title = stringResource(R.string.fa_backup_export),
                        summary = if (service == null) connectionRequired else stringResource(R.string.fa_backup_export_summary),
                        startAction = { ManagerPrefIcon("arrow.down.circle") },
                        onClick = {
                            if (latestService == null) {
                                Toast.makeText(context, connectionRequired, Toast.LENGTH_SHORT).show()
                                return@DisclosureRow
                            }
                            val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                            exportBackupLauncher.launch("forkalloy-backup-$stamp.json")
                        },
                    )
                    DisclosureRow(
                        title = stringResource(R.string.fa_backup_import),
                        summary = if (service == null) connectionRequired else stringResource(R.string.fa_backup_import_summary),
                        startAction = { ManagerPrefIcon("arrow.counterclockwise") },
                        onClick = {
                            if (latestService == null) {
                                Toast.makeText(context, connectionRequired, Toast.LENGTH_SHORT).show()
                                return@DisclosureRow
                            }
                            importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                    )
                    DisclosureRow(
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
                        startAction = { ManagerPrefIcon("square.3.layers.3d") },
                        onClick = onOpenDiagnostics,
                    )
                }
            }

            // Card 4: About (KernelSU bottom-row style)
            item(key = "manager-settings-about", contentType = "settings-card") {
                PanelCard {
                    DisclosureRow(
                        title = stringResource(R.string.fa_nav_about),
                        summary = "ForkAlloy v${BuildConfig.VERSION_NAME}",
                        startAction = { ManagerPrefIcon("info.circle") },
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }
}

@Composable
private fun ManagerAboutScreen(
    service: XposedService?,
    totalPatches: Int,
    versionLabel: String,
    buildStamp: String,
    onOpenUrl: (String) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val background = Color.Transparent
    GlasmioScaffold(
        modifier = Modifier,
        containerColor = background,
        topBar = {
            GlasmioTopBar(
                modifier = Modifier.statusBarsPadding(),
                title = stringResource(R.string.fa_nav_about),
                navigation = {
                    GlasmioIconButton(onClick = onNavigateBack) {
                        SfIcon("chevron.left", contentDescription = stringResource(R.string.fa_cd_back), tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .clipToBounds()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(
                top = 12.dp,
                bottom = bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "manager-about-hero", contentType = "about-hero") {
                PanelCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ManagerAppCrest(size = 74.dp)
                        Text(
                            text = "ForkAlloy",
                            style = GlasmioTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "v$versionLabel · $buildStamp",
                            style = GlasmioTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ManagerTagPill(stringResource(R.string.fa_about_apps_pill, appPatchConfigurations.size), MaterialTheme.colorScheme.primary)
                            ManagerTagPill(stringResource(R.string.fa_about_patches_pill, totalPatches), MaterialTheme.colorScheme.primary)
                            ManagerTagPill(
                                if (service != null) "LSPOSED" else stringResource(R.string.fa_state_preview_pill),
                                if (service != null) Color(0xFF28A745) else Color(0xFFD97706),
                            )
                        }
                    }
                }
            }

            item(key = "manager-about-resources", contentType = "about-card") {
                PanelCard {
                    DisclosureRow(
                        title = stringResource(R.string.fa_about_repo_title),
                        summary = "github.com/HiwaYoshihiro/ForkAlloy",
                        startAction = { ManagerPrefIcon("link") },
                        onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#readme") },
                    )
                    DisclosureRow(
                        title = "Morphe Patches",
                        summary = stringResource(R.string.fa_about_morphe_summary),
                        startAction = { ManagerPrefIcon("arrow.down.circle") },
                        onClick = { onOpenUrl("https://morphe.software") },
                    )
                    DisclosureRow(
                        title = stringResource(R.string.fa_about_licenses_title),
                        summary = stringResource(R.string.fa_about_licenses_summary),
                        startAction = { ManagerPrefIcon("info.circle") },
                        onClick = { onOpenUrl("https://github.com/HiwaYoshihiro/ForkAlloy#credits") },
                    )
                }
            }

            item(key = "manager-about-credits", contentType = "about-card") {
                PanelCard {
                    DisclosureRow(
                        title = "Glasmio",
                        summary = stringResource(R.string.fa_about_glasmio_summary),
                        startAction = { ManagerPrefIcon("square.3.layers.3d") },
                        onClick = { onOpenUrl("https://github.com/NEORUAA/Glasmio") },
                    )
                    DisclosureRow(
                        title = "Aster & KernelSU",
                        summary = stringResource(R.string.fa_about_aster_summary),
                        startAction = { ManagerPrefIcon("sidebar.left") },
                        onClick = { onOpenUrl("https://github.com/LyraVoid/Aster") },
                    )
                    DisclosureRow(
                        title = "NexAlloy / ChsBuffer & gnadgnaoh",
                        summary = stringResource(R.string.fa_about_nexalloy_summary),
                        startAction = { ManagerPrefIcon("square.grid.2x2") },
                        onClick = { onOpenUrl("https://github.com/NexAlloy/NexAlloy") },
                    )
                    DisclosureRow(
                        title = "LSPosed / libxposed",
                        summary = stringResource(R.string.fa_about_lsposed_summary),
                        startAction = { ManagerPrefIcon("lock") },
                        onClick = { onOpenUrl("https://github.com/LSPosed/LSPosed") },
                    )
                }
            }
        }
    }
}

@Composable
internal fun ManagerAppCrest(size: Dp) {
    val icon = rememberSelfAppIcon()
    val shape = remember(size) { RoundedCornerShape((size.value * 0.26f).dp) }
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer,
                    ),
                ),
            )
            .border(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), shape),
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
            SfIcon(
                systemName = "square.3.layers.3d",
                contentDescription = "ForkAlloy Logo",
                modifier = Modifier.size(size * 0.48f),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
internal fun ManagerPrefIcon(
    icon: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    SfIcon(
        systemName = icon,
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
    if (core.length <= 12) return core
    // Keep complete numeric components in the badge. The detail page has the full build.
    val parts = core.split('.', limit = 4)
    if (parts.size >= 3 && parts.take(2).all { it.isNotEmpty() && it.all(Char::isDigit) }) {
        val prefix = parts.take(3).joinToString(".")
        if (prefix.length <= 12) return prefix
        val majorMinor = parts.take(2).joinToString(".")
        if (majorMinor.length <= 12) return majorMinor
    }
    return core.take(11) + "…"
}

@Composable
internal fun ManagerTagPill(text: String, color: Color, maxWidth: Dp = Dp.Unspecified) {
    // A version like `18.6.3.1002251336-release-arm64-v8a` used to measure at its full intrinsic
    // width, which left the app name column at almost zero and clipped the row to "…". Cap the pill
    // and let the version ellipsize instead of the name.
    Box(
        modifier = Modifier
            .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = GlasmioTheme.typography.bodyLarge.fontFamily,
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
internal fun FilterSegments(labels: List<String>, selected: Int, select: (Int) -> Unit) {
    GlasmioSegmentedControl(
        items = labels.mapIndexed { index, label -> index to label },
        selected = selected, onSelected = select, modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ManagerPatchRowCard(
    patch: Patch,
    enabled: Boolean = true,
    checkedProvider: () -> Boolean,
    onToggle: (String, Boolean) -> Unit,
    onInspect: (Patch) -> Unit,
) {
    val checked = checkedProvider()
    Panel(
        modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.82f),
        id = "patch:${patch.name}",
        colors = if (checked && enabled) MaterialTheme.colorScheme.primary.copy(alpha = .09f) else Color.Transparent,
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
                    style = GlasmioTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (patch.description.isNotBlank()) {
                    Text(
                        text = patch.description,
                        style = GlasmioTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (patch.description.length > 52) {
                GlasmioIconButton(
                    onClick = { onInspect(patch) },
                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
                ) {
                    SfIcon(
                        "info.circle",
                        contentDescription = stringResource(R.string.fa_cd_details),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            GlasmioSwitch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = { onToggle(patch.name, it) },
            )
        }
    }
}

@Composable
internal fun ManagerPendingRestartCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
    val amber = Color(0xFFD97706)
    Panel(
        modifier = Modifier.fillMaxWidth(),
        colors = amber.copy(alpha = 0.14f),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SfIcon("arrow.clockwise", null, tint = amber, size = 20.dp)
                Text(title, Modifier.weight(1f), style = GlasmioTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold, color = GlasmioTheme.colors.content)
                if (onDismiss != null) {
                    GlasmioIconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                        SfIcon("xmark", stringResource(R.string.fa_cd_dismiss), size = 16.dp)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(subtitle, Modifier.weight(1f), style = GlasmioTheme.typography.bodySmall,
                    color = GlasmioTheme.colors.secondaryContent)
                ActionButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
private fun GlassWallpaper(
    dark: Boolean,
    slot: ForkAlloyWallpaperSlot?,
    revision: Long,
    crop: ForkAlloyWallpaperCrop,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(GlasmioTheme.colors.groupedBackground)) {
        if (slot != null && revision > 0L) {
            ForkAlloyWallpaper(isDark = dark, customSlot = slot, customRevision = revision, crop = crop)
            // Keep titles and system icons legible over high-contrast photographs.
            val veil = if (dark) Color(0x99090C16) else Color(0xA6F1F4FB)
            Box(Modifier.fillMaxSize().background(veil))
        }
    }
}

@Composable
private fun wallpaperSummaryLabel(uiPrefs: ForkAlloyUiPreferences): String = when {
    uiPrefs.separateDarkWallpaper && uiPrefs.customLightWallpaperRev > 0L && uiPrefs.customDarkWallpaperRev > 0L ->
        stringResource(R.string.fa_wallpaper_summary_custom_dual)
    uiPrefs.hasCustomWallpaper -> stringResource(R.string.fa_wallpaper_summary_custom)
    else -> stringResource(R.string.fa_wallpaper_default_background)
}

@Composable
private fun ManagerWallpaperSheet(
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
    var blur by remember(editingSlot, slotRevision, storedCrop.blurDp) { mutableFloatStateOf(storedCrop.blurDp) }
    var dim by remember(editingSlot, slotRevision, storedCrop.dim) { mutableFloatStateOf(storedCrop.dim) }
    fun currentCrop() = ForkAlloyWallpaperCrop(zoom, biasX, biasY, blur, dim).normalized()

    val slotHasImage = uiPrefs.hasCustomSlot(editingSlot)
    val previewIsDark = if (uiPrefs.separateDarkWallpaper) editingSlot == ForkAlloyWallpaperSlot.Dark else isDark
    val previewCustomSlot = when {
        slotHasImage -> editingSlot
        editingSlot == ForkAlloyWallpaperSlot.Dark && uiPrefs.hasCustomSlot(ForkAlloyWallpaperSlot.Light) -> ForkAlloyWallpaperSlot.Light
        else -> null
    }
    val previewRevision = previewCustomSlot?.let(uiPrefs::revisionFor) ?: 0L
    val previewCrop = if (slotHasImage) currentCrop() else previewCustomSlot?.let(uiPrefs::cropFor) ?: ForkAlloyWallpaperCrop.Default

    ManagerSheet(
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
                    style = GlasmioTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val metrics = LocalContext.current.resources.displayMetrics
            val ratio = metrics.widthPixels.toFloat() / metrics.heightPixels.coerceAtLeast(1)
            val frame = Modifier.align(Alignment.CenterHorizontally).heightIn(max = 200.dp).aspectRatio(ratio)
            Panel(frame) {
                GlassWallpaper(previewIsDark, previewCustomSlot, previewRevision,
                        if (LocalStudio.current.glass) previewCrop else previewCrop.copy(blurDp = 0f))
            }

            Panel(Modifier.fillMaxWidth()) {
                ToggleRow(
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
                    ManagerWallpaperSlotButton(
                        label = stringResource(R.string.fa_wallpaper_slot_light),
                        selected = editingSlot == ForkAlloyWallpaperSlot.Light,
                        onClick = { editingSlot = ForkAlloyWallpaperSlot.Light },
                        modifier = Modifier.weight(1f),
                    )
                    ManagerWallpaperSlotButton(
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
                        style = GlasmioTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                slotHasImage -> {
                    Panel(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ManagerWallpaperSlider(
                                label = stringResource(R.string.fa_wallpaper_blur),
                                valueLabel = "${blur.roundToInt()} dp",
                                value = blur,
                                valueRange = 0f..ForkAlloyWallpaperCrop.MAX_BLUR,
                                enabled = !importing,
                                onValueChange = { blur = it.roundToInt().toFloat() },
                                onValueChangeFinished = { onCropChange(editingSlot, currentCrop()) },
                            )
                            ManagerWallpaperSlider(
                                label = stringResource(R.string.fa_wallpaper_dim),
                                valueLabel = "${(dim * 100f).roundToInt()}%",
                                value = dim,
                                valueRange = 0f..ForkAlloyWallpaperCrop.MAX_DIM,
                                enabled = !importing,
                                onValueChange = { dim = it },
                                onValueChangeFinished = { onCropChange(editingSlot, currentCrop()) },
                            )
                            ManagerWallpaperSlider(
                                label = stringResource(R.string.fa_wallpaper_zoom),
                                valueLabel = String.format(Locale.ROOT, "%.2fx", zoom),
                                value = zoom,
                                valueRange = ForkAlloyWallpaperCrop.MIN_ZOOM..ForkAlloyWallpaperCrop.MAX_ZOOM,
                                enabled = !importing,
                                onValueChange = { zoom = it },
                                onValueChangeFinished = { onCropChange(editingSlot, currentCrop()) },
                            )
                            ManagerWallpaperSlider(
                                label = stringResource(R.string.fa_wallpaper_horizontal),
                                valueLabel = "${(biasX * 100f).roundToInt()}%",
                                value = biasX,
                                valueRange = -1f..1f,
                                enabled = !importing,
                                onValueChange = { biasX = it },
                                onValueChangeFinished = { onCropChange(editingSlot, currentCrop()) },
                            )
                            ManagerWallpaperSlider(
                                label = stringResource(R.string.fa_wallpaper_vertical),
                                valueLabel = "${(biasY * 100f).roundToInt()}%",
                                value = biasY,
                                valueRange = -1f..1f,
                                enabled = !importing,
                                onValueChange = { biasY = it },
                                onValueChangeFinished = { onCropChange(editingSlot, currentCrop()) },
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
                        style = GlasmioTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlasmioButton(
                    onClick = { onChooseImage(editingSlot) },
                    enabled = !importing,
                    emphasis = GlassEmphasis.Prominent,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(if (slotHasImage) R.string.fa_wallpaper_change else R.string.fa_wallpaper_choose),
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (slotHasImage) {
                    ActionButton(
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
private fun ManagerWallpaperSlotButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlasmioButton(
        onClick = onClick,
        modifier = modifier,
        emphasis = if (selected) {
            GlassEmphasis.Prominent
        } else {
            GlassEmphasis.Regular
        },
    ) {
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ManagerWallpaperSlider(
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
                style = GlasmioTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = valueLabel,
                style = GlasmioTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        GlasmioSlider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            enabled = enabled,
        )
    }
}
