package io.github.nexalloy.activity

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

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

internal enum class ForkAlloyPerformanceMode(val key: String, val label: String, val summary: String) {
    Auto("auto", "Auto", "Uses Lite rendering on low-end hardware or Battery Saver"),
    Lite("lite", "Lite", "Disables live blur & wallpaper for smooth 60fps on any device"),
    Quality("quality", "Full Quality", "Always renders wallpaper & blur effects regardless of hardware tier");

    companion object {
        fun fromKey(key: String?): ForkAlloyPerformanceMode =
            entries.firstOrNull { it.key == key } ?: Auto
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
    val homeLayout: ForkAlloyHomeLayout = ForkAlloyHomeLayout.Panorama,
    val fontStyle: ForkAlloyFontStyle = ForkAlloyFontStyle.HarmonyOs,
    val themeMode: ForkAlloyThemeMode = ForkAlloyThemeMode.System,
    val performanceMode: ForkAlloyPerformanceMode = ForkAlloyPerformanceMode.Auto,
    val gridLayout: Boolean = false,
    val installedFirst: Boolean = true,
    val accentArgb: Long = 0L,
) {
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
    private const val KEY_ACCENT_ARGB = "accent_argb"

    fun load(context: Context): ForkAlloyUiPreferences {
        val prefs = context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
        return ForkAlloyUiPreferences(
            homeLayout = ForkAlloyHomeLayout.fromKey(prefs.getString(KEY_HOME_LAYOUT, null)),
            fontStyle = ForkAlloyFontStyle.fromKey(prefs.getString(KEY_FONT_STYLE, null)),
            themeMode = ForkAlloyThemeMode.fromKey(prefs.getString(KEY_THEME, null)),
            performanceMode = ForkAlloyPerformanceMode.fromKey(prefs.getString(KEY_PERFORMANCE_MODE, null)),
            gridLayout = prefs.getBoolean(KEY_GRID_LAYOUT, false),
            installedFirst = prefs.getBoolean(KEY_INSTALLED_FIRST, true),
            accentArgb = prefs.getLong(KEY_ACCENT_ARGB, 0L),
        )
    }

    fun save(context: Context, value: ForkAlloyUiPreferences) {
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit()
            .putString(KEY_HOME_LAYOUT, value.homeLayout.key)
            .putString(KEY_FONT_STYLE, value.fontStyle.key)
            .putString(KEY_THEME, value.themeMode.key)
            .putString(KEY_PERFORMANCE_MODE, value.performanceMode.key)
            .putBoolean(KEY_GRID_LAYOUT, value.gridLayout)
            .putBoolean(KEY_INSTALLED_FIRST, value.installedFirst)
            .putLong(KEY_ACCENT_ARGB, value.accentArgb)
            .apply()
    }
}
