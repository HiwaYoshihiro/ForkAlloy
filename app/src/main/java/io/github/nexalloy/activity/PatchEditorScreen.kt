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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.capsule.ContinuousRoundedRectangle
import io.github.libxposed.service.XposedService
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGroupedListBackgroundAlpha
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.glassBackdropSource
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCombinedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.preference.GlasmioPreferenceEntry
import io.github.neoruaa.glasmio.scaffold.glasmioHorizontalContentPadding
import io.github.neoruaa.glasmio.scaffold.glasmioHorizontalEdgeToEdge
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdge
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
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetContentPadding
import io.github.neoruaa.glasmio.ui.glasmioGroupedListBackground
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.DexSource
import io.github.nexalloy.Patch
import io.github.nexalloy.R
import java.util.Locale
import kotlin.math.abs

/** Hidden patches are internal plumbing; skip blank names and `<`-prefixed entries. */
internal fun visiblePatches(info: AppPatchInfo): List<Patch> =
    info.patches
        .filterNot { it.name.isBlank() || it.name.startsWith("<") }
        .sortedBy { it.name.lowercase(Locale.ROOT) }

/** Cache loaded launcher icons (and missing-package misses) to avoid Binder IPC and bitmap uploads on scroll. */
private object AppIconCache {
    private val missing = Any()
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Any>()

    fun get(context: Context, pkg: String): ImageBitmap? {
        cache[pkg]?.let { cached -> return cached as? ImageBitmap }
        val loaded = runCatching {
            val drawable: Drawable = context.packageManager.getApplicationIcon(pkg)
            val bitmap = when (drawable) {
                is BitmapDrawable -> drawable.bitmap
                else -> {
                    val size = 128
                    Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bmp ->
                        drawable.setBounds(0, 0, size, size)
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

    fun clear() = cache.clear()
}

internal fun clearAppIconCache() = AppIconCache.clear()

/** Loads the target app's real launcher icon if installed on this device. */
internal fun loadAppIcon(context: Context, pkg: String): ImageBitmap? = AppIconCache.get(context, pkg)

internal fun installedVersionName(context: Context, packageName: String): String? = runCatching {
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(packageName, 0)
    }
    info.versionName ?: info.longVersionCode.toString()
}.getOrNull()

internal fun openAndroidAppInfo(context: Context, packageName: String) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

internal fun vibrateTick(context: Context) {
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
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
    val shape = ContinuousRoundedRectangle((size.value * 0.25f).dp)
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
        val initial = remember(appName) { appName.take(1).uppercase(Locale.ROOT) }
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(Brush.linearGradient(listOf(palette.first, palette.second))),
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
    val collapseProgress = collapse.value.coerceIn(0f, 1f)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = 1f - collapseProgress
                val scale = 1f - 0.04f * collapseProgress
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .blur(6.dp * collapseProgress)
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
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val patches = remember(info.packageName) { visiblePatches(info) }
    val appIcon = remember(info.packageName) { loadAppIcon(context, info.packageName) }
    val installedVersion = remember(info.packageName) { installedVersionName(context, info.packageName) }
    val isInstalled = installedVersion != null

    var remotePrefs by remember(info.packageName) { mutableStateOf<SharedPreferences?>(null) }
    val states = remember(info.packageName) { mutableStateMapOf<String, Boolean>() }
    var filterIndex by rememberSaveable(info.packageName) { mutableIntStateOf(0) }

    LaunchedEffect(service, info.packageName) {
        val loadedPrefs = if (service != null) {
            runCatching {
                service.apiVersion
                service.getRemotePreferences(info.packageName)
            }.getOrNull()
        } else null
        remotePrefs = loadedPrefs
        states.clear()
        patches.forEach { patch ->
            states[patch.name] = loadedPrefs?.getBoolean(patch.name, patch.use) ?: patch.use
        }
    }

    LaunchedEffect(initialHighlightPatch, patches) {
        if (!initialHighlightPatch.isNullOrBlank()) {
            val idx = patches.indexOfFirst { it.name.equals(initialHighlightPatch, ignoreCase = true) }
            if (idx >= 0) {
                filterIndex = 0
                listState.animateScrollToItem(index = (idx + 2).coerceAtMost(patches.size + 1))
            }
        }
    }

    fun setPatch(name: String, enabled: Boolean) {
        states[name] = enabled
        remotePrefs?.edit()?.putBoolean(name, enabled)?.apply()
        vibrateTick(context)
    }

    fun setAll(enabled: Boolean) {
        val editor = remotePrefs?.edit()
        patches.forEach { patch ->
            states[patch.name] = enabled
            editor?.putBoolean(patch.name, enabled)
        }
        editor?.apply()
        vibrateTick(context)
    }

    fun restoreDefaults() {
        val editor = remotePrefs?.edit()
        patches.forEach { patch ->
            states[patch.name] = patch.use
            editor?.putBoolean(patch.name, patch.use)
        }
        editor?.apply()
        vibrateTick(context)
    }

    val enabledCount = patches.count { states[it.name] ?: it.use }
    val filter = PatchFilter.entries[filterIndex.coerceIn(0, PatchFilter.entries.lastIndex)]
    val filteredPatches = remember(patches, states.toMap(), filter) {
        when (filter) {
            PatchFilter.All -> patches
            PatchFilter.Enabled -> patches.filter { states[it.name] ?: it.use }
            PatchFilter.Disabled -> patches.filterNot { states[it.name] ?: it.use }
        }
    }

    val subtitle = remember(info.packageName, isInstalled, enabledCount, patches.size) {
        if (isInstalled) "${info.packageName} \u00b7 $enabledCount of ${patches.size} on"
        else "${info.packageName} \u00b7 Not installed"
    }

    val groupedAlpha = when (surfaceStyle) {
        ForkAlloySurfaceStyle.Clean -> 1f
        ForkAlloySurfaceStyle.Regular -> 0.84f
        ForkAlloySurfaceStyle.Clear -> 0.72f
    }

    CompositionLocalProvider(LocalGroupedListBackgroundAlpha provides groupedAlpha) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .glasmioHorizontalEdgeToEdge()
                .consumeWindowInsets(contentPadding),
            contentPadding = glasmioHorizontalContentPadding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "patch-large-title") {
                ForkAlloyLargeTitle(
                    title = info.appName,
                    collapse = collapseProgress,
                    subtitle = subtitle,
                )
            }

            if (service == null) {
                item(key = "lsposed-preview-banner") {
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = "Preview Mode",
                            subtitle = context.getString(R.string.module_not_activated_summary),
                            systemName = "exclamationmark.triangle",
                            showTopSeparator = false,
                        )
                    }
                }
            }

            if (patches.size >= 4) {
                item(key = "patch-filter-segment") {
                    GlasmioSegmentedControl(
                        items = listOf(
                            0 to "All (${patches.size})",
                            1 to "On ($enabledCount)",
                            2 to "Off (${patches.size - enabledCount})",
                        ),
                        selected = filterIndex,
                        onSelected = { filterIndex = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "patches-list") {
                Column {
                    GlasmioSectionTitle("Patches")
                    if (filteredPatches.isEmpty()) {
                        GlasmioGroupedList {
                            GlasmioListRow(
                                title = "No matching patches",
                                subtitle = "Switch filter above to view all ${patches.size} patches.",
                                showTopSeparator = false,
                            )
                        }
                    } else if (surfaceStyle.usesWallpaper) {
                        val cellBackdrop = rememberLayerBackdrop()
                        val switchBackdrop = rememberCombinedBackdrop(LocalGlassBackdrop.current, cellBackdrop)
                        Box(Modifier.fillMaxWidth()) {
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .glassBackdropSource(cellBackdrop)
                                    .glasmioGroupedListBackground(),
                            )
                            GlasmioGroupedList(framed = false) {
                                PatchRows(
                                    patches = filteredPatches,
                                    states = states,
                                    switchBackdrop = switchBackdrop,
                                    onToggle = ::setPatch,
                                )
                            }
                        }
                    } else {
                        GlasmioGroupedList {
                            PatchRows(
                                patches = filteredPatches,
                                states = states,
                                switchBackdrop = LocalGlassBackdrop.current,
                                onToggle = ::setPatch,
                            )
                        }
                    }
                    GlasmioGroupedTableFooter(
                        if (service == null) {
                            "Changes made in Preview Mode are temporary. Activate ForkAlloy in LSPosed Manager, then force stop ${info.appName} to apply."
                        } else {
                            context.getString(R.string.force_stop_to_apply_summary)
                        },
                    )
                }
            }

            if (isInstalled) {
                item(key = "open-app-info-action") {
                    GlasmioButton(
                        onClick = { openAndroidAppInfo(context, info.packageName) },
                        modifier = Modifier.fillMaxWidth(),
                        size = GlasmioButtonSize.Large,
                    ) {
                        Text("Open App Info")
                    }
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
                onClick = { restoreDefaults(); close() },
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
                onClick = { setAll(false); close() },
                destructive = true,
                systemName = "xmark.circle",
                backdrop = backdrop,
            )
        }
    }

    val sheetListState = remember(info.packageName) { LazyListState() }
    val sheetEdgeProgress = rememberGlasmioHeaderScrollEdge(sheetListState)
    GlasmioBottomSheet(
        visible = showDetailsSheet,
        skipPartiallyExpanded = false,
        onDismissRequest = { onShowDetailsSheetChange(false) },
        topBarBlurProgress = sheetEdgeProgress,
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
private fun PatchRows(
    patches: List<Patch>,
    states: Map<String, Boolean>,
    switchBackdrop: io.github.neoruaa.glasmio.glass.render.Backdrop,
    onToggle: (String, Boolean) -> Unit,
) {
    val secondary = LocalGlassColors.current.secondaryContent
    patches.forEachIndexed { index, patch ->
        val checked = states[patch.name] ?: patch.use
        val description = patch.description.takeIf { it.isNotBlank() }

        val title: @Composable () -> Unit = remember(patch.name) {
            { Text(patch.name) }
        }
        val body: (@Composable () -> Unit)? = remember(description, secondary) {
            description?.let { text ->
                @Composable {
                    Text(
                        text = text,
                        color = secondary,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        val toggle: @Composable () -> Unit = remember(patch.name, checked, switchBackdrop) {
            {
                GlasmioSwitch(
                    checked = checked,
                    onCheckedChange = { onToggle(patch.name, it) },
                    backdrop = switchBackdrop,
                )
            }
        }
        val click = remember(patch.name, checked) {
            { onToggle(patch.name, !checked) }
        }

        GlasmioPreferenceEntry(
            title = title,
            showTopSeparator = index > 0,
            content = body,
            trailingContent = toggle,
            onClick = click,
        )
    }
}
