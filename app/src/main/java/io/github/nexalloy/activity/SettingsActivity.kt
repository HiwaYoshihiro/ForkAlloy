package io.github.nexalloy.activity

import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import app.morphe.extension.shared.Utils
import io.github.libxposed.service.XposedService
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.R
import io.github.nexalloy.common.EXTRA_CHECK_UPDATE
import io.github.nexalloy.common.UpdateChecker
import io.github.nexalloy.common.UpdateUiStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * ForkAlloy Settings — built with Glasmio
 * and bundled Huawei HarmonyOS Sans typography.
 */
class SettingsActivity : ComponentActivity(), SettingApplication.ServiceStateListener {

    private fun applyPreferredRefreshRate(liteMode: Boolean) {
        if (liteMode) {
            window.attributes = window.attributes.apply { preferredRefreshRate = 0f }
            return
        }
        val best = display?.supportedModes?.maxByOrNull { it.refreshRate } ?: return
        if (best.refreshRate <= 0f) return
        window.attributes = window.attributes.apply { preferredRefreshRate = best.refreshRate }
    }

    private var service by mutableStateOf<XposedService?>(null)
    private var serviceInfo by mutableStateOf(SettingApplication.mServiceInfo)
    private var iconHidden by mutableStateOf(false)
    private var powerSaveMode by mutableStateOf(false)
    private var resumeTick by mutableIntStateOf(0)
    private var appDarkAppearance: Boolean? = null
    private lateinit var updateChecker: UpdateChecker
    private val prefsSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updateChecker = UpdateChecker(
            uiStrings = UpdateUiStrings(
                checkFailed = getString(R.string.fa_update_check_failed),
                upToDate = getString(R.string.fa_update_up_to_date),
                updateTitleFormat = getString(R.string.fa_update_found_title),
                updateNow = getString(R.string.fa_update_now),
                openReleasePage = getString(R.string.fa_update_open_page),
                downloadingTitleFormat = getString(R.string.fa_update_downloading_title),
                downloadingProgressFormat = getString(R.string.fa_update_downloading_progress),
                downloadingIndeterminateFormat = getString(R.string.fa_update_downloading_indeterminate),
                verifyingUpdate = getString(R.string.fa_update_verifying),
                installingUpdate = getString(R.string.fa_update_installing),
                updateFailedFormat = getString(R.string.fa_update_failed),
                allowUnknownSources = getString(R.string.fa_update_allow_unknown),
                rootInstallFallback = getString(R.string.fa_update_root_fallback),
                verifyMismatchFormat = getString(R.string.fa_update_verify_failed),
                retry = getString(R.string.fa_update_retry),
            ),
            darkThemeOverride = { appDarkAppearance == true },
            fromManagerApp = true,
        )
        val initialPrefs = GlassPrefs.load(this)
        val deviceLowEnd = ForkAlloyDeviceTier.isLowEndDevice(this)
        powerSaveMode = ForkAlloyDeviceTier.isPowerSaveMode(this)
        val initialLite = initialPrefs.isLiteActive(deviceLowEnd, powerSaveMode)
        val systemDarkInitial =
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val initialDark = initialPrefs.resolveDark(systemDarkInitial)
        appDarkAppearance = initialDark

        if (!initialLite && initialPrefs.hasCustomWallpaper) {
            val dm = resources.displayMetrics
            ForkAlloyWallpaperCache.warmUpAsync(
                applicationContext,
                initialDark,
                dm.widthPixels,
                dm.heightPixels,
                lowMemory = deviceLowEnd,
                includeBlurred = false,
                customSlot = initialPrefs.activeCustomSlot(initialDark),
                customRevision = initialPrefs.activeWallpaperRevision(initialDark),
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
        applyPreferredRefreshRate(initialLite)

        // Registered BEFORE setContent so Compose BackHandler takes precedence on sub-screens
        // and root back closes the task cleanly.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    finishAndRemoveTask()
                }
            },
        )

        Utils.setContext(applicationContext)

        setContent {
            var uiPrefs by remember { mutableStateOf(initialPrefs) }
            val currentPowerSave = powerSaveMode
            val systemDark = isSystemInDarkTheme()
            val isDark = uiPrefs.resolveDark(systemDark)

            fun updatePrefs(next: ForkAlloyUiPreferences) {
                if (next == uiPrefs) return
                val nextLite = next.isLiteActive(deviceLowEnd, currentPowerSave)
                val autoUpdateChanged = next.disableAutoCheckUpdate != uiPrefs.disableAutoCheckUpdate
                GlassPrefs.save(applicationContext, next)
                uiPrefs = next
                if (autoUpdateChanged) {
                    val activeService = service
                    if (activeService != null) {
                        val disabled = next.disableAutoCheckUpdate
                        prefsSyncScope.launch {
                            runCatching {
                                activeService.getRemotePreferences(ForkAlloyConfigBackup.MANAGER_PREFS_STORE)
                                    .edit()
                                    .putBoolean("disable_auto_check_update", disabled)
                                    .apply()
                            }
                        }
                    }
                }
                if (nextLite) {
                    ForkAlloyWallpaperCache.clear()
                } else if (next.hasCustomWallpaper) {
                    val dm = resources.displayMetrics
                    val nextDark = next.resolveDark(systemDark)
                    ForkAlloyWallpaperCache.warmUpAsync(
                        applicationContext,
                        nextDark,
                        dm.widthPixels,
                        dm.heightPixels,
                        lowMemory = deviceLowEnd,
                        includeBlurred = false,
                        customSlot = next.activeCustomSlot(nextDark),
                        customRevision = next.activeWallpaperRevision(nextDark),
                    )
                }
                applyPreferredRefreshRate(nextLite)
            }

            var appliedSystemBarDark by remember { mutableStateOf<Boolean?>(null) }
            SideEffect {
                if (appliedSystemBarDark != isDark) {
                    appliedSystemBarDark = isDark
                    appDarkAppearance = isDark
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !isDark
                        isAppearanceLightNavigationBars = !isDark
                    }
                }
            }

            val liteActive = uiPrefs.isLiteActive(deviceLowEnd, currentPowerSave)
            val versionLabel = remember {
                "${BuildConfig.VERSION_NAME} (${BuildConfig.COMMIT_HASH})"
            }
            val relativeCommitTime = remember(resumeTick) {
                DateUtils.getRelativeTimeSpanString(BuildConfig.COMMIT_DATE * 1000).toString()
            }
            val buildStamp = stringResource(R.string.fa_updated_stamp, relativeCommitTime)
            val onHideIcon = remember {
                { hidden: Boolean ->
                    iconHidden = applyIconHidden(hidden)
                }
            }
            val onCheckUpdate = remember {
                {
                    updateChecker.checkUpdate(silent = false)
                }
            }
            val onOpenUrl = remember {
                { url: String ->
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    Unit
                }
            }

            ManagerTheme(
                reduced = liteActive,
                dark = isDark,
                customAccent = uiPrefs.resolveAccent(),
                prefs = uiPrefs,
            ) {
                ManagerRoot(
                    service = service,
                    serviceInfo = serviceInfo,
                    uiPrefs = uiPrefs,
                    liteActive = liteActive,
                    deviceLowEnd = deviceLowEnd,
                    powerSaveMode = currentPowerSave,
                    isDark = isDark,
                    onUpdatePrefs = ::updatePrefs,
                    versionLabel = versionLabel,
                    buildStamp = buildStamp,
                    isIconHidden = iconHidden,
                    onHideIconChange = onHideIcon,
                    onCheckUpdate = onCheckUpdate,
                    onOpenUrl = onOpenUrl,
                    onRefreshServiceInfo = { SettingApplication.refreshServiceInfo() },
                    onExitRoot = { finishAndRemoveTask() },
                )
            }
        }

        updateChecker.setActivity(this)
        if (intent?.getBooleanExtra(EXTRA_CHECK_UPDATE, false) == true) {
            intent.removeExtra(EXTRA_CHECK_UPDATE)
            updateChecker.checkUpdate(silent = false)
        } else {
            updateChecker.autoCheckUpdate(disableAutoCheck = initialPrefs.disableAutoCheckUpdate)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_CHECK_UPDATE, false)) {
            intent.removeExtra(EXTRA_CHECK_UPDATE)
            updateChecker.setActivity(this)
            updateChecker.checkUpdate(silent = false)
        }
    }

    override fun onDestroy() {
        updateChecker.cancel()
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        resumeTick++
        iconHidden = isIconHidden()
        powerSaveMode = ForkAlloyDeviceTier.isPowerSaveMode(this)
        SettingApplication.addServiceStateListener(this, true)
        if (SettingApplication.mService != null) {
            SettingApplication.refreshServiceInfo()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            ForkAlloyWallpaperCache.clear()
            clearAppIconCache()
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

    private fun aliasName() = ComponentName(this, SettingsActivity::class.java.name + "Alias")

    private fun isIconHidden(): Boolean = runCatching {
        val state = packageManager.getComponentEnabledSetting(aliasName())
        state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
    }.getOrDefault(false)

    private fun applyIconHidden(hidden: Boolean): Boolean {
        val alias = aliasName()
        val current = runCatching { packageManager.getComponentEnabledSetting(alias) }.getOrNull()
        val alreadyMatches = if (hidden) {
            current == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            current == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT ||
                current == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        if (alreadyMatches) return hidden

        // Keep SettingsActivity itself untouched so LSPosed MODULE_SETTINGS always remains reachable.
        // Restore to DEFAULT rather than ENABLED so the alias matches its manifest state with no override entry.
        runCatching {
            packageManager.setComponentEnabledSetting(
                alias,
                if (hidden) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                PackageManager.DONT_KILL_APP,
            )
        }
        return isIconHidden()
    }
}
