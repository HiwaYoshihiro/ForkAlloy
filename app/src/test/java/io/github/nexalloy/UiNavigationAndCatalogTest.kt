package io.github.nexalloy

import androidx.compose.ui.graphics.Color
import io.github.nexalloy.activity.ForkAlloyCatalogFilter
import io.github.nexalloy.activity.ForkAlloyCatalogSort
import io.github.nexalloy.activity.ForkAlloyDeviceTier
import io.github.nexalloy.activity.ForkAlloyFontStyle
import io.github.nexalloy.activity.ForkAlloyHomeLayout
import io.github.nexalloy.activity.ForkAlloyPerformanceMode
import io.github.nexalloy.activity.ForkAlloyThemeMode
import io.github.nexalloy.activity.ForkAlloyUiPreferences
import io.github.nexalloy.activity.sortAndFilterCatalog
import io.github.nexalloy.activity.timeGreetingForHour
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UiNavigationAndCatalogTest {

    private data class FakeApp(val name: String, val pkg: String, val patches: Int)

    @Test
    fun `sortAndFilterCatalog orders by installed status alphabet and patch count`() {
        val yt = FakeApp("YouTube", "com.google.android.youtube", 42)
        val ig = FakeApp("Instagram", "com.instagram.android", 11)
        val zalo = FakeApp("Zalo", "com.zing.zalo", 21)
        val apps = listOf(zalo, ig, yt)
        val installed = mapOf("com.instagram.android" to "350.0", "com.zing.zalo" to "24.10")

        val byInstalledFirst = sortAndFilterCatalog(
            items = apps,
            packageName = { it.pkg },
            appName = { it.name },
            patchCount = { it.patches },
            installedVersions = installed,
            sort = ForkAlloyCatalogSort.InstalledFirst,
            filter = ForkAlloyCatalogFilter.All,
        )
        assertEquals(listOf("Instagram", "Zalo", "YouTube"), byInstalledFirst.map { it.name })

        val byAlpha = sortAndFilterCatalog(
            items = apps,
            packageName = { it.pkg },
            appName = { it.name },
            patchCount = { it.patches },
            installedVersions = installed,
            sort = ForkAlloyCatalogSort.Alphabetical,
            filter = ForkAlloyCatalogFilter.All,
        )
        assertEquals(listOf("Instagram", "YouTube", "Zalo"), byAlpha.map { it.name })

        val byMostPatches = sortAndFilterCatalog(
            items = apps,
            packageName = { it.pkg },
            appName = { it.name },
            patchCount = { it.patches },
            installedVersions = installed,
            sort = ForkAlloyCatalogSort.MostPatches,
            filter = ForkAlloyCatalogFilter.All,
        )
        assertEquals(listOf("YouTube", "Zalo", "Instagram"), byMostPatches.map { it.name })

        val installedOnly = sortAndFilterCatalog(
            items = apps,
            packageName = { it.pkg },
            appName = { it.name },
            patchCount = { it.patches },
            installedVersions = installed,
            sort = ForkAlloyCatalogSort.Alphabetical,
            filter = ForkAlloyCatalogFilter.Installed,
        )
        assertEquals(listOf("Instagram", "Zalo"), installedOnly.map { it.name })

        val availableOnly = sortAndFilterCatalog(
            items = apps,
            packageName = { it.pkg },
            appName = { it.name },
            patchCount = { it.patches },
            installedVersions = installed,
            sort = ForkAlloyCatalogSort.InstalledFirst,
            filter = ForkAlloyCatalogFilter.Uninstalled,
        )
        assertEquals(listOf("YouTube"), availableOnly.map { it.name })
    }

    @Test
    fun `ForkAlloyUiPreferences defaults to Panorama HarmonyOS Sans and preserves copy semantics`() {
        val defaults = ForkAlloyUiPreferences()
        assertEquals(ForkAlloyHomeLayout.Panorama, defaults.homeLayout)
        assertEquals(ForkAlloyFontStyle.HarmonyOs, defaults.fontStyle)
        assertEquals(ForkAlloyThemeMode.System, defaults.themeMode)
        assertEquals(ForkAlloyPerformanceMode.Auto, defaults.performanceMode)
        assertTrue(defaults.installedFirst)
        assertFalse(defaults.gridLayout)
        assertEquals(0L, defaults.accentArgb)
        assertNull(defaults.resolveAccent())

        assertTrue(defaults.resolveDark(systemDark = true))
        assertFalse(defaults.resolveDark(systemDark = false))
        assertFalse(defaults.copy(themeMode = ForkAlloyThemeMode.Light).resolveDark(systemDark = true))
        assertTrue(defaults.copy(themeMode = ForkAlloyThemeMode.Dark).resolveDark(systemDark = false))

        assertEquals(ForkAlloyHomeLayout.Panorama, ForkAlloyHomeLayout.fromKey("unknown"))
        assertEquals(ForkAlloyHomeLayout.Classic, ForkAlloyHomeLayout.fromKey("classic"))
        assertEquals(ForkAlloyFontStyle.HarmonyOs, ForkAlloyFontStyle.fromKey("unknown"))
        assertEquals(ForkAlloyFontStyle.System, ForkAlloyFontStyle.fromKey("system"))
        assertEquals(ForkAlloyThemeMode.System, ForkAlloyThemeMode.fromKey("unknown"))
        assertEquals(ForkAlloyPerformanceMode.Auto, ForkAlloyPerformanceMode.fromKey("unknown"))

        assertEquals("Good morning", timeGreetingForHour(8))
        assertEquals("Good afternoon", timeGreetingForHour(14))
        assertEquals("Good evening", timeGreetingForHour(20))
        assertEquals("Good night", timeGreetingForHour(1))

        val updated = defaults.copy(installedFirst = false, accentArgb = 0xFF0A84FFL)
        assertFalse(updated.installedFirst)
        assertEquals(defaults.gridLayout, updated.gridLayout)
        val resolvedAccent = updated.resolveAccent()
        assertNotNull(resolvedAccent)
        assertEquals(Color(0xFF0A84FF), resolvedAccent)
    }

    @Test
    fun `ForkAlloyDeviceTier and performanceMode resolve Lite rendering safely for low-end devices`() {
        // Low-RAM, <=4GB total RAM, <=4 cores, or Android 12 (API 32) classify as low-end.
        assertTrue(ForkAlloyDeviceTier.isLowEndHardware(true, 8_000_000_000L, 512, 8, 35))
        assertTrue(ForkAlloyDeviceTier.isLowEndHardware(false, 4_000_000_000L, 256, 8, 35))
        assertTrue(ForkAlloyDeviceTier.isLowEndHardware(false, 8_000_000_000L, 192, 8, 35))
        assertTrue(ForkAlloyDeviceTier.isLowEndHardware(false, 8_000_000_000L, 256, 4, 35))
        assertTrue(ForkAlloyDeviceTier.isLowEndHardware(false, 8_000_000_000L, 256, 8, 32))
        // Modern mid-range/flagship device (8GB RAM, 8 cores, Android 13+) does not trigger Lite in Auto mode.
        assertFalse(ForkAlloyDeviceTier.isLowEndHardware(false, 8_000_000_000L, 256, 8, 33))

        val autoPrefs = ForkAlloyUiPreferences(performanceMode = ForkAlloyPerformanceMode.Auto)
        assertFalse(autoPrefs.isLiteActive(deviceLowEnd = false, powerSaveMode = false))
        assertTrue(autoPrefs.isLiteActive(deviceLowEnd = true, powerSaveMode = false))
        assertTrue(autoPrefs.isLiteActive(deviceLowEnd = false, powerSaveMode = true))

        val qualityPrefs = autoPrefs.copy(performanceMode = ForkAlloyPerformanceMode.Quality)
        assertFalse(qualityPrefs.isLiteActive(deviceLowEnd = true, powerSaveMode = true))

        val forcedLitePrefs = autoPrefs.copy(performanceMode = ForkAlloyPerformanceMode.Lite)
        assertTrue(forcedLitePrefs.isLiteActive(deviceLowEnd = false, powerSaveMode = false))
    }
}
