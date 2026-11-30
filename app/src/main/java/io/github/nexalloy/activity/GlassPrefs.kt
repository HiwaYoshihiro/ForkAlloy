package io.github.nexalloy.activity

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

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
    Clean("clean", "Standard", "Crisp iOS grouped canvas with a Liquid Glass hero card"),
    Regular("regular", "Regular Glass", "Frosted Liquid Glass surfaces over sculpted silk wallpaper"),
    Clear("clear", "Clear Glass", "Minimal-diffusion refractive glass over sculpted silk wallpaper");

    val usesWallpaper: Boolean get() = this != Clean

    companion object {
        fun fromKey(key: String?): ForkAlloySurfaceStyle =
            entries.firstOrNull { it.key == key } ?: Regular
    }
}

@Immutable
internal data class ForkAlloyUiPreferences(
    val themeMode: ForkAlloyThemeMode = ForkAlloyThemeMode.System,
    val surfaceStyle: ForkAlloySurfaceStyle = ForkAlloySurfaceStyle.Regular,
    val reduceTransparency: Boolean = false,
    val hdrEffects: Boolean = false,
    val adaptiveGlass: Boolean = false,
    val separateSearchItem: Boolean = true,
    val gridLayout: Boolean = true,
    val installedFirst: Boolean = true,
    val accentArgb: Long = 0L,
) {
    val hdrOutput: Boolean get() = hdrEffects && !reduceTransparency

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
    private const val KEY_THEME = "theme_mode"
    private const val KEY_SURFACE = "surface_style"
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
            themeMode = ForkAlloyThemeMode.fromKey(prefs.getString(KEY_THEME, null)),
            surfaceStyle = ForkAlloySurfaceStyle.fromKey(prefs.getString(KEY_SURFACE, null)),
            reduceTransparency = prefs.getBoolean(KEY_REDUCE, false),
            hdrEffects = prefs.getBoolean(KEY_HDR, false),
            adaptiveGlass = prefs.getBoolean(KEY_ADAPTIVE, false),
            separateSearchItem = prefs.getBoolean(KEY_SEPARATE_SEARCH, true),
            gridLayout = prefs.getBoolean(KEY_GRID_LAYOUT, true),
            installedFirst = prefs.getBoolean(KEY_INSTALLED_FIRST, true),
            accentArgb = prefs.getLong(KEY_ACCENT_ARGB, 0L),
        )
    }

    fun save(context: Context, value: ForkAlloyUiPreferences) {
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, value.themeMode.key)
            .putString(KEY_SURFACE, value.surfaceStyle.key)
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
