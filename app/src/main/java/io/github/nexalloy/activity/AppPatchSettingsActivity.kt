@file:Suppress("DEPRECATION")

package io.github.nexalloy.activity

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.libxposed.service.XposedService
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioBackdropProvider
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.preference.GlasmioPreferenceEntry
import io.github.neoruaa.glasmio.preference.GlasmioSwitchPreference
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.scaffold.GlasmioListPage
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.appPatchConfigurations
import java.util.Locale

/**
 * Per-app patch selection, on Glasmio.
 *
 * The previous screen was a PreferenceFragment that rebuilt its whole PreferenceScreen on
 * every service callback. This keeps the same data contract — patch name is the preference
 * key, the default comes from `Patch.use`, writes go straight to the remote store for the
 * target package — but holds the values in a snapshot map so a toggle repaints one cell
 * instead of the entire list.
 */
class AppPatchSettingsActivity : ComponentActivity(), SettingApplication.ServiceStateListener {

    companion object {
        const val ARGUMENT_APP_NAME = "app_name_key"
    }

    private var info by mutableStateOf<AppPatchInfo?>(null)
    private var remotePrefs by mutableStateOf<SharedPreferences?>(null)
    private var isInstalled by mutableStateOf(false)
    private var reduceTransparency by mutableStateOf(false)
    private val states = mutableStateMapOf<String, Boolean>()

    private val vibrator: Vibrator?
        get() = (getSystemService(VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appName = intent.getStringExtra(ARGUMENT_APP_NAME)
        info = appPatchConfigurations.find { it.appName == appName }
        isInstalled = info?.let {
            runCatching { packageManager.getPackageInfo(it.packageName, 0) }.isSuccess
        } ?: false

        setContent {
            ForkAlloyGlassTheme(
                appearance = remember(reduceTransparency) {
                    GlassAppearance(reduceTransparency = reduceTransparency)
                },
            ) {
                val backdrop = rememberLayerBackdrop()
                // Filtering and sorting 27 patches on every recomposition kept the whole screen
                // from being skipped. The list only depends on which app this is.
                val patches = remember(info) { visiblePatches() }
                val title = remember(info) { info?.appName ?: (appName ?: "Unknown") }
                val pkg = remember(info) { info?.packageName ?: "" }
                val onBack = remember { { finish() } }
                val onToggle = remember { { name: String, on: Boolean -> setPatch(name, on) } }
                val onDefaults = remember { { restoreDefaults() } }
                val onNone = remember { { setAll(false) } }
                val onAppInfo = remember { { openAppInfo() } }
                GlasmioBackdropProvider(backdrop) {
                    GlassBackdrop {
                        PatchScreen(
                            appName = title,
                            packageName = pkg,
                            patches = patches,
                            states = states,
                            isInstalled = isInstalled,
                            onBack = onBack,
                            onToggle = onToggle,
                            onDefaults = onDefaults,
                            onNone = onNone,
                            onAppInfo = onAppInfo,
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        reduceTransparency = GlassPrefs.reduceTransparency(this)
        SettingApplication.addServiceStateListener(this, true)
    }

    override fun onStop() {
        super.onStop()
        SettingApplication.removeServiceStateListener(this)
    }

    override fun onServiceStateChanged(service: XposedService?) {
        if (service == null) return
        val target = info ?: return
        runOnUiThread {
            runCatching {
                val prefs = service.getRemotePreferences(target.packageName)
                service.apiVersion
                remotePrefs = prefs
                states.clear()
                visiblePatches().forEach { patch ->
                    states[patch.name] = prefs.getBoolean(patch.name, patch.use)
                }
            }
        }
    }

    /** Hidden patches are internal plumbing; the old screen skipped them too. */
    private fun visiblePatches() = info?.patches
        ?.filterNot { it.name.isBlank() || it.name.startsWith("<") }
        ?.sortedBy { it.name.lowercase(Locale.ROOT) }
        .orEmpty()

    private fun setPatch(name: String, enabled: Boolean) {
        states[name] = enabled
        remotePrefs?.edit()?.putBoolean(name, enabled)?.apply()
        if (vibrator?.hasVibrator() == true) vibrator?.vibrate(50)
    }

    private fun setAll(enabled: Boolean) {
        val prefs = remotePrefs ?: return
        val editor = prefs.edit()
        visiblePatches().forEach { patch ->
            states[patch.name] = enabled
            editor.putBoolean(patch.name, enabled)
        }
        editor.apply()
        if (vibrator?.hasVibrator() == true) vibrator?.vibrate(50)
    }

    private fun restoreDefaults() {
        val prefs = remotePrefs ?: return
        val editor = prefs.edit()
        visiblePatches().forEach { patch ->
            states[patch.name] = patch.use
            editor.putBoolean(patch.name, patch.use)
        }
        editor.apply()
        if (vibrator?.hasVibrator() == true) vibrator?.vibrate(50)
    }

    private fun openAppInfo() {
        val target = info ?: return
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:${target.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Composable
private fun PatchScreen(
    appName: String,
    packageName: String,
    patches: List<io.github.nexalloy.Patch>,
    states: Map<String, Boolean>,
    isInstalled: Boolean,
    onBack: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDefaults: () -> Unit,
    onNone: () -> Unit,
    onAppInfo: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val enabled = patches.count { states[it.name] ?: it.use }

    GlasmioListPage(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 56.dp, bottom = 32.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlasmioButton(onClick = onBack, size = GlasmioButtonSize.Small) {
                    Text("Back", fontSize = 13.sp)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = if (patches.isEmpty()) "" else "$enabled / ${patches.size}",
                    color = colors.tertiaryContent,
                    fontSize = 13.sp,
                )
            }
        }

        item {
            Column(Modifier.padding(top = 16.dp, bottom = 16.dp)) {
                Text(appName, color = colors.content, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isInstalled) packageName else "$packageName — not installed",
                    color = colors.secondaryContent,
                    fontSize = 13.sp,
                )
            }
        }

        if (patches.isEmpty()) {
            item {
                GlasmioGroupedList {
                    GlasmioSwitchPreference(
                        title = { Text("Waiting for LSPosed") },
                        description = "Open the module once in LSPosed, then come back.",
                        checked = false,
                        onCheckedChange = {},
                        isEnabled = false,
                    )
                }
            }
        } else {
        item {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlasmioButton(onClick = onDefaults, size = GlasmioButtonSize.Small) {
                    Text("Default", fontSize = 13.sp)
                }
                GlasmioButton(onClick = onNone, size = GlasmioButtonSize.Small) {
                    Text("None", fontSize = 13.sp)
                }
                if (isInstalled) {
                    GlasmioButton(onClick = onAppInfo, size = GlasmioButtonSize.Small) {
                        Text("App info", fontSize = 13.sp)
                    }
                }
            }
        }

        item {
            GlasmioGroupedList {
                patches.forEachIndexed { index, patch ->
                    // Every slot GlasmioPreferenceEntry takes is a composable lambda. Building them
                    // inline meant new instances on every composition, so no row could ever be
                    // skipped and each scroll frame recomposed all visible rows - that, not the
                    // glass, is where the frame time went. Pinning them to the values they close
                    // over lets Compose skip the rows that did not change.
                    val checked = states[patch.name] ?: patch.use
                    val description = patch.description.takeIf { it.isNotBlank() }

                    val titleText = remember(patch.name) { patch.name }
                    val title: @Composable () -> Unit = remember(titleText) {
                        { Text(titleText) }
                    }
                    val secondary = colors.secondaryContent
                    val body: (@Composable () -> Unit)? = remember(description, secondary) {
                        description?.let { text ->
                            @Composable {
                                Text(
                                    text = text,
                                    color = secondary,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    val toggle: @Composable () -> Unit = remember(patch.name, checked) {
                        {
                            GlasmioSwitch(
                                checked = checked,
                                onCheckedChange = { onToggle(patch.name, it) },
                            )
                        }
                    }
                    val click = remember(patch.name, checked) {
                        { onToggle(patch.name, !checked) }
                    }

                    GlasmioPreferenceEntry(
                        title = title,
                        showTopSeparator = index > 0,
                        content = body,
                        trailingContent = toggle,
                        onClick = click,
                    )
                }
            }
        }

        item {
            Column(Modifier.padding(top = 24.dp)) {
                Text(
                    text = "Force stop the app to apply changes",
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.tertiaryContent,
                    fontSize = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        }
    }
}
