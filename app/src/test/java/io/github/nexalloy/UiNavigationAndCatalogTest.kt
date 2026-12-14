package io.github.nexalloy

import androidx.compose.ui.graphics.Color
import io.github.nexalloy.activity.ForkAlloyAccentPresets
import io.github.nexalloy.activity.ForkAlloyCatalogFilter
import io.github.nexalloy.activity.ForkAlloyCatalogSort
import io.github.nexalloy.activity.ForkAlloyConfigBackup
import io.github.nexalloy.activity.ForkAlloyDeviceTier
import io.github.nexalloy.activity.ForkAlloyFontStyle
import io.github.nexalloy.activity.ForkAlloyHomeLayout
import io.github.nexalloy.activity.ForkAlloyPerformanceMode
import io.github.nexalloy.activity.ForkAlloyThemeMode
import io.github.nexalloy.activity.ForkAlloyUiPreferences
import io.github.nexalloy.activity.ForkAlloyWallpaperCrop
import io.github.nexalloy.activity.ForkAlloyWallpaperSlot
import io.github.nexalloy.activity.PreferenceStoreAdapter
import io.github.nexalloy.activity.computeWallpaperCropTranslation
import io.github.nexalloy.activity.displayLabelRes
import io.github.nexalloy.activity.sortAndFilterCatalog
import io.github.nexalloy.activity.timeGreetingForHour
import io.github.nexalloy.activity.timeGreetingResForHour
import io.github.nexalloy.community.netflix.NetflixRotationLock
import io.github.nexalloy.community.spotify.SpotifyLinkSanitizer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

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
    fun `ForkAlloyUiPreferences defaults to Glass HarmonyOS Sans and preserves copy semantics`() {
        val defaults = ForkAlloyUiPreferences()
        assertEquals(ForkAlloyHomeLayout.Glass, defaults.homeLayout)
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

        assertEquals(ForkAlloyHomeLayout.Glass, ForkAlloyHomeLayout.fromKey("unknown"))
        assertEquals(ForkAlloyHomeLayout.Panorama, ForkAlloyHomeLayout.fromKey("panorama"))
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

    @Test
    fun `live glass requires compatible hardware even when quality is forced`() {
        val quality = ForkAlloyUiPreferences(performanceMode = ForkAlloyPerformanceMode.Quality)
        assertFalse(quality.canUseLiveGlass(true, false, 35))
        assertFalse(quality.canUseLiveGlass(false, false, 32))
        assertTrue(quality.canUseLiveGlass(false, false, 33))
        assertFalse(quality.copy(homeLayout = ForkAlloyHomeLayout.Classic).canUseLiveGlass(false, false, 35))
        assertFalse(ForkAlloyUiPreferences().canUseLiveGlass(false, true, 35))
    }

    @Test
    fun `localization resources maintain full en vi zh-rCN key and placeholder parity`() {
        val resRoot = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        val enStrings = parseXmlStrings(File(resRoot, "values/manager_strings.xml"))
        val viStrings = parseXmlStrings(File(resRoot, "values-vi/manager_strings.xml"))
        val zhStrings = parseXmlStrings(File(resRoot, "values-zh-rCN/manager_strings.xml"))
        val xpStrings = parseXmlStrings(File(resRoot, "values/xp_strings.xml"))

        assertTrue(enStrings.size >= 140, "Expected full manager_strings catalog, found ${enStrings.size}")
        val enFaKeys = enStrings.keys.filter { it.startsWith("fa_") }.toSet()
        val viFaKeys = viStrings.keys.filter { it.startsWith("fa_") }.toSet()
        val zhFaKeys = zhStrings.keys.filter { it.startsWith("fa_") }.toSet()

        assertEquals(enFaKeys, viFaKeys, "Vietnamese manager_strings fa_* keys must match English")
        assertEquals(enFaKeys, zhFaKeys, "Simplified Chinese manager_strings fa_* keys must match English")

        val formatArgRegex = Regex("""%\d+\$[ds]""")
        for (key in enFaKeys) {
            val enVal = enStrings.getValue(key)
            val viVal = viStrings.getValue(key)
            val zhVal = zhStrings.getValue(key)
            assertTrue(enVal.isNotBlank(), "Blank en string: $key")
            assertTrue(viVal.isNotBlank(), "Blank vi string: $key")
            assertTrue(zhVal.isNotBlank(), "Blank zh-rCN string: $key")
            val expectedPlaceholders = formatArgRegex.findAll(enVal).map { it.value }.sorted().toList()
            assertEquals(expectedPlaceholders, formatArgRegex.findAll(viVal).map { it.value }.sorted().toList(), "vi placeholders mismatch for $key")
            assertEquals(expectedPlaceholders, formatArgRegex.findAll(zhVal).map { it.value }.sorted().toList(), "zh-rCN placeholders mismatch for $key")
        }

        val xpOverrides = setOf(
            "force_stop_to_apply_summary",
            "hide_icon_title",
            "hide_icon_summary",
            "module_not_activated_summary",
        )
        for (key in xpOverrides) {
            assertTrue(key in xpStrings, "Missing base xp_strings key: $key")
            assertFalse(key in enStrings, "Duplicate default key in values/manager_strings.xml: $key")
            assertTrue(viStrings[key]?.isNotBlank() == true, "Missing vi override for $key")
            assertTrue(zhStrings[key]?.isNotBlank() == true, "Missing zh-rCN override for $key")
        }

        // Verify Compose StringRes wiring on UI enums & greetings.
        assertEquals(
            setOf(
                R.string.fa_greeting_morning,
                R.string.fa_greeting_afternoon,
                R.string.fa_greeting_evening,
                R.string.fa_greeting_night,
            ),
            setOf(8, 14, 20, 1).map(::timeGreetingResForHour).toSet(),
        )
        assertTrue(ForkAlloyHomeLayout.entries.all { it.labelRes != 0 && it.summaryRes != 0 })
        assertTrue(ForkAlloyFontStyle.entries.all { it.labelRes != 0 })
        assertTrue(ForkAlloyThemeMode.entries.all { it.labelRes != 0 })
        assertTrue(ForkAlloyPerformanceMode.entries.all { it.labelRes != 0 })
        assertTrue(ForkAlloyCatalogSort.entries.all { it.labelRes != 0 })
        assertTrue(ForkAlloyAccentPresets.all { it.labelRes != 0 })
        assertTrue(io.github.nexalloy.DexSource.entries.all { it.displayLabelRes() != 0 })
    }

    @Test
    fun `forged titanium silk wallpapers replace legacy ios27 assets`() {
        val drawableDir = listOf(
            File("src/main/res/drawable-nodpi"),
            File("app/src/main/res/drawable-nodpi"),
        ).first { it.isDirectory }

        val dark = File(drawableDir, "forkalloy_wallpaper_dark.webp")
        val light = File(drawableDir, "forkalloy_wallpaper_light.webp")
        assertTrue(dark.isFile && dark.length() > 8_000L, "Missing or empty dark wallpaper")
        assertTrue(light.isFile && light.length() > 8_000L, "Missing or empty light wallpaper")

        for (file in listOf(dark, light)) {
            val header = file.inputStream().use { it.readNBytes(12) }
            assertEquals("RIFF", String(header, 0, 4), "${file.name} must have RIFF header")
            assertEquals("WEBP", String(header, 8, 4), "${file.name} must have WEBP signature")
        }

        assertFalse(File(drawableDir, "ios27_wallpaper_dark.webp").exists(), "Legacy ios27 dark wallpaper should be removed")
        assertFalse(File(drawableDir, "ios27_wallpaper_light.webp").exists(), "Legacy ios27 light wallpaper should be removed")
    }

    @Test
    fun `custom local wallpaper slots and crop bounds resolve safely`() {
        val defaults = ForkAlloyUiPreferences()
        assertFalse(defaults.hasCustomWallpaper)
        assertNull(defaults.activeCustomSlot(isDark = false))
        assertNull(defaults.activeCustomSlot(isDark = true))
        assertEquals(0L, defaults.activeWallpaperRevision(isDark = true))

        // Single local Light wallpaper serves both Light and Dark until Separate Dark is turned on.
        val singleCustom = defaults.withSlotRevision(ForkAlloyWallpaperSlot.Light, 1001L, resetCrop = true)
            .withSlotCrop(ForkAlloyWallpaperSlot.Light, ForkAlloyWallpaperCrop(zoom = 1.6f, biasX = 0.5f, biasY = -0.25f))
        assertTrue(singleCustom.hasCustomWallpaper)
        assertEquals(ForkAlloyWallpaperSlot.Light, singleCustom.activeCustomSlot(isDark = false))
        assertEquals(ForkAlloyWallpaperSlot.Light, singleCustom.activeCustomSlot(isDark = true))
        assertEquals(1001L, singleCustom.activeWallpaperRevision(isDark = true))
        assertEquals(1.6f, singleCustom.activeWallpaperCrop(isDark = true).zoom)

        // Adding a separate Dark wallpaper switches Dark mode to Dark slot while preserving Light slot.
        val dualCustom = singleCustom.withSlotRevision(ForkAlloyWallpaperSlot.Dark, 2002L, resetCrop = true)
        assertTrue(dualCustom.separateDarkWallpaper)
        assertEquals(ForkAlloyWallpaperSlot.Light, dualCustom.activeCustomSlot(isDark = false))
        assertEquals(ForkAlloyWallpaperSlot.Dark, dualCustom.activeCustomSlot(isDark = true))
        assertEquals(2002L, dualCustom.activeWallpaperRevision(isDark = true))

        // Turning off Separate Dark falls back to Light without deleting Dark's stored revision.
        val darkDisabled = dualCustom.copy(separateDarkWallpaper = false)
        assertEquals(ForkAlloyWallpaperSlot.Light, darkDisabled.activeCustomSlot(isDark = true))

        // Crop normalization guards out-of-range and non-finite inputs.
        val effects = ForkAlloyWallpaperCrop(blurDp = 99f, dim = 2f).normalized()
        assertEquals(24f, effects.blurDp)
        assertEquals(0.8f, effects.dim)
        assertEquals(ForkAlloyWallpaperCrop.Default, ForkAlloyWallpaperCrop(blurDp = Float.NaN, dim = -1f).normalized())
        val photos = ForkAlloyUiPreferences()
            .withSlotRevision(ForkAlloyWallpaperSlot.Light, 1L)
            .withSlotRevision(ForkAlloyWallpaperSlot.Dark, 2L)
            .withSlotCrop(ForkAlloyWallpaperSlot.Dark, effects)
        assertEquals(effects, photos.activeWallpaperCrop(isDark = true))
        assertEquals(ForkAlloyWallpaperCrop.Default, photos.activeWallpaperCrop(isDark = false))
        val normalized = ForkAlloyWallpaperCrop(zoom = Float.NaN, biasX = 4f, biasY = -9f).normalized()
        assertEquals(ForkAlloyWallpaperCrop.MIN_ZOOM, normalized.zoom)
        assertEquals(1f, normalized.biasX)
        assertEquals(-1f, normalized.biasY)

        // Pan translation stays strictly bounded so viewport never exposes blank edges.
        // Wide 2000x1000 image in 1000x1000 viewport at zoom=1 -> baseScale=1, scaled=2000x1000 -> maxTx=500, maxTy=0.
        val (tx1, ty1) = computeWallpaperCropTranslation(
            imageWidth = 2000,
            imageHeight = 1000,
            viewportWidth = 1000f,
            viewportHeight = 1000f,
            crop = ForkAlloyWallpaperCrop(zoom = 1f, biasX = 1f, biasY = 1f),
        )
        assertEquals(-500f, tx1, 0.01f)
        assertEquals(0f, ty1, 0.01f)

        // Same image at zoom=2 -> scaled=4000x2000 -> maxTx=1500, maxTy=500.
        val (tx2, ty2) = computeWallpaperCropTranslation(
            imageWidth = 2000,
            imageHeight = 1000,
            viewportWidth = 1000f,
            viewportHeight = 1000f,
            crop = ForkAlloyWallpaperCrop(zoom = 2f, biasX = -0.5f, biasY = 0.5f),
        )
        assertEquals(750f, tx2, 0.01f)
        assertEquals(-250f, ty2, 0.01f)
    }

    @Test
    fun `app registry manifest queries and xposed scope stay in sync`() {
        val mainRoot = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
        val manifestDoc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(mainRoot, "AndroidManifest.xml"))
        val queryNodes = manifestDoc.getElementsByTagName("package")
        val manifestPackages = buildSet {
            for (i in 0 until queryNodes.length) {
                add(queryNodes.item(i).attributes.getNamedItem("android:name").nodeValue)
            }
        }
        val scopePackages = File(mainRoot, "resources/META-INF/xposed/scope.list")
            .readLines()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .toSet()

        val configuredPackages = appPatchConfigurations.map { it.packageName }
        assertEquals(configuredPackages.size, configuredPackages.toSet().size, "Duplicate packageName in appPatchConfigurations")
        assertEquals(appPatchConfigurations.size, appPatchConfigurations.map { it.appName }.toSet().size, "Duplicate appName")

        for (app in appPatchConfigurations) {
            assertTrue(app.packageName in manifestPackages, "Missing <queries> package for ${app.packageName}")
            assertTrue(app.packageName in scopePackages, "Missing scope.list entry for ${app.packageName}")
            val patchNames = app.patches.map { it.name }.filter { it.isNotBlank() }
            assertTrue(patchNames.isNotEmpty(), "No patches registered for ${app.appName}")
            assertEquals(patchNames.size, patchNames.toSet().size, "Duplicate patch names in ${app.appName}")
        }

        // Pure-JVM community helper sanity checks.
        assertEquals(
            "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?t=12",
            SpotifyLinkSanitizer.sanitizeUrl(
                "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=abc123&t=12&utm_source=copy-link",
            ),
        )
        assertEquals(
            "Listen https://open.spotify.com/album/xyz",
            SpotifyLinkSanitizer.sanitizeText("Listen https://open.spotify.com/album/xyz?si=deadbeef"),
        )
        assertEquals(
            "https://www.instagram.com/p/XYZ/?img_index=2&theme=dark",
            io.github.nexalloy.revanced.instagram.tracking.sanitizeInstagramText(
                "https://www.instagram.com/p/XYZ/?utm_source=ig_web_copy_link&img_index=2&igsh=abc&theme=dark",
            ),
        )
        assertEquals(
            "https://www.instagram.com/reel/ABC/#frag",
            io.github.nexalloy.revanced.instagram.tracking.sanitizeInstagramText(
                "https://www.instagram.com/reel/ABC/?igsh=onlytracking#frag",
            ),
        )
        assertTrue(io.github.nexalloy.morphe.compareAppVersions("2026.9.0", "2026.18.0") < 0)
        assertTrue(io.github.nexalloy.morphe.compareAppVersions("10.0.0", "9.37.00") > 0)
        assertTrue(io.github.nexalloy.morphe.compareAppVersions("21.49.127", "21.49.000") > 0)
        assertEquals(
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE,
            NetflixRotationLock.userOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
        )
        assertEquals(
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            NetflixRotationLock.userOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
        )
    }

    @Test
    fun `backup export and import preserves typed patch preferences and ui settings losslessly`() {
        val ytPkg = "com.google.android.youtube"
        val igPkg = "com.instagram.android"
        val sourceStore = FakePreferenceStore(
            mutableMapOf(
                ForkAlloyConfigBackup.MANAGER_PREFS_STORE to mutableMapOf(
                    "disable_auto_check_update" to true,
                ),
                ytPkg to mutableMapOf(
                    "Hide_ads" to true,
                    "custom_int" to 42,
                    "custom_long" to 9_000_000_000L,
                    "custom_float" to 1.5f,
                    "custom_str" to "hello",
                    "custom_set" to setOf("b", "a"),
                ),
                igPkg to mutableMapOf("Hide_stories_ads" to false),
            ),
        )
        val sourceUi = ForkAlloyUiPreferences(
            homeLayout = ForkAlloyHomeLayout.Classic,
            fontStyle = ForkAlloyFontStyle.System,
            themeMode = ForkAlloyThemeMode.Dark,
            performanceMode = ForkAlloyPerformanceMode.Quality,
            gridLayout = true,
            installedFirst = false,
            catalogSort = ForkAlloyCatalogSort.MostPatches,
            disableAutoCheckUpdate = true,
            accentArgb = 0xFF7C4DFFL,
        )

        val exported = ForkAlloyConfigBackup.exportWithSummary(
            store = sourceStore,
            uiPrefs = sourceUi,
            packageNames = listOf(ytPkg, igPkg),
            exportedAtMs = 1_700_000_000_000L,
        )
        assertEquals(2, exported.appCount)

        // Inject an unknown package entry into exported JSON to confirm unknown entries are skipped.
        val modifiedJson = exported.json.replace(
            "\"appPatches\": {",
            "\"appPatches\": {\n    \"com.unknown.removed\": { \"flag\": { \"t\": \"b\", \"v\": true } },",
        )

        val targetStore = FakePreferenceStore()
        val restored = ForkAlloyConfigBackup.importJson(
            json = modifiedJson,
            store = targetStore,
            knownPackages = setOf(ytPkg, igPkg),
            baseUiPrefs = ForkAlloyUiPreferences(),
        )

        assertEquals(listOf(ytPkg, igPkg), restored.restoredPackages.sorted())
        assertEquals(7, restored.restoredEntryCount)
        assertEquals(1, restored.skippedPackages)
        assertEquals(sourceUi, restored.restoredUiPrefs)
        assertEquals(true, targetStore.readAll(ytPkg)["Hide_ads"])
        assertEquals(42, targetStore.readAll(ytPkg)["custom_int"])
        assertEquals(9_000_000_000L, targetStore.readAll(ytPkg)["custom_long"])
        assertEquals(1.5f, targetStore.readAll(ytPkg)["custom_float"])
        assertEquals("hello", targetStore.readAll(ytPkg)["custom_str"])
        assertEquals(setOf("a", "b"), targetStore.readAll(ytPkg)["custom_set"])
        assertEquals(true, targetStore.readAll(ForkAlloyConfigBackup.MANAGER_PREFS_STORE)["disable_auto_check_update"])
    }

    @Test
    fun `backup import rejects unsupported schema and catalogSort persists MostPatches`() {
        val prefs = ForkAlloyUiPreferences().withCatalogSort(ForkAlloyCatalogSort.MostPatches)
        assertEquals(ForkAlloyCatalogSort.MostPatches, prefs.effectiveCatalogSort())
        assertFalse(prefs.installedFirst)

        val fallbackPrefs = ForkAlloyUiPreferences().withInstalledFirst(false)
        assertEquals(ForkAlloyCatalogSort.Alphabetical, fallbackPrefs.effectiveCatalogSort())

        var threw = false
        try {
            ForkAlloyConfigBackup.importJson(
                json = """{"schema":99}""",
                store = FakePreferenceStore(),
                baseUiPrefs = ForkAlloyUiPreferences(),
            )
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw, "Backup schema != 1 must throw IllegalArgumentException")
    }

    private fun parseXmlStrings(file: File): Map<String, String> {
        assertTrue(file.isFile, "Missing XML file: ${file.path}")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        return buildMap(nodes.length) {
            for (i in 0 until nodes.length) {
                val el = nodes.item(i)
                val name = el.attributes.getNamedItem("name").nodeValue
                assertFalse(containsKey(name), "Duplicate <string name=\"$name\"> in ${file.path}")
                put(name, el.textContent)
            }
        }
    }
}

private class FakePreferenceStore(
    private val stores: MutableMap<String, MutableMap<String, Any?>> = mutableMapOf(),
) : PreferenceStoreAdapter {
    override fun readAll(storeName: String): Map<String, Any?> =
        stores[storeName]?.toMap() ?: emptyMap()

    override fun replaceAll(storeName: String, values: Map<String, Any?>) {
        stores[storeName] = values.toMutableMap()
    }
}
