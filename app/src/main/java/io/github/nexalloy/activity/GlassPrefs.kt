package io.github.nexalloy.activity

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import io.github.neoruaa.glasmio.core.GlassAppearance

internal enum class ForkAlloyUiStyle(val key: String, val label: String, val summary: String) {
    Miuix("miuix", "Miuix", "HyperOS / Aster & KernelSU aesthetic — crisp, fast & lightweight"),
    LiquidGlass("liquid_glass", "Liquid Glass", "iOS 27 Glasmio refractive surfaces & translucent chrome");

    companion object {
        fun fromKey(key: String?): ForkAlloyUiStyle =
            entries.firstOrNull { it.key == key } ?: Miuix
    }
}

internal enum class ForkAlloyHomeLayout(val key: String, val label: String, val summary: String) {
    Panorama("panorama", "Aster Panorama", "Left vertical clock & dock rail with full-bleed hero card"),
    Classic("classic", "KernelSU Classic", "Clean status card dashboard with bottom navigation bar");

    companion object {
        fun fromKey(key: String?): ForkAlloyHomeLayout =
            entries.firstOrNull { it.key == key } ?: Panorama
    }
}

internal enum class ForkAlloyFontStyle(val key: String, val label: String) {
    HarmonyOs("harmonyos", "HarmonyOS Sans"),
    System("system", "System Default");

    companion object {
        fun fromKey(key: String?): ForkAlloyFontStyle =
            entries.firstOrNull { it.key == key } ?: HarmonyOs
    }
}

internal enum class ForkAlloyThemeMode(val key: String, val label: String) {
    System("system", "System"),
    Light("light", "Light"),
    Dark("dark", "Dark");

    companion object {
        fun fromKey(key: String?): ForkAlloyThemeMode =
            entries.firstOrNull { it.key == key } ?: System
    }
}

internal enum class ForkAlloySurfaceStyle(val key: String, val label: String, val summary: String) {
    Clean("clean", "Standard", "Crisp iOS grouped canvas without live wallpaper"),
    Regular("regular", "Regular Glass", "Frosted Liquid Glass surfaces over sculpted silk wallpaper"),
    Clear("clear", "Clear Glass", "Minimal-diffusion refractive glass over sculpted silk wallpaper");

    val usesWallpaper: Boolean get() = this != Clean

    companion object {
        fun fromKey(key: String?): ForkAlloySurfaceStyle =
            entries.firstOrNull { it.key == key } ?: Regular
    }
}

internal enum class ForkAlloyPerformanceMode(val key: String, val label: String, val summary: String) {
    Auto("auto", "Auto", "Uses Lite rendering on low-end hardware or Battery Saver"),
    Lite("lite", "Lite", "Disables live blur, shaders & wallpaper for smooth 60fps on any device"),
    Quality("quality", "Full Glass", "Always renders Liquid Glass effects regardless of hardware tier");

    companion object {
        fun fromKey(key: String?): ForkAlloyPerformanceMode =
            entries.firstOrNull { it.key == key } ?: Auto
    }
}

/**
 * Classifies whether the host device should default to lightweight rendering to preserve memory,
 * GPU frame pacing, and battery on budget/low-RAM phones or older Android 12 devices without AGSL.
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
    val uiStyle: ForkAlloyUiStyle = ForkAlloyUiStyle.Miuix,
    val homeLayout: ForkAlloyHomeLayout = ForkAlloyHomeLayout.Panorama,
    val fontStyle: ForkAlloyFontStyle = ForkAlloyFontStyle.HarmonyOs,
    val themeMode: ForkAlloyThemeMode = ForkAlloyThemeMode.System,
    val surfaceStyle: ForkAlloySurfaceStyle = ForkAlloySurfaceStyle.Regular,
    val performanceMode: ForkAlloyPerformanceMode = ForkAlloyPerformanceMode.Auto,
    val reduceTransparency: Boolean = false,
    val hdrEffects: Boolean = false,
    val adaptiveGlass: Boolean = false,
    val separateSearchItem: Boolean = true,
    val gridLayout: Boolean = false,
    val installedFirst: Boolean = true,
    val accentArgb: Long = 0L,
) {
    val hdrOutput: Boolean get() = hdrEffects && !reduceTransparency

    fun isLiteActive(deviceLowEnd: Boolean, powerSaveMode: Boolean = false): Boolean = when (performanceMode) {
        ForkAlloyPerformanceMode.Lite -> true
        ForkAlloyPerformanceMode.Quality -> false
        ForkAlloyPerformanceMode.Auto -> deviceLowEnd || powerSaveMode
    }

    fun effectiveReduceTransparency(deviceLowEnd: Boolean, powerSaveMode: Boolean = false): Boolean =
        reduceTransparency || isLiteActive(deviceLowEnd, powerSaveMode)

    fun effectiveSurfaceStyle(deviceLowEnd: Boolean, powerSaveMode: Boolean = false): ForkAlloySurfaceStyle =
        if (effectiveReduceTransparency(deviceLowEnd, powerSaveMode)) ForkAlloySurfaceStyle.Clean else surfaceStyle

    fun effectiveHdrOutput(deviceLowEnd: Boolean, powerSaveMode: Boolean = false): Boolean =
        hdrEffects && !effectiveReduceTransparency(deviceLowEnd, powerSaveMode)

    fun toGlassAppearance(deviceLowEnd: Boolean, powerSaveMode: Boolean = false): GlassAppearance {
        val reduced = effectiveReduceTransparency(deviceLowEnd, powerSaveMode)
        return GlassAppearance(
            liquidGlassEnabled = !reduced,
            reduceTransparency = reduced,
            adaptiveColorScheme = adaptiveGlass && !reduced,
        )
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
    private const val KEY_UI_STYLE = "ui_style"
    private const val KEY_HOME_LAYOUT = "home_layout"
    private const val KEY_FONT_STYLE = "font_style"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_SURFACE = "surface_style"
    private const val KEY_PERFORMANCE_MODE = "performance_mode"
    private const val KEY_REDUCE = "reduce_transparency"
    private const val KEY_HDR = "hdr_effects"
    private const val KEY_ADAPTIVE = "adaptive_glass"
    private const val KEY_SEPARATE_SEARCH = "separate_search_item"
    private const val KEY_GRID_LAYOUT = "grid_layout"
    private const val KEY_INSTALLED_FIRST = "installed_first"
    private const val KEY_ACCENT_ARGB = "accent_argb"

    fun load(context: Context): ForkAlloyUiPreferences {
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        return ForkAlloyUiPreferences(
            uiStyle = ForkAlloyUiStyle.fromKey(prefs.getString(KEY_UI_STYLE, null)),
            homeLayout = ForkAlloyHomeLayout.fromKey(prefs.getString(KEY_HOME_LAYOUT, null)),
            fontStyle = ForkAlloyFontStyle.fromKey(prefs.getString(KEY_FONT_STYLE, null)),
            themeMode = ForkAlloyThemeMode.fromKey(prefs.getString(KEY_THEME, null)),
            surfaceStyle = ForkAlloySurfaceStyle.fromKey(prefs.getString(KEY_SURFACE, null)),
            performanceMode = ForkAlloyPerformanceMode.fromKey(prefs.getString(KEY_PERFORMANCE_MODE, null)),
            reduceTransparency = prefs.getBoolean(KEY_REDUCE, false),
            hdrEffects = prefs.getBoolean(KEY_HDR, false),
            adaptiveGlass = prefs.getBoolean(KEY_ADAPTIVE, false),
            separateSearchItem = prefs.getBoolean(KEY_SEPARATE_SEARCH, true),
            gridLayout = prefs.getBoolean(KEY_GRID_LAYOUT, false),
            installedFirst = prefs.getBoolean(KEY_INSTALLED_FIRST, true),
            accentArgb = prefs.getLong(KEY_ACCENT_ARGB, 0L),
        )
    }

    fun save(context: Context, value: ForkAlloyUiPreferences) {
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_UI_STYLE, value.uiStyle.key)
            .putString(KEY_HOME_LAYOUT, value.homeLayout.key)
            .putString(KEY_FONT_STYLE, value.fontStyle.key)
            .putString(KEY_THEME, value.themeMode.key)
            .putString(KEY_SURFACE, value.surfaceStyle.key)
            .putString(KEY_PERFORMANCE_MODE, value.performanceMode.key)
            .putBoolean(KEY_REDUCE, value.reduceTransparency)
            .putBoolean(KEY_HDR, value.hdrEffects)
            .putBoolean(KEY_ADAPTIVE, value.adaptiveGlass)
            .putBoolean(KEY_SEPARATE_SEARCH, value.separateSearchItem)
            .putBoolean(KEY_GRID_LAYOUT, value.gridLayout)
            .putBoolean(KEY_INSTALLED_FIRST, value.installedFirst)
            .putLong(KEY_ACCENT_ARGB, value.accentArgb)
            .apply()
    }
}
