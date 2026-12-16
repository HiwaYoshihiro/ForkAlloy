package io.github.nexalloy.activity

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import io.github.nexalloy.R

internal enum class ForkAlloyHomeLayout(
    val key: String,
    val label: String,
    val summary: String,
    @StringRes val labelRes: Int,
    @StringRes val summaryRes: Int,
) {
    Glass(
        "glass",
        "Liquid Glass",
        "Translucent dashboard and floating navigation",
        R.string.fa_layout_glass_label,
        R.string.fa_layout_glass_summary,
    ),
    Panorama(
        "panorama",
        "Aster Panorama",
        "Left vertical clock & dock rail with full-bleed hero card",
        R.string.fa_layout_panorama_label,
        R.string.fa_layout_panorama_summary,
    ),
    Classic(
        "classic",
        "KernelSU Classic",
        "Clean status card dashboard with bottom navigation bar",
        R.string.fa_layout_classic_label,
        R.string.fa_layout_classic_summary,
    );

    companion object {
        fun fromKey(key: String?): ForkAlloyHomeLayout =
            entries.firstOrNull { it.key == key } ?: Glass
    }
}

internal enum class ForkAlloyFontStyle(
    val key: String,
    val label: String,
    @StringRes val labelRes: Int,
) {
    HarmonyOs("harmonyos", "HarmonyOS Sans", R.string.fa_font_harmonyos),
    System("system", "System Default", R.string.fa_font_system);

    companion object {
        fun fromKey(key: String?): ForkAlloyFontStyle =
            entries.firstOrNull { it.key == key } ?: HarmonyOs
    }
}

internal enum class ForkAlloyThemeMode(
    val key: String,
    val label: String,
    @StringRes val labelRes: Int,
) {
    System("system", "System", R.string.fa_theme_system),
    Light("light", "Light", R.string.fa_theme_light),
    Dark("dark", "Dark", R.string.fa_theme_dark);

    companion object {
        fun fromKey(key: String?): ForkAlloyThemeMode =
            entries.firstOrNull { it.key == key } ?: System
    }
}

internal enum class ForkAlloyPerformanceMode(
    val key: String,
    val label: String,
    val summary: String,
    @StringRes val labelRes: Int,
) {
    Auto("auto", "Auto", "Uses Lite rendering on low-end hardware or Battery Saver", R.string.fa_perf_auto),
    Lite("lite", "Lite", "Disables live blur & wallpaper for smooth 60fps on any device", R.string.fa_perf_lite),
    Quality("quality", "Full Quality", "Full effects with static glass on low-end devices", R.string.fa_perf_quality);

    companion object {
        fun fromKey(key: String?): ForkAlloyPerformanceMode =
            entries.firstOrNull { it.key == key } ?: Auto
    }
}

internal enum class ForkAlloyWallpaperSlot(val key: String) {
    Light("light"),
    Dark("dark"),
}

@Immutable
internal data class ForkAlloyWallpaperCrop(
    val zoom: Float = 1f,
    val biasX: Float = 0f,
    val biasY: Float = 0f,
    val blurDp: Float = 0f,
    val dim: Float = 0f,
) {
    fun normalized(): ForkAlloyWallpaperCrop = ForkAlloyWallpaperCrop(
        zoom = zoom.takeIf { it.isFinite() }?.coerceIn(MIN_ZOOM, MAX_ZOOM) ?: MIN_ZOOM,
        biasX = biasX.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f,
        blurDp = blurDp.takeIf { it.isFinite() }?.coerceIn(0f, MAX_BLUR) ?: 0f,
        dim = dim.takeIf { it.isFinite() }?.coerceIn(0f, MAX_DIM) ?: 0f,
        biasY = biasY.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f,
    )

    companion object {
        const val MAX_BLUR = 24f
        const val MAX_DIM = 0.8f
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 2.5f
        val Default = ForkAlloyWallpaperCrop()
    }
}

/**
 * Classifies whether the host device should default to lightweight rendering to preserve memory,
 * GPU frame pacing, and battery on budget/low-RAM phones or older Android 12 devices.
 */
internal object ForkAlloyDeviceTier {
    private const val LOW_RAM_THRESHOLD_BYTES = 4_500_000_000L

    fun isLowEndHardware(
        isLowRamDevice: Boolean,
        totalRamBytes: Long,
        memoryClassMb: Int,
        cpuCores: Int,
        sdkInt: Int,
    ): Boolean = isLowRamDevice ||
        (totalRamBytes in 1L..LOW_RAM_THRESHOLD_BYTES) ||
        (memoryClassMb in 1..192) ||
        cpuCores <= 4 ||
        sdkInt < Build.VERSION_CODES.TIRAMISU

    @Volatile
    private var cachedHardwareLowEnd: Boolean? = null

    fun isLowEndDevice(context: Context): Boolean {
        cachedHardwareLowEnd?.let { return it }
        val appCtx = context.applicationContext ?: context
        val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val totalMem = if (am != null) {
            runCatching {
                ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.totalMem
            }.getOrDefault(0L)
        } else {
            0L
        }
        val detected = isLowEndHardware(
            isLowRamDevice = am?.isLowRamDevice == true,
            totalRamBytes = totalMem,
            memoryClassMb = am?.memoryClass ?: 256,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            sdkInt = Build.VERSION.SDK_INT,
        )
        cachedHardwareLowEnd = detected
        return detected
    }

    fun isPowerSaveMode(context: Context): Boolean {
        val appCtx = context.applicationContext ?: context
        val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return runCatching { pm.isPowerSaveMode }.getOrDefault(false)
    }
}

@Immutable
internal data class ForkAlloyUiPreferences(
    val blurEnabled: Boolean = true,
    val swipeBack: Boolean = true,
    val pagerMode: Int = 1,
    val studioJson: String = StudioStyle.EXAMPLE,
    val media: Map<String, String> = emptyMap(),
    val musicEnabled: Boolean = false,
    val homeLayout: ForkAlloyHomeLayout = ForkAlloyHomeLayout.Glass,
    val fontStyle: ForkAlloyFontStyle = ForkAlloyFontStyle.HarmonyOs,
    val themeMode: ForkAlloyThemeMode = ForkAlloyThemeMode.System,
    val performanceMode: ForkAlloyPerformanceMode = ForkAlloyPerformanceMode.Auto,
    val gridLayout: Boolean = false,
    val installedFirst: Boolean = true,
    val catalogSort: ForkAlloyCatalogSort = ForkAlloyCatalogSort.InstalledFirst,
    val disableAutoCheckUpdate: Boolean = false,
    val accentArgb: Long = 0L,
    val customLightWallpaperRev: Long = 0L,
    val customDarkWallpaperRev: Long = 0L,
    val separateDarkWallpaper: Boolean = false,
    val lightWallpaperCrop: ForkAlloyWallpaperCrop = ForkAlloyWallpaperCrop.Default,
    val darkWallpaperCrop: ForkAlloyWallpaperCrop = ForkAlloyWallpaperCrop.Default,
) {
    fun effectiveCatalogSort(): ForkAlloyCatalogSort =
        if (!installedFirst && catalogSort == ForkAlloyCatalogSort.InstalledFirst) {
            ForkAlloyCatalogSort.Alphabetical
        } else {
            catalogSort
        }

    fun withCatalogSort(sort: ForkAlloyCatalogSort): ForkAlloyUiPreferences = copy(
        catalogSort = sort,
        installedFirst = sort == ForkAlloyCatalogSort.InstalledFirst,
    )

    fun withInstalledFirst(enabled: Boolean): ForkAlloyUiPreferences =
        if (enabled) {
            copy(installedFirst = true, catalogSort = ForkAlloyCatalogSort.InstalledFirst)
        } else {
            val fallbackSort = if (catalogSort == ForkAlloyCatalogSort.InstalledFirst) {
                ForkAlloyCatalogSort.Alphabetical
            } else {
                catalogSort
            }
            copy(installedFirst = false, catalogSort = fallbackSort)
        }
    val hasCustomWallpaper: Boolean
        get() = customLightWallpaperRev > 0L || customDarkWallpaperRev > 0L

    fun hasCustomSlot(slot: ForkAlloyWallpaperSlot): Boolean = revisionFor(slot) > 0L

    fun revisionFor(slot: ForkAlloyWallpaperSlot): Long = when (slot) {
        ForkAlloyWallpaperSlot.Light -> customLightWallpaperRev
        ForkAlloyWallpaperSlot.Dark -> customDarkWallpaperRev
    }

    fun cropFor(slot: ForkAlloyWallpaperSlot): ForkAlloyWallpaperCrop = when (slot) {
        ForkAlloyWallpaperSlot.Light -> lightWallpaperCrop
        ForkAlloyWallpaperSlot.Dark -> darkWallpaperCrop
    }

    fun withSlotRevision(slot: ForkAlloyWallpaperSlot, revision: Long, resetCrop: Boolean = false): ForkAlloyUiPreferences =
        when (slot) {
            ForkAlloyWallpaperSlot.Light -> copy(
                customLightWallpaperRev = revision.coerceAtLeast(0L),
                lightWallpaperCrop = if (resetCrop) ForkAlloyWallpaperCrop.Default else lightWallpaperCrop,
            )
            ForkAlloyWallpaperSlot.Dark -> copy(
                customDarkWallpaperRev = revision.coerceAtLeast(0L),
                separateDarkWallpaper = if (revision > 0L) true else separateDarkWallpaper,
                darkWallpaperCrop = if (resetCrop) ForkAlloyWallpaperCrop.Default else darkWallpaperCrop,
            )
        }

    fun withSlotCrop(slot: ForkAlloyWallpaperSlot, crop: ForkAlloyWallpaperCrop): ForkAlloyUiPreferences {
        val normalized = crop.normalized()
        return when (slot) {
            ForkAlloyWallpaperSlot.Light -> copy(lightWallpaperCrop = normalized)
            ForkAlloyWallpaperSlot.Dark -> copy(darkWallpaperCrop = normalized)
        }
    }

    fun activeCustomSlot(isDark: Boolean): ForkAlloyWallpaperSlot? = when {
        isDark && separateDarkWallpaper && customDarkWallpaperRev > 0L -> ForkAlloyWallpaperSlot.Dark
        customLightWallpaperRev > 0L -> ForkAlloyWallpaperSlot.Light
        isDark && customDarkWallpaperRev > 0L -> ForkAlloyWallpaperSlot.Dark
        !isDark && !separateDarkWallpaper && customDarkWallpaperRev > 0L -> ForkAlloyWallpaperSlot.Dark
        else -> null
    }

    fun activeWallpaperRevision(isDark: Boolean): Long =
        activeCustomSlot(isDark)?.let(::revisionFor) ?: 0L

    fun activeWallpaperCrop(isDark: Boolean): ForkAlloyWallpaperCrop =
        activeCustomSlot(isDark)?.let(::cropFor) ?: ForkAlloyWallpaperCrop.Default

    // Live glass captures an entire pager layer. Keep the static material on
    // low-end hardware even when other effects have been forced on.
    fun canUseLiveGlass(deviceLowEnd: Boolean, powerSaveMode: Boolean, sdk: Int): Boolean =
        homeLayout == ForkAlloyHomeLayout.Glass && sdk >= 33 && !deviceLowEnd &&
            !isLiteActive(deviceLowEnd, powerSaveMode)

    fun isLiteActive(deviceLowEnd: Boolean, powerSaveMode: Boolean = false): Boolean = when (performanceMode) {
        ForkAlloyPerformanceMode.Lite -> true
        ForkAlloyPerformanceMode.Quality -> false
        ForkAlloyPerformanceMode.Auto -> deviceLowEnd || powerSaveMode
    }

    fun resolveDark(systemDark: Boolean): Boolean = when (themeMode) {
        ForkAlloyThemeMode.System -> systemDark
        ForkAlloyThemeMode.Light -> false
        ForkAlloyThemeMode.Dark -> true
    }

    fun resolveAccent(): Color? = accentArgb.takeIf { it != 0L }?.let { Color(it.toInt()) }
}

/**
 * UI-only preferences. Kept apart from the per-app patch switches, which live in the module's
 * remote store keyed by target package.
 */
internal object GlassPrefs {
    private const val STORE = "forkalloy-ui"
    private const val KEY_HOME_LAYOUT = "home_layout"
    private const val KEY_FONT_STYLE = "font_style"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_PERFORMANCE_MODE = "performance_mode"
    private const val KEY_GRID_LAYOUT = "grid_layout"
    private const val KEY_INSTALLED_FIRST = "installed_first"
    private const val KEY_CATALOG_SORT = "catalog_sort"
    private const val KEY_DISABLE_AUTO_CHECK_UPDATE = "disable_auto_check_update"
    private const val KEY_ACCENT_ARGB = "accent_argb"
    private const val KEY_WALLPAPER_LIGHT_REV = "wallpaper_light_rev"
    private const val KEY_WALLPAPER_DARK_REV = "wallpaper_dark_rev"
    private const val KEY_WALLPAPER_SEPARATE_DARK = "wallpaper_separate_dark"
    private const val KEY_WALLPAPER_LIGHT_ZOOM = "wallpaper_light_zoom"
    private const val KEY_WALLPAPER_LIGHT_BIAS_X = "wallpaper_light_bias_x"
    private const val KEY_WALLPAPER_LIGHT_BIAS_Y = "wallpaper_light_bias_y"
    private const val KEY_WALLPAPER_LIGHT_DIM = "wallpaper_light_dim"
    private const val KEY_WALLPAPER_LIGHT_BLUR = "wallpaper_light_blur"
    private const val KEY_WALLPAPER_DARK_ZOOM = "wallpaper_dark_zoom"
    private const val KEY_WALLPAPER_DARK_BIAS_X = "wallpaper_dark_bias_x"
    private const val KEY_WALLPAPER_DARK_BIAS_Y = "wallpaper_dark_bias_y"
    private const val KEY_WALLPAPER_DARK_DIM = "wallpaper_dark_dim"
    private const val KEY_WALLPAPER_DARK_BLUR = "wallpaper_dark_blur"

    fun load(context: Context): ForkAlloyUiPreferences {
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        val installedFirst = prefs.getBoolean(KEY_INSTALLED_FIRST, true)
        val savedSort = prefs.getString(KEY_CATALOG_SORT, null)?.let { key ->
            runCatching { ForkAlloyCatalogSort.valueOf(key) }.getOrNull()
        }
        val catalogSort = savedSort ?: if (installedFirst) {
            ForkAlloyCatalogSort.InstalledFirst
        } else {
            ForkAlloyCatalogSort.Alphabetical
        }
        return ForkAlloyUiPreferences(
            homeLayout = ForkAlloyHomeLayout.fromKey(prefs.getString(KEY_HOME_LAYOUT, null)),
            blurEnabled = prefs.getBoolean("glass_blur", true),
            swipeBack = prefs.getBoolean("swipe_back", true),
            pagerMode = prefs.getInt("pager_mode", 1).coerceIn(0, 2),
            studioJson = prefs.getString("studio_json", null) ?: StudioStyle.EXAMPLE,
            media = studioSlots.mapNotNull { slot ->
                prefs.getString("studio_$slot", null)?.let { slot to it }
            }.toMap(),
            musicEnabled = prefs.getBoolean("studio_audio", false),
            fontStyle = ForkAlloyFontStyle.fromKey(prefs.getString(KEY_FONT_STYLE, null)),
            themeMode = ForkAlloyThemeMode.fromKey(prefs.getString(KEY_THEME, "dark")),
            performanceMode = ForkAlloyPerformanceMode.fromKey(prefs.getString(KEY_PERFORMANCE_MODE, null)),
            gridLayout = prefs.getBoolean(KEY_GRID_LAYOUT, false),
            installedFirst = catalogSort == ForkAlloyCatalogSort.InstalledFirst,
            catalogSort = catalogSort,
            disableAutoCheckUpdate = prefs.getBoolean(KEY_DISABLE_AUTO_CHECK_UPDATE, false),
            accentArgb = prefs.getLong(KEY_ACCENT_ARGB, 0L),
            customLightWallpaperRev = prefs.getLong(KEY_WALLPAPER_LIGHT_REV, 0L).coerceAtLeast(0L),
            customDarkWallpaperRev = prefs.getLong(KEY_WALLPAPER_DARK_REV, 0L).coerceAtLeast(0L),
            separateDarkWallpaper = prefs.getBoolean(KEY_WALLPAPER_SEPARATE_DARK, false),
            lightWallpaperCrop = ForkAlloyWallpaperCrop(
                zoom = prefs.getFloat(KEY_WALLPAPER_LIGHT_ZOOM, ForkAlloyWallpaperCrop.MIN_ZOOM),
                biasX = prefs.getFloat(KEY_WALLPAPER_LIGHT_BIAS_X, 0f),
                biasY = prefs.getFloat(KEY_WALLPAPER_LIGHT_BIAS_Y, 0f),
                dim = prefs.getFloat(KEY_WALLPAPER_LIGHT_DIM, 0f),
                blurDp = prefs.getFloat(KEY_WALLPAPER_LIGHT_BLUR, 0f),
            ).normalized(),
            darkWallpaperCrop = ForkAlloyWallpaperCrop(
                zoom = prefs.getFloat(KEY_WALLPAPER_DARK_ZOOM, ForkAlloyWallpaperCrop.MIN_ZOOM),
                biasX = prefs.getFloat(KEY_WALLPAPER_DARK_BIAS_X, 0f),
                biasY = prefs.getFloat(KEY_WALLPAPER_DARK_BIAS_Y, 0f),
                dim = prefs.getFloat(KEY_WALLPAPER_DARK_DIM, 0f),
                blurDp = prefs.getFloat(KEY_WALLPAPER_DARK_BLUR, 0f),
            ).normalized(),
        )
    }

    fun save(context: Context, value: ForkAlloyUiPreferences) {
        val lightCrop = value.lightWallpaperCrop.normalized()
        val darkCrop = value.darkWallpaperCrop.normalized()
        val effectiveSort = value.effectiveCatalogSort()
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
            .putBoolean("glass_blur", value.blurEnabled)
            .putBoolean("swipe_back", value.swipeBack)
            .putInt("pager_mode", value.pagerMode)
            .putString("studio_json", value.studioJson)
            .putBoolean("studio_audio", value.musicEnabled)
            .apply { studioSlots.forEach { putString("studio_$it", value.media[it]) } }
            .putString(KEY_HOME_LAYOUT, value.homeLayout.key)
            .putString(KEY_FONT_STYLE, value.fontStyle.key)
            .putString(KEY_THEME, value.themeMode.key)
            .putString(KEY_PERFORMANCE_MODE, value.performanceMode.key)
            .putBoolean(KEY_GRID_LAYOUT, value.gridLayout)
            .putBoolean(KEY_INSTALLED_FIRST, effectiveSort == ForkAlloyCatalogSort.InstalledFirst)
            .putString(KEY_CATALOG_SORT, effectiveSort.name)
            .putBoolean(KEY_DISABLE_AUTO_CHECK_UPDATE, value.disableAutoCheckUpdate)
            .putLong(KEY_ACCENT_ARGB, value.accentArgb)
            .putLong(KEY_WALLPAPER_LIGHT_REV, value.customLightWallpaperRev)
            .putLong(KEY_WALLPAPER_DARK_REV, value.customDarkWallpaperRev)
            .putBoolean(KEY_WALLPAPER_SEPARATE_DARK, value.separateDarkWallpaper)
            .putFloat(KEY_WALLPAPER_LIGHT_ZOOM, lightCrop.zoom)
            .putFloat(KEY_WALLPAPER_LIGHT_BIAS_X, lightCrop.biasX)
            .putFloat(KEY_WALLPAPER_LIGHT_BIAS_Y, lightCrop.biasY)
            .putFloat(KEY_WALLPAPER_LIGHT_DIM, lightCrop.dim)
            .putFloat(KEY_WALLPAPER_LIGHT_BLUR, lightCrop.blurDp)
            .putFloat(KEY_WALLPAPER_DARK_ZOOM, darkCrop.zoom)
            .putFloat(KEY_WALLPAPER_DARK_BIAS_X, darkCrop.biasX)
            .putFloat(KEY_WALLPAPER_DARK_BIAS_Y, darkCrop.biasY)
            .putFloat(KEY_WALLPAPER_DARK_DIM, darkCrop.dim)
            .putFloat(KEY_WALLPAPER_DARK_BLUR, darkCrop.blurDp)
            .apply()
    }
}
