package io.github.nexalloy

import androidx.compose.ui.graphics.Color
import io.github.nexalloy.activity.ForkAlloyCatalogFilter
import io.github.nexalloy.activity.ForkAlloyCatalogSort
import io.github.nexalloy.activity.ForkAlloyDeviceTier
import io.github.nexalloy.activity.ForkAlloyFontStyle
import io.github.nexalloy.activity.ForkAlloyHomeLayout
import io.github.nexalloy.activity.ForkAlloyPerformanceMode
import io.github.nexalloy.activity.ForkAlloySurfaceStyle
import io.github.nexalloy.activity.ForkAlloyUiPreferences
import io.github.nexalloy.activity.ForkAlloyUiStyle
import io.github.nexalloy.activity.ROUTE_ABOUT
import io.github.nexalloy.activity.ROUTE_APPS
import io.github.nexalloy.activity.ROUTE_HOME
import io.github.nexalloy.activity.ROUTE_MODULE
import io.github.nexalloy.activity.timeGreetingForHour
import io.github.nexalloy.activity.topLevelRoutes
import io.github.nexalloy.activity.appDetailName
import io.github.nexalloy.activity.appDetailPatch
import io.github.nexalloy.activity.appRoute
import io.github.nexalloy.activity.entryKey
import io.github.nexalloy.activity.entryLevel
import io.github.nexalloy.activity.entryTabKey
import io.github.nexalloy.activity.groupedListAlphaFor
import io.github.nexalloy.activity.isAppDetailRoute
import io.github.nexalloy.activity.routeName
import io.github.nexalloy.activity.sortAndFilterCatalog
import io.github.nexalloy.activity.usesTabTransition
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UiNavigationAndCatalogTest {

    private data class FakeApp(val name: String, val pkg: String, val patches: Int)

    @Test
    fun `tab entry keys encode route tab and hierarchy level cleanly`() {
        val appsRoot = entryKey(ROUTE_APPS, tab = ROUTE_APPS, level = 0, id = "root-a")
        val detail = entryKey(appRoute("YouTube", "Hide Ads"), tab = ROUTE_APPS, level = 1, id = "yt-1")
        val moduleRoot = entryKey(ROUTE_MODULE, tab = ROUTE_MODULE, level = 0, id = "mod-a")

        assertEquals(ROUTE_APPS, appsRoot.routeName())
        assertEquals(ROUTE_APPS, appsRoot.entryTabKey())
        assertEquals(0, appsRoot.entryLevel())

        assertTrue(detail.routeName().isAppDetailRoute())
        assertEquals("YouTube", detail.routeName().appDetailName())
        assertEquals("Hide Ads", detail.routeName().appDetailPatch())
        assertEquals(ROUTE_APPS, detail.entryTabKey())
        assertEquals(1, detail.entryLevel())

        assertNull(entryKey(appRoute("Reddit"), tab = ROUTE_APPS, level = 1, id = "r-1").routeName().appDetailPatch())

        // Tab switch uses cross-fade tab transition even when leaving a nested detail page.
        assertTrue(usesTabTransition(appsRoot, moduleRoot))
        assertTrue(usesTabTransition(detail, moduleRoot))
        // Push & Pop inside same tab keep native iOS horizontal slide transition.
        assertFalse(usesTabTransition(appsRoot, detail))
        assertFalse(usesTabTransition(detail, appsRoot))

        // Top-level navigation uses Home, Apps, and Settings (About is a pushed detail inside Settings).
        assertEquals(listOf(ROUTE_HOME, ROUTE_APPS, ROUTE_MODULE), topLevelRoutes)
        assertFalse(ROUTE_ABOUT in topLevelRoutes)
        val aboutPage = entryKey(ROUTE_ABOUT, tab = ROUTE_MODULE, level = 1, id = "about-1")
        assertFalse(usesTabTransition(moduleRoot, aboutPage))
        assertFalse(usesTabTransition(aboutPage, moduleRoot))
        assertTrue(usesTabTransition(appsRoot, aboutPage))
    }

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
    fun `ForkAlloyUiPreferences defaults to Miuix Panorama HarmonyOS Sans and preserves copy semantics`() {
        val defaults = ForkAlloyUiPreferences()
        assertEquals(ForkAlloyUiStyle.Miuix, defaults.uiStyle)
        assertEquals(ForkAlloyHomeLayout.Panorama, defaults.homeLayout)
        assertEquals(ForkAlloyFontStyle.HarmonyOs, defaults.fontStyle)
        assertTrue(defaults.installedFirst)
        assertFalse(defaults.gridLayout)
        assertTrue(defaults.separateSearchItem)
        assertEquals(ForkAlloySurfaceStyle.Regular, defaults.surfaceStyle)
        assertEquals(0L, defaults.accentArgb)
        assertNull(defaults.resolveAccent())

        assertEquals(ForkAlloyUiStyle.Miuix, ForkAlloyUiStyle.fromKey("unknown"))
        assertEquals(ForkAlloyUiStyle.LiquidGlass, ForkAlloyUiStyle.fromKey("liquid_glass"))
        assertEquals(ForkAlloyHomeLayout.Panorama, ForkAlloyHomeLayout.fromKey("unknown"))
        assertEquals(ForkAlloyHomeLayout.Classic, ForkAlloyHomeLayout.fromKey("classic"))
        assertEquals(ForkAlloyFontStyle.HarmonyOs, ForkAlloyFontStyle.fromKey("unknown"))
        assertEquals(ForkAlloyFontStyle.System, ForkAlloyFontStyle.fromKey("system"))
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
    fun `ForkAlloySurfaceStyle and groupedListAlphaFor scale translucency consistently`() {
        assertEquals(ForkAlloySurfaceStyle.Regular, ForkAlloySurfaceStyle.fromKey("unknown-style"))
        assertEquals(1f, groupedListAlphaFor(ForkAlloySurfaceStyle.Clean, isDark = false))
        assertEquals(1f, groupedListAlphaFor(ForkAlloySurfaceStyle.Clean, isDark = true))
        assertEquals(0.78f, groupedListAlphaFor(ForkAlloySurfaceStyle.Regular, isDark = false))
        assertEquals(0.66f, groupedListAlphaFor(ForkAlloySurfaceStyle.Regular, isDark = true))
        assertEquals(0.56f, groupedListAlphaFor(ForkAlloySurfaceStyle.Clear, isDark = false))
        assertEquals(0.46f, groupedListAlphaFor(ForkAlloySurfaceStyle.Clear, isDark = true))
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

        val autoPrefs = ForkAlloyUiPreferences(
            surfaceStyle = ForkAlloySurfaceStyle.Regular,
            performanceMode = ForkAlloyPerformanceMode.Auto,
            adaptiveGlass = true,
            hdrEffects = true,
        )
        // Auto on flagship (no battery saver) keeps full Liquid Glass.
        assertFalse(autoPrefs.isLiteActive(deviceLowEnd = false, powerSaveMode = false))
        assertEquals(ForkAlloySurfaceStyle.Regular, autoPrefs.effectiveSurfaceStyle(false, false))
        assertTrue(autoPrefs.effectiveHdrOutput(false, false))
        val flagshipAppearance = autoPrefs.toGlassAppearance(false, false)
        assertTrue(flagshipAppearance.liquidGlassEnabled)
        assertFalse(flagshipAppearance.reduceTransparency)
        assertTrue(flagshipAppearance.adaptiveColorScheme)

        // Auto on low-end device or Battery Saver engages Lite without mutating user surfaceStyle.
        assertTrue(autoPrefs.isLiteActive(deviceLowEnd = true, powerSaveMode = false))
        assertTrue(autoPrefs.isLiteActive(deviceLowEnd = false, powerSaveMode = true))
        assertEquals(ForkAlloySurfaceStyle.Clean, autoPrefs.effectiveSurfaceStyle(true, false))
        assertFalse(autoPrefs.effectiveHdrOutput(true, false))
        val liteAppearance = autoPrefs.toGlassAppearance(true, false)
        assertFalse(liteAppearance.liquidGlassEnabled)
        assertTrue(liteAppearance.reduceTransparency)
        assertFalse(liteAppearance.adaptiveColorScheme)

        // Explicit Quality mode overrides low-end Auto detection; explicit Lite forces lightweight mode everywhere.
        val qualityPrefs = autoPrefs.copy(performanceMode = ForkAlloyPerformanceMode.Quality)
        assertFalse(qualityPrefs.isLiteActive(deviceLowEnd = true, powerSaveMode = true))
        assertEquals(ForkAlloySurfaceStyle.Regular, qualityPrefs.effectiveSurfaceStyle(true, true))

        val forcedLitePrefs = autoPrefs.copy(performanceMode = ForkAlloyPerformanceMode.Lite)
        assertTrue(forcedLitePrefs.isLiteActive(deviceLowEnd = false, powerSaveMode = false))
        assertEquals(ForkAlloySurfaceStyle.Clean, forcedLitePrefs.effectiveSurfaceStyle(false, false))
    }
}
