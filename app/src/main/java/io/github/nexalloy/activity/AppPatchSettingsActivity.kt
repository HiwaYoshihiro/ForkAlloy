package io.github.nexalloy.activity

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import io.github.libxposed.service.XposedService
import io.github.nexalloy.appPatchConfigurations

/**
 * Standalone entry point for per-app patch settings (kept for deep links & intent compatibility).
 * Hosts [ManagerPatchDetailScreen] with Glasmio and HarmonyOS Sans typography.
 */
class AppPatchSettingsActivity : ComponentActivity(), SettingApplication.ServiceStateListener {

    companion object {
        const val ARGUMENT_APP_NAME = "app_name_key"
        const val ARGUMENT_PACKAGE_NAME = "package_name_key"
    }

    private var service by mutableStateOf<XposedService?>(null)
    private var serviceInfo by mutableStateOf(SettingApplication.mServiceInfo)
    private var uiPrefs by mutableStateOf(ForkAlloyUiPreferences())
    private var powerSaveMode by mutableStateOf(false)
    private var appDarkAppearance: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val loadedPrefs = GlassPrefs.load(this)
        uiPrefs = loadedPrefs
        val deviceLowEnd = ForkAlloyDeviceTier.isLowEndDevice(this)
        powerSaveMode = ForkAlloyDeviceTier.isPowerSaveMode(this)
        val initialLite = loadedPrefs.isLiteActive(deviceLowEnd, powerSaveMode)
        val systemDarkInitial =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        appDarkAppearance = loadedPrefs.resolveDark(systemDarkInitial)

        val systemBarStyle = SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT,
        ) { res ->
            appDarkAppearance ?: (
                (res.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            )
        }
        enableEdgeToEdge(statusBarStyle = systemBarStyle, navigationBarStyle = systemBarStyle)
        if (!initialLite) {
            display?.supportedModes?.maxByOrNull { it.refreshRate }?.takeIf { it.refreshRate > 0f }?.let { mode ->
                window.attributes = window.attributes.apply { preferredRefreshRate = mode.refreshRate }
            }
        }

        val appName = intent.getStringExtra(ARGUMENT_APP_NAME)
        val packageName = intent.getStringExtra(ARGUMENT_PACKAGE_NAME)
        val info = appPatchConfigurations.find {
            (packageName != null && it.packageName == packageName) ||
                (appName != null && it.appName == appName)
        }
        if (info == null) {
            finish()
            return
        }

        setContent {
            val isDark = uiPrefs.resolveDark(isSystemInDarkTheme())
            val liteActive = uiPrefs.isLiteActive(deviceLowEnd, powerSaveMode)
            SideEffect {
                if (appDarkAppearance != isDark) {
                    appDarkAppearance = isDark
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
            }

            ManagerTheme(
                reduced = liteActive,
                dark = isDark,
                customAccent = uiPrefs.resolveAccent(),
                prefs = uiPrefs,
            ) {
                DetailLayer("detail", uiPrefs.swipeBack, { finish() }) {
                    ManagerPatchDetailScreen(
                        info = info,
                        highlightPatch = null,
                        service = service,
                        serviceInfo = serviceInfo,
                        onNavigateBack = { finish() },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        uiPrefs = GlassPrefs.load(this)
        powerSaveMode = ForkAlloyDeviceTier.isPowerSaveMode(this)
        SettingApplication.addServiceStateListener(this, true)
        if (SettingApplication.mService != null) {
            SettingApplication.refreshServiceInfo()
        }
    }

    override fun onStop() {
        SettingApplication.removeServiceStateListener(this)
        super.onStop()
    }

    override fun onServiceStateChanged(service: XposedService?) {
        val updatedInfo = SettingApplication.mServiceInfo
        runOnUiThread {
            this.service = service
            this.serviceInfo = updatedInfo
        }
    }
}
