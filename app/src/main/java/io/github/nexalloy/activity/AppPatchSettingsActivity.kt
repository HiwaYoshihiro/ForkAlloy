package io.github.nexalloy.activity

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.view.WindowCompat
import io.github.libxposed.service.XposedService
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.render.configureGlassDynamicRange
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedPage
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderCollapseState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderScrollEdgeState
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.nexalloy.appPatchConfigurations

/**
 * Standalone entry point for per-app patch settings (kept for deep links & intent compatibility).
 * Hosts the shared [PatchEditorContent] with Glasmio's pinned glass header, morphing menu,
 * and details bottom sheet.
 */
class AppPatchSettingsActivity : ComponentActivity(), SettingApplication.ServiceStateListener {

    companion object {
        const val ARGUMENT_APP_NAME = "app_name_key"
    }

    private var service by mutableStateOf<XposedService?>(null)
    private var uiPrefs by mutableStateOf(ForkAlloyUiPreferences())
    private var appDarkAppearance: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val loadedPrefs = GlassPrefs.load(this)
        uiPrefs = loadedPrefs
        val deviceLowEnd = ForkAlloyDeviceTier.isLowEndDevice(this)
        val powerSaveInitial = ForkAlloyDeviceTier.isPowerSaveMode(this)
        val initialLite = loadedPrefs.isLiteActive(deviceLowEnd, powerSaveInitial)
        val initialSurface = loadedPrefs.effectiveSurfaceStyle(deviceLowEnd, powerSaveInitial)
        val systemDarkInitial =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val initialDark = loadedPrefs.resolveDark(systemDarkInitial)
        appDarkAppearance = initialDark
        configureGlassDynamicRange(
            window,
            loadedPrefs.uiStyle == ForkAlloyUiStyle.LiquidGlass &&
                loadedPrefs.effectiveHdrOutput(deviceLowEnd, powerSaveInitial),
        )
        if (loadedPrefs.uiStyle == ForkAlloyUiStyle.LiquidGlass && initialSurface.usesWallpaper) {
            val dm = resources.displayMetrics
            ForkAlloyWallpaperCache.warmUpAsync(
                applicationContext,
                initialDark,
                dm.widthPixels,
                dm.heightPixels,
                lowMemory = deviceLowEnd,
            )
        }

        val systemBarStyle = SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT,
        ) { res ->
            appDarkAppearance ?: (
                (res.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            )
        }
        enableEdgeToEdge(statusBarStyle = systemBarStyle, navigationBarStyle = systemBarStyle)
        // Only request high refresh rate when not in Lite / Battery Saver mode.
        if (!initialLite) {
            display?.supportedModes?.maxByOrNull { it.refreshRate }?.takeIf { it.refreshRate > 0f }?.let { mode ->
                window.attributes = window.attributes.apply { preferredRefreshRate = mode.refreshRate }
            }
        }

        val appName = intent.getStringExtra(ARGUMENT_APP_NAME)
        val info = appPatchConfigurations.find { it.appName == appName }
        if (info == null) {
            finish()
            return
        }

        setContent {
            val isDark = uiPrefs.resolveDark(isSystemInDarkTheme())
            SideEffect {
                if (appDarkAppearance != isDark) {
                    appDarkAppearance = isDark
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
            }

            val appearance = remember(uiPrefs, deviceLowEnd, powerSaveInitial) {
                uiPrefs.toGlassAppearance(deviceLowEnd, powerSaveInitial)
            }
            val effectiveSurface = remember(uiPrefs, deviceLowEnd, powerSaveInitial) {
                uiPrefs.effectiveSurfaceStyle(deviceLowEnd, powerSaveInitial)
            }

            if (uiPrefs.uiStyle == ForkAlloyUiStyle.Miuix) {
                ForkAlloyMiuixTheme(
                    themeMode = uiPrefs.themeMode,
                    customAccent = uiPrefs.resolveAccent(),
                    fontStyle = uiPrefs.fontStyle,
                ) {
                    MiuixPatchDetailScreen(
                        info = info,
                        highlightPatch = null,
                        service = service,
                        onNavigateBack = { finish() },
                    )
                }
                return@setContent
            }

            ForkAlloyGlassTheme(
                isDark = isDark,
                appearance = appearance,
                customAccent = uiPrefs.resolveAccent(),
                fontStyle = uiPrefs.fontStyle,
            ) {
                val listState = rememberLazyListState()
                val collapseState = rememberGlasmioHeaderCollapseState(listState)
                val collapseProvider = remember(collapseState) { { collapseState.value } }
                val edgeState = rememberGlasmioHeaderScrollEdgeState(listState)
                val edgeProvider = remember(edgeState) { { edgeState.value } }
                var showDetailsSheet by rememberSaveable { mutableStateOf(false) }
                var menuExpanded by remember { mutableStateOf(false) }
                val menuAnchor = rememberGlasmioMenuAnchorState()

                val pageBody: @Composable (hasWallpaper: Boolean) -> Unit = { hasWallpaper ->
                    GlasmioPinnedPage(
                        title = info.appName,
                        modifier = Modifier.fillMaxSize(),
                        onNavigateBack = { finish() },
                        collapseProgressProvider = collapseProvider,
                        topBarBlurProgressProvider = edgeProvider,
                        backgroundColor = if (hasWallpaper) {
                            Color.Transparent
                        } else {
                            LocalGlassColors.current.groupedBackground
                        },
                        actions = {
                            GlasmioIconButton(onClick = { showDetailsSheet = true }) {
                                SfIcon("info.circle", "App Details")
                            }
                            GlasmioIconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.glasmioMenuAnchor(menuAnchor, onOpenMenu = { menuExpanded = true }),
                            ) {
                                SfIcon("ellipsis", "Patch Actions")
                            }
                        },
                    ) { padding ->
                        PatchEditorContent(
                            info = info,
                            service = service,
                            surfaceStyle = effectiveSurface,
                            listState = listState,
                            contentPadding = padding,
                            collapseProgress = collapseState,
                            showDetailsSheet = showDetailsSheet,
                            onShowDetailsSheetChange = { showDetailsSheet = it },
                            menuExpanded = menuExpanded,
                            onMenuExpandedChange = { menuExpanded = it },
                            menuAnchor = menuAnchor,
                        )
                    }
                }

                if (effectiveSurface.usesWallpaper) {
                    GlasmioBackdropHost(
                        modifier = Modifier.fillMaxSize(),
                        sampledContentClipped = true,
                        sampledContent = { source ->
                            ForkAlloyWallpaper(
                                Modifier
                                    .drawWithContent {
                                        if (drawContext.graphicsLayer === source.graphicsLayer) drawContent()
                                    }
                                    .graphicsLayer(),
                            )
                        },
                        overlayContent = { source ->
                            CompositionLocalProvider(LocalBlurBackdrop provides source) {
                                pageBody(true)
                            }
                        },
                    )
                } else {
                    val groupedBg = LocalGlassColors.current.groupedBackground
                    val solidBackdrop = remember(groupedBg) { SolidColorBackdrop(groupedBg) }
                    GlasmioBackdropHost(
                        sampledColor = groupedBg,
                        modifier = Modifier.fillMaxSize(),
                        overlayContent = { blurSource ->
                            CompositionLocalProvider(
                                io.github.neoruaa.glasmio.glass.LocalGlassBackdrop provides solidBackdrop,
                                LocalBlurBackdrop provides blurSource,
                            ) {
                                pageBody(false)
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        uiPrefs = GlassPrefs.load(this)
        SettingApplication.addServiceStateListener(this, true)
    }

    override fun onStop() {
        SettingApplication.removeServiceStateListener(this)
        super.onStop()
    }

    override fun onServiceStateChanged(service: XposedService?) {
        runOnUiThread { this.service = service }
    }
}
