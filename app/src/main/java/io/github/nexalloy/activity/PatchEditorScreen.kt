package io.github.nexalloy.activity

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import io.github.libxposed.service.XposedService
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGroupedListBackgroundAlpha
import io.github.neoruaa.glasmio.core.segmentedControlBackground
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.NavigationGlassMaterial
import io.github.neoruaa.glasmio.glass.createAnimatedBlurComposeRenderEffect
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.preference.GlasmioPreferenceEntry
import io.github.neoruaa.glasmio.scaffold.glasmioHorizontalContentPadding
import io.github.neoruaa.glasmio.scaffold.glasmioHorizontalEdgeToEdge
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioGroupedTableFooter
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioSectionTitle
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioSheetToolbarButton
import io.github.neoruaa.glasmio.ui.GlasmioSheetTopToolbar
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.DexSource
import io.github.nexalloy.Patch
import io.github.nexalloy.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

private val GroupedRowSingleShape = ContinuousRoundedRectangle(26.dp)
private val GroupedRowTopShape = ContinuousRoundedRectangle(topStart = 26.dp, topEnd = 26.dp)
private val GroupedRowBottomShape = ContinuousRoundedRectangle(bottomStart = 26.dp, bottomEnd = 26.dp)

internal fun groupedListRowShape(index: Int, total: Int): Shape = when {
    total <= 1 -> GroupedRowSingleShape
    index == 0 -> GroupedRowTopShape
    index == total - 1 -> GroupedRowBottomShape
    else -> RectangleShape
}

private val visiblePatchesCache = ConcurrentHashMap<String, List<Patch>>()

/** Hidden patches are internal plumbing; skip blank names and `<`-prefixed entries. */
internal fun visiblePatches(info: AppPatchInfo): List<Patch> =
    visiblePatchesCache.getOrPut(info.packageName) {
        info.patches
            .filterNot { it.name.isBlank() || it.name.startsWith("<") }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }

/** Cache loaded launcher icons (and missing-package misses) to avoid Binder IPC and bitmap uploads on scroll. */
private object AppIconCache {
    private val missing = Any()
    private val cache = ConcurrentHashMap<String, Any>()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun getCached(pkg: String): ImageBitmap? = cache[pkg] as? ImageBitmap

    fun hasEntry(pkg: String): Boolean = cache.containsKey(pkg)

    fun get(context: Context, pkg: String): ImageBitmap? {
        cache[pkg]?.let { cached -> return cached as? ImageBitmap }
        val loaded = runCatching {
            val targetSize = if (ForkAlloyDeviceTier.isLowEndDevice(context)) 96 else 128
            val drawable: Drawable = context.packageManager.getApplicationIcon(pkg)
            val bitmap = when (drawable) {
                is BitmapDrawable -> {
                    val src = drawable.bitmap
                    if (src.width > targetSize || src.height > targetSize) {
                        Bitmap.createScaledBitmap(src, targetSize, targetSize, true)
                    } else {
                        src
                    }
                }
                else -> {
                    Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888).also { bmp ->
                        drawable.setBounds(0, 0, targetSize, targetSize)
                        drawable.draw(android.graphics.Canvas(bmp))
                    }
                }
            }
            bitmap.prepareToDraw()
            bitmap.asImageBitmap()
        }.getOrNull()
        cache[pkg] = loaded ?: missing
        return loaded
    }

    fun prefetchAsync(context: Context, packages: List<String>) {
        val appContext = context.applicationContext ?: context
        ioScope.launch {
            packages.forEach { pkg ->
                if (!cache.containsKey(pkg)) {
                    get(appContext, pkg)
                }
            }
        }
    }

    fun clear() = cache.clear()
}

internal fun clearAppIconCache() = AppIconCache.clear()

internal fun prefetchAppIcons(context: Context, packages: List<String>) =
    AppIconCache.prefetchAsync(context, packages)

@Composable
internal fun rememberAppIcon(context: Context, pkg: String): ImageBitmap? {
    val cached = remember(pkg) { AppIconCache.getCached(pkg) }
    val loaded by produceState(initialValue = cached, pkg) {
        if (!AppIconCache.hasEntry(pkg)) {
            value = withContext(Dispatchers.IO) {
                AppIconCache.get(context.applicationContext ?: context, pkg)
            }
        }
    }
    return loaded
}

private object InstalledVersionCache {
    private val missing = Any()
    private val cache = ConcurrentHashMap<String, Any>()

    fun getCached(pkg: String): String? = cache[pkg] as? String

    fun hasEntry(pkg: String): Boolean = cache.containsKey(pkg)

    fun put(pkg: String, version: String?) {
        cache[pkg] = version ?: missing
    }

    fun clear() = cache.clear()
}

internal fun clearInstalledVersionCache() = InstalledVersionCache.clear()

internal fun installedVersionName(context: Context, packageName: String): String? {
    if (InstalledVersionCache.hasEntry(packageName)) {
        return InstalledVersionCache.getCached(packageName)
    }
    val resolved = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
        }
        info.versionName ?: info.longVersionCode.toString()
    }.getOrNull()
    InstalledVersionCache.put(packageName, resolved)
    return resolved
}

internal fun openAndroidAppInfo(context: Context, packageName: String) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Volatile
private var cachedVibrator: Vibrator? = null
@Volatile
private var vibratorResolved = false

internal fun vibrateTick(context: Context) {
    runCatching {
        if (!vibratorResolved) {
            val appCtx = context.applicationContext ?: context
            cachedVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibratorResolved = true
        }
        val vibrator = cachedVibrator
        if (vibrator?.hasVibrator() == true) {
            vibrator.vibrate(VibrationEffect.createOneShot(32L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}

private val AppBadgePalettes = listOf(
    Color(0xFF0A84FF) to Color(0xFF5AC8FA),
    Color(0xFFFF375F) to Color(0xFFFF6961),
    Color(0xFFBF5AF2) to Color(0xFF5E5CE6),
    Color(0xFF30D158) to Color(0xFF34C759),
    Color(0xFFFF9F0A) to Color(0xFFFF6B00),
    Color(0xFF64D2FF) to Color(0xFF007AFF),
    Color(0xFFFF2D55) to Color(0xFFAF52DE),
)

@Composable
internal fun AppIconBadge(
    appName: String,
    icon: ImageBitmap?,
    size: Dp = 32.dp,
) {
    val shape = remember(size) { ContinuousRoundedRectangle((size.value * 0.25f).dp) }
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(shape),
        )
    } else {
        val palette = remember(appName) {
            AppBadgePalettes[abs(appName.hashCode()) % AppBadgePalettes.size]
        }
        val gradient = remember(palette) {
            Brush.linearGradient(listOf(palette.first, palette.second))
        }
        val initial = remember(appName) { appName.take(1).uppercase(Locale.ROOT) }
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(gradient),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initial,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.48f).sp,
            )
        }
    }
}

@Composable
internal fun ForkAlloyLargeTitle(
    title: String,
    collapse: State<Float>,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val reduceTransparency = LocalGlassAppearance.current.reduceTransparency
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val collapseProgress = collapse.value.coerceIn(0f, 1f)
                alpha = 1f - collapseProgress
                val scale = 1f - 0.04f * collapseProgress
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
                if (!reduceTransparency && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val blurPx = 6.dp.toPx() * collapseProgress
                    val shouldBlur = alpha > 0.001f && blurPx >= 0.5f
                    clip = shouldBlur
                    renderEffect = if (shouldBlur) {
                        createAnimatedBlurComposeRenderEffect(blurPx, Shader.TileMode.CLAMP, size)
                    } else null
                } else {
                    clip = false
                    renderEffect = null
                }
            }
            .offset(y = (-8).dp)
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        Text(
            text = title,
            style = IosTypography.largeTitle,
            fontWeight = FontWeight.Bold,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = IosTypography.subheadline,
                color = colors.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

private enum class PatchFilter(val label: String) {
    All("All"),
    Enabled("Enabled"),
    Disabled("Off"),
}

private enum class ConfirmBulkAction {
    DisableAll,
    ResetDefaults,
}

/**
 * Shared iOS 27 Liquid Glass patch editor used both inside [SettingsActivity]'s navigation stack
 * (with native swipe-back & morphing header) and standalone [AppPatchSettingsActivity].
 *
 * Preserves the exact remote preference contract: patch name is the preference key, default comes
 * from `Patch.use`, writes go straight to `service.getRemotePreferences(info.packageName)`.
 */
@Composable
internal fun PatchEditorContent(
    info: AppPatchInfo,
    service: XposedService?,
    surfaceStyle: ForkAlloySurfaceStyle,
    listState: LazyListState,
    contentPadding: PaddingValues,
    collapseProgress: State<Float>,
    showDetailsSheet: Boolean,
    onShowDetailsSheetChange: (Boolean) -> Unit,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    menuAnchor: GlasmioMenuAnchorState? = null,
    initialHighlightPatch: String? = null,
    scrollToTopTrigger: Int = 0,
    isModifiedInSession: Boolean = false,
    onPackageModified: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val patches = remember(info.packageName) { visiblePatches(info) }
    val appIcon = rememberAppIcon(context, info.packageName)
    val cachedVersion = remember(info.packageName) { InstalledVersionCache.getCached(info.packageName) }
    val installedVersion by produceState(initialValue = cachedVersion, info.packageName) {
        if (!InstalledVersionCache.hasEntry(info.packageName)) {
            value = withContext(Dispatchers.IO) {
                installedVersionName(context.applicationContext ?: context, info.packageName)
            }
        }
    }
    val isInstalled = installedVersion != null

    var remotePrefs by remember(info.packageName) { mutableStateOf<SharedPreferences?>(null) }
    val states = remember(info.packageName) { mutableStateMapOf<String, Boolean>() }
    var filterIndex by rememberSaveable(info.packageName) { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable(info.packageName) { mutableStateOf("") }
    var localModified by rememberSaveable(info.packageName) { mutableStateOf(false) }
    var pendingConfirmAction by remember { mutableStateOf<ConfirmBulkAction?>(null) }
    var inspectedPatch by remember { mutableStateOf<Patch?>(null) }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0 && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(service, info.packageName) {
        val loaded = withContext(Dispatchers.IO) {
            val prefs = if (service != null) {
                runCatching {
                    service.apiVersion
                    service.getRemotePreferences(info.packageName)
                }.getOrNull()
            } else null
            val initialStates = buildMap(patches.size) {
                patches.forEach { patch ->
                    put(patch.name, prefs?.getBoolean(patch.name, patch.use) ?: patch.use)
                }
            }
            prefs to initialStates
        }
        remotePrefs = loaded.first
        states.clear()
        states.putAll(loaded.second)
    }

    val currentRemotePrefs by rememberUpdatedState(remotePrefs)
    val currentOnPackageModified by rememberUpdatedState(onPackageModified)
    val appContext = remember(context) { context.applicationContext ?: context }

    val markModified = remember(info.packageName) {
        {
            localModified = true
            currentOnPackageModified?.invoke(info.packageName)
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

    val onInspectPatch: (Patch) -> Unit = remember {
        { patch -> inspectedPatch = patch }
    }

    fun setAll(enabled: Boolean) {
        val editor = currentRemotePrefs?.edit()
        patches.forEach { patch ->
            states[patch.name] = enabled
            editor?.putBoolean(patch.name, enabled)
        }
        editor?.apply()
        markModified()
        vibrateTick(appContext)
    }

    fun restoreDefaults() {
        val editor = currentRemotePrefs?.edit()
        patches.forEach { patch ->
            states[patch.name] = patch.use
            editor?.putBoolean(patch.name, patch.use)
        }
        editor?.apply()
        markModified()
        vibrateTick(appContext)
    }

    val enabledCount by remember(patches, states) {
        derivedStateOf { patches.count { states[it.name] ?: it.use } }
    }
    val filter = PatchFilter.entries[filterIndex.coerceIn(0, PatchFilter.entries.lastIndex)]
    val trimmedQuery = searchQuery.trim()
    val filteredPatches by remember(patches, states, filter, trimmedQuery) {
        derivedStateOf {
            if (filter == PatchFilter.All && trimmedQuery.isEmpty()) {
                patches
            } else {
                patches.filter { patch ->
                    val matchesFilter = when (filter) {
                        PatchFilter.All -> true
                        PatchFilter.Enabled -> states[patch.name] ?: patch.use
                        PatchFilter.Disabled -> !(states[patch.name] ?: patch.use)
                    }
                    if (!matchesFilter) return@filter false
                    trimmedQuery.isEmpty() ||
                        patch.name.contains(trimmedQuery, ignoreCase = true) ||
                        patch.description.contains(trimmedQuery, ignoreCase = true)
                }
            }
        }
    }

    val showPendingBanner = localModified || isModifiedInSession
    LaunchedEffect(initialHighlightPatch, patches) {
        if (!initialHighlightPatch.isNullOrBlank()) {
            val idx = patches.indexOfFirst { it.name.equals(initialHighlightPatch, ignoreCase = true) }
            if (idx >= 0) {
                filterIndex = 0
                searchQuery = ""
                val headerItems = 1 + // patch-large-title
                    1 + // app-summary-card
                    (if (showPendingBanner) 1 else 0) +
                    (if (patches.size >= 6) 1 else 0) +
                    (if (patches.size >= 4) 1 else 0) +
                    1 // patches-section-header
                listState.animateScrollToItem(index = headerItems + idx)
            }
        }
    }

    val subtitle = remember(info.packageName, isInstalled, installedVersion) {
        if (isInstalled) "${info.packageName} · v$installedVersion"
        else info.packageName
    }
    val filterSegmentItems = remember(patches.size, enabledCount) {
        listOf(
            0 to "All (${patches.size})",
            1 to "On ($enabledCount)",
            2 to "Off (${patches.size - enabledCount})",
        )
    }

    val groupedAlpha = groupedListAlphaFor(surfaceStyle, colors.isDark)
    val switchBackdrop = LocalGlassBackdrop.current

    CompositionLocalProvider(LocalGroupedListBackgroundAlpha provides groupedAlpha) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .glasmioHorizontalEdgeToEdge()
                .consumeWindowInsets(contentPadding),
            contentPadding = glasmioHorizontalContentPadding(contentPadding),
            verticalArrangement = Arrangement.Top,
        ) {
            item(key = "patch-large-title", contentType = "large-title") {
                ForkAlloyLargeTitle(
                    title = info.appName,
                    collapse = collapseProgress,
                    subtitle = subtitle,
                    modifier = Modifier.padding(bottom = 14.dp),
                )
            }

            item(key = "app-summary-card", contentType = "summary-card") {
                AppSummaryCard(
                    info = info,
                    appIcon = appIcon,
                    installedVersion = installedVersion,
                    enabledCount = enabledCount,
                    totalCount = patches.size,
                    serviceConnected = service != null,
                    surfaceStyle = surfaceStyle,
                    onOpenAppInfo = { openAndroidAppInfo(context, info.packageName) },
                    modifier = Modifier.padding(bottom = 14.dp),
                )
            }

            if (showPendingBanner) {
                item(key = "pending-restart-banner", contentType = "pending-banner") {
                    PendingRestartBanner(
                        title = "Force Stop to Apply",
                        subtitle = if (isInstalled) {
                            "Changes saved — restart ${info.appName} for hooks to reload."
                        } else {
                            "Changes saved in preferences for ${info.appName}."
                        },
                        actionLabel = if (isInstalled) "App Info" else "OK",
                        onAction = {
                            if (isInstalled) openAndroidAppInfo(context, info.packageName)
                            else localModified = false
                        },
                        onDismiss = { localModified = false },
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
            }

            if (patches.size >= 6) {
                item(key = "patch-inline-search", contentType = "inline-search") {
                    Box(Modifier.padding(bottom = 12.dp)) {
                        GlasmioGroupedList {
                            GlasmioTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = "Filter ${patches.size} patches by name or detail…",
                                trailing = if (searchQuery.isNotEmpty()) {
                                    {
                                        Box(
                                            Modifier
                                                .size(28.dp)
                                                .clip(Capsule())
                                                .clickable(role = Role.Button) { searchQuery = "" },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            SfIcon(
                                                "xmark.circle.fill",
                                                contentDescription = "Clear filter",
                                                size = 16.dp,
                                                tint = colors.secondaryContent,
                                            )
                                        }
                                    }
                                } else null,
                            )
                        }
                    }
                }
            }

            if (patches.size >= 4) {
                item(key = "patch-filter-segment", contentType = "filter-segment") {
                    Box(Modifier.padding(bottom = 14.dp)) {
                        GlasmioSegmentedControl(
                            items = filterSegmentItems,
                            selected = filterIndex,
                            onSelected = { filterIndex = it },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item(key = "patches-section-header", contentType = "section-header") {
                val sectionLabel = if (trimmedQuery.isNotEmpty()) {
                    "Patches (${filteredPatches.size} matching)"
                } else {
                    "Patches"
                }
                GlasmioSectionTitle(sectionLabel)
            }

            if (filteredPatches.isEmpty()) {
                item(key = "patches-empty", contentType = "empty-state") {
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "No matching patches",
                            subtitle = if (trimmedQuery.isNotEmpty()) {
                                "Clear filter text or switch segment to browse all ${patches.size} patches."
                            } else {
                                "Switch filter above to view all ${patches.size} patches."
                            },
                            showTopSeparator = false,
                        )
                    }
                }
            } else {
                val secondaryContent = colors.secondaryContent
                itemsIndexed(
                    items = filteredPatches,
                    key = { _, patch -> patch.name },
                    contentType = { _, _ -> "patch-row" },
                ) { index, patch ->
                    val checked = states[patch.name] ?: patch.use
                    PatchRow(
                        patch = patch,
                        checked = checked,
                        showTopSeparator = index > 0,
                        shape = groupedListRowShape(index, filteredPatches.size),
                        secondaryContent = secondaryContent,
                        switchBackdrop = switchBackdrop,
                        onToggle = setPatch,
                        onInspect = onInspectPatch,
                    )
                }
            }

            item(key = "patches-footer", contentType = "footer") {
                Box(Modifier.padding(bottom = 16.dp)) {
                    GlasmioGroupedTableFooter(
                        if (service == null) {
                            "Changes made in Preview Mode are temporary. Activate ForkAlloy in LSPosed Manager, then force stop ${info.appName} to apply."
                        } else {
                            context.getString(R.string.force_stop_to_apply_summary)
                        },
                    )
                }
            }
        }
    }

    if (menuAnchor != null) {
        GlasmioMenu(
            expanded = menuExpanded,
            onExpandedChange = onMenuExpandedChange,
            itemCount = if (isInstalled) 4 else 3,
            menuAnchorState = menuAnchor,
            externalAnchorBounds = menuAnchor.bounds,
            anchor = {},
        ) { backdrop, close ->
            GlasmioMenuItem(
                title = "Enable All",
                onClick = { setAll(true); close() },
                systemName = "checkmark.circle",
                backdrop = backdrop,
            )
            GlasmioMenuItem(
                title = "Restore Defaults",
                onClick = { pendingConfirmAction = ConfirmBulkAction.ResetDefaults; close() },
                systemName = "arrow.counterclockwise",
                backdrop = backdrop,
            )
            if (isInstalled) {
                GlasmioMenuItem(
                    title = "Open App Info",
                    onClick = { openAndroidAppInfo(context, info.packageName); close() },
                    systemName = "info.circle",
                    backdrop = backdrop,
                )
            }
            GlasmioMenuItem(
                title = "Disable All",
                onClick = { pendingConfirmAction = ConfirmBulkAction.DisableAll; close() },
                destructive = true,
                systemName = "xmark.circle",
                backdrop = backdrop,
            )
        }
    }

    val confirmAction = pendingConfirmAction
    GlasmioAlertDialog(
        visible = confirmAction != null,
        onDismissRequest = { pendingConfirmAction = null },
        title = when (confirmAction) {
            ConfirmBulkAction.DisableAll -> "Disable All Patches?"
            ConfirmBulkAction.ResetDefaults -> "Restore Defaults?"
            null -> ""
        },
        message = when (confirmAction) {
            ConfirmBulkAction.DisableAll ->
                "All ${patches.size} patches for ${info.appName} will be turned off."
            ConfirmBulkAction.ResetDefaults ->
                "Every patch for ${info.appName} will revert to its recommended default state."
            null -> null
        },
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "Cancel",
                role = GlasmioAlertButtonRole.Cancel,
                onClick = { pendingConfirmAction = null },
            ),
            GlasmioAlertButtonSpec(
                label = when (confirmAction) {
                    ConfirmBulkAction.DisableAll -> "Disable All"
                    ConfirmBulkAction.ResetDefaults -> "Restore"
                    null -> "OK"
                },
                role = GlasmioAlertButtonRole.Destructive,
                onClick = {
                    when (confirmAction) {
                        ConfirmBulkAction.DisableAll -> setAll(false)
                        ConfirmBulkAction.ResetDefaults -> restoreDefaults()
                        null -> {}
                    }
                    pendingConfirmAction = null
                },
            ),
        ),
    )

    val detailPatch = inspectedPatch
    GlasmioBottomSheet(
        visible = detailPatch != null,
        skipPartiallyExpanded = true,
        fitContent = true,
        onDismissRequest = { inspectedPatch = null },
        title = detailPatch?.name ?: "Patch Details",
        topBar = {
            GlasmioSheetTopToolbar(
                title = detailPatch?.name ?: "Patch Details",
                actions = {
                    GlasmioSheetToolbarButton(onClick = { inspectedPatch = null }) {
                        SfIcon("xmark", "Close")
                    }
                },
            )
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        if (detailPatch != null) {
            val active = states[detailPatch.name] ?: detailPatch.use
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 16.dp,
                        top = sheetPadding.calculateTopPadding() + 8.dp,
                        end = 16.dp,
                        bottom = sheetPadding.calculateBottomPadding() + 16.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GlasmioGroupedList {
                    GlasmioListRow(
                        title = "Enabled for ${info.appName}",
                        trailing = {
                            GlasmioSwitch(
                                checked = active,
                                onCheckedChange = { setPatch(detailPatch.name, it) },
                                backdrop = switchBackdrop,
                            )
                        },
                        onClick = { setPatch(detailPatch.name, !active) },
                        showTopSeparator = false,
                    )
                    GlasmioListRow(
                        title = "Default State",
                        detail = if (detailPatch.use) "Enabled" else "Off",
                    )
                }
                if (detailPatch.description.isNotBlank()) {
                    GlasmioSectionTitle("Description")
                    GlasmioGroupedList {
                        Box(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(
                                text = detailPatch.description,
                                style = IosTypography.body,
                                color = colors.content,
                            )
                        }
                    }
                }
            }
        }
    }

    val sheetListState = remember(info.packageName) { LazyListState() }
    val sheetEdgeState = rememberGlasmioHeaderScrollEdgeState(sheetListState)
    val sheetEdgeProvider = remember(sheetEdgeState) { { sheetEdgeState.value } }
    GlasmioBottomSheet(
        visible = showDetailsSheet,
        skipPartiallyExpanded = false,
        onDismissRequest = { onShowDetailsSheetChange(false) },
        topBarBlurProgressProvider = sheetEdgeProvider,
        topBar = {
            GlasmioSheetTopToolbar(
                title = info.appName,
                actions = {
                    GlasmioSheetToolbarButton(onClick = { onShowDetailsSheetChange(false) }) {
                        SfIcon("xmark", "Close")
                    }
                },
            )
        },
    ) {
        val sheetPadding = LocalGlasmioSheetContentPadding.current
        Column(Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(
                state = sheetListState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = sheetPadding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = info.appName,
                            subtitle = info.packageName,
                            leading = { AppIconBadge(info.appName, appIcon, size = 38.dp) },
                            showTopSeparator = false,
                        )
                        GlasmioListRow(
                            title = "Status",
                            detail = if (isInstalled) "Installed ($installedVersion)" else "Not installed",
                        )
                        GlasmioListRow(
                            title = "Enabled Patches",
                            detail = "$enabledCount / ${patches.size}",
                        )
                        GlasmioListRow(
                            title = "Dex Loader",
                            detail = when (info.dexSource) {
                                DexSource.APK_PATH -> "APK Path"
                                DexSource.APK_WITH_SPLITS -> "APK + Splits"
                                DexSource.CLASS_LOADER -> "ClassLoader"
                            },
                        )
                        GlasmioListRow(
                            title = "LSPosed Service",
                            detail = if (service != null) "Connected" else "Preview",
                        )
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = sheetPadding.calculateBottomPadding())
                    .padding(16.dp),
            ) {
                if (isInstalled) {
                    GlasmioButton(
                        onClick = {
                            onShowDetailsSheetChange(false)
                            openAndroidAppInfo(context, info.packageName)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        emphasis = GlassEmphasis.Prominent,
                        size = GlasmioButtonSize.Large,
                    ) {
                        Text("Open Android App Info")
                    }
                } else {
                    GlasmioButton(
                        onClick = { onShowDetailsSheetChange(false) },
                        modifier = Modifier.fillMaxWidth(),
                        emphasis = GlassEmphasis.Prominent,
                        size = GlasmioButtonSize.Large,
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun AppSummaryCard(
    info: AppPatchInfo,
    appIcon: ImageBitmap?,
    installedVersion: String?,
    enabledCount: Int,
    totalCount: Int,
    serviceConnected: Boolean,
    surfaceStyle: ForkAlloySurfaceStyle,
    onOpenAppInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val reduceTransparency = LocalGlassAppearance.current.reduceTransparency
    val shape = remember { ContinuousRoundedRectangle(24.dp) }
    val progressShape = remember { Capsule() }
    val isInstalled = installedVersion != null
    val green = if (colors.isDark) Color(0xFF32D74B) else Color(0xFF28A745)
    val amber = if (colors.isDark) Color(0xFFFFB340) else Color(0xFFD97706)
    val progress = if (totalCount > 0) (enabledCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f

    val cardInner: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIconBadge(info.appName, appIcon, size = 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "$enabledCount / $totalCount enabled",
                            style = IosTypography.headline.copy(fontWeight = FontWeight(640)),
                            color = colors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!serviceConnected) {
                            StatusBadgePill(
                                text = "Preview",
                                containerColor = amber.copy(alpha = 0.14f),
                                contentColor = amber,
                                dotColor = amber,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier
                                .size(6.5.dp)
                                .clip(progressShape)
                                .background(if (isInstalled) green else colors.tertiaryContent),
                        )
                        Text(
                            text = if (isInstalled) {
                                "Installed · ${info.dexSource.displayLabel()}"
                            } else {
                                "Not installed · ${info.dexSource.displayLabel()}"
                            },
                            style = IosTypography.caption1,
                            color = colors.secondaryContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (isInstalled) {
                    GlasmioButton(
                        onClick = onOpenAppInfo,
                        size = GlasmioButtonSize.Small,
                        sampleBackdrop = surfaceStyle.usesWallpaper && !reduceTransparency,
                    ) {
                        Text("App Info")
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(progressShape)
                    .background(colors.segmentedControlBackground),
            ) {
                if (progress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(4.dp)
                            .clip(progressShape)
                            .background(colors.accent),
                    )
                }
            }
        }
    }

    if (surfaceStyle.usesWallpaper && !reduceTransparency) {
        GlassSurface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            material = if (surfaceStyle == ForkAlloySurfaceStyle.Clear) {
                NavigationGlassMaterial.Clear
            } else {
                NavigationGlassMaterial.RegularMedium
            },
        ) {
            cardInner()
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .glasmioGroupedListBackground(shape)
                .border(0.6.dp, colors.separator.copy(alpha = 0.5f), shape),
        ) {
            cardInner()
        }
    }
}

private val InspectButtonShape = Capsule()

@Composable
private fun PatchRow(
    patch: Patch,
    checked: Boolean,
    showTopSeparator: Boolean,
    shape: Shape,
    secondaryContent: Color,
    switchBackdrop: io.github.neoruaa.glasmio.glass.render.Backdrop,
    onToggle: (String, Boolean) -> Unit,
    onInspect: (Patch) -> Unit,
) {
    val description = patch.description.takeIf { it.isNotBlank() }
    val showInspectButton = description != null && description.length > 48

    val title: @Composable () -> Unit = remember(patch.name) {
        { Text(patch.name) }
    }
    val body: (@Composable () -> Unit)? = remember(description, secondaryContent) {
        description?.let { text ->
            @Composable {
                Text(
                    text = text,
                    color = secondaryContent,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    val toggle: @Composable () -> Unit = remember(
        patch, checked, switchBackdrop, showInspectButton, secondaryContent, onToggle, onInspect,
    ) {
        {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showInspectButton) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(InspectButtonShape)
                            .clickable(role = Role.Button) { onInspect(patch) },
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            "info.circle",
                            contentDescription = "Patch details",
                            size = 16.dp,
                            tint = secondaryContent,
                        )
                    }
                }
                GlasmioSwitch(
                    checked = checked,
                    onCheckedChange = { onToggle(patch.name, it) },
                    backdrop = switchBackdrop,
                )
            }
        }
    }
    val click = remember(patch.name, checked, onToggle) {
        { onToggle(patch.name, !checked) }
    }

    GlasmioPreferenceEntry(
        modifier = Modifier.glasmioGroupedListBackground(shape),
        title = title,
        showTopSeparator = showTopSeparator,
        content = body,
        trailingContent = toggle,
        onClick = click,
    )
}
