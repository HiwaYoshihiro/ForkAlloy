package io.github.nexalloy.common

import android.R
import android.app.Activity
import android.app.AlertDialog
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import android.text.Html
import android.text.method.LinkMovementMethod
import android.widget.TextView
import app.morphe.extension.shared.Logger
import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import io.github.libxposed.api.XposedInterface
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.UserNotice
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random

data class ReleaseInfo(
    val tagName: String,
    val releaseNoteHtml: String,
    val releaseUrl: String,
)

internal fun parseReleaseInfoJson(json: String): ReleaseInfo {
    val obj = JSONObject(json)
    return ReleaseInfo(
        tagName = obj.getString("tag_name"),
        releaseNoteHtml = obj.optString("body_html", ""),
        releaseUrl = obj.getString("html_url"),
    )
}

data class VersionInfo(val versionCode: Int, val versionName: String) {
    companion object {
        fun fromTagName(tagName: String): VersionInfo {
            val versionCode: Int
            val versionName: String

            val split = tagName.split('-', limit = 2)
            if (split.count() == 2) {
                versionCode = split[0].toIntOrNull() ?: 0
                versionName = split[1]
            } else {
                versionCode = tagName.split('.').last().toIntOrNull() ?: 0
                versionName = tagName
            }
            return VersionInfo(versionCode, versionName)
        }
    }
}

const val OWNER = "HiwaYoshihiro"
const val REPO = "ForkAlloy"
const val currentVersionCode = BuildConfig.VERSION_CODE

data class UpdateUiStrings(
    val checkFailed: String = "Could not check for updates.",
    val upToDate: String = "ForkAlloy is up to date.",
    val updateTitleFormat: String = "Found new version of ForkAlloy %1\$s",
)

class UpdateChecker(
    private val uiStrings: UpdateUiStrings = UpdateUiStrings(),
    private val darkThemeOverride: (() -> Boolean)? = null,
    private val fromManagerApp: Boolean = false,
) : CoroutineScope {
    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 10_000

        /**
         * Rolls the 10% auto-update check BEFORE reading remote preferences or allocating a
         * coroutine scope, eliminating IPC and allocations on 90% of target app cold starts.
         */
        fun maybeHookNewActivity(xposed: XposedInterface) {
            if (Random.nextInt(0, 10) != 0) return
            val prefs = xposed.getRemotePreferences("prefs")
            if (prefs.getBoolean("disable_auto_check_update", false)) return
            UpdateChecker().installActivityHook()
        }
    }

    private val job = SupervisorJob()
    override val coroutineContext: CoroutineContext =
        job + Dispatchers.IO + CoroutineExceptionHandler { _, err ->
            Logger.printException({ "coroutineContext error" }, err)
        }

    private var currentActivity = WeakReference<Activity>(null)
    private lateinit var latestVersionInfo: VersionInfo
    private lateinit var latestRelease: ReleaseInfo
    private val checking = AtomicBoolean(false)

    @Volatile
    var runOnce = false

    fun setActivity(activity: Activity) {
        currentActivity = WeakReference(activity)
    }

    fun cancel() {
        job.cancel()
    }

    private fun installActivityHook() {
        val fired = AtomicBoolean(false)
        val unhookRef = AtomicReference<XC_MethodHook.Unhook?>(null)
        val method = XposedHelpers.findMethodExact(
            Instrumentation::class.java,
            "newActivity",
            ClassLoader::class.java,
            String::class.java,
            Intent::class.java,
        )
        val unhook = XposedBridge.hookMethod(method, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val activity = param.result as? Activity ?: return
                if (!fired.compareAndSet(false, true)) return
                runOnce = true
                unhookRef.getAndSet(null)?.unhook()
                currentActivity = WeakReference(activity)
                Logger.printInfo { "start auto check update." }
                runCatching { checkUpdate() }
            }
        })
        unhookRef.set(unhook)
        if (fired.get()) {
            unhookRef.getAndSet(null)?.unhook()
        }
    }

    fun autoCheckUpdate(disableAutoCheck: Boolean = false) {
        if (disableAutoCheck) return
        if (Random.nextInt(0, 10) != 0) return
        Logger.printInfo { "start auto check update." }
        runCatching { checkUpdate() }
    }

    private fun fetchGitHubReleaseJson(url: String): String? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github.html+json")
            setRequestProperty("User-Agent", "ForkAlloy/${BuildConfig.VERSION_NAME}")
        }
        return try {
            val statusCode = connection.responseCode
            if (statusCode != HttpURLConnection.HTTP_OK) {
                Logger.printException { "Failed to fetch release ($url): HTTP $statusCode" }
                return null
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    fun checkUpdate(silent: Boolean = true) {
        if (!checking.compareAndSet(false, true)) return
        launch {
            try {
                val content = fetchGitHubReleaseJson(
                    "https://api.github.com/repos/$OWNER/$REPO/releases/latest",
                )
                if (content == null) {
                    if (!silent) Utils.showToastLong(uiStrings.checkFailed)
                    return@launch
                }

                Logger.printDebug { content }
                latestRelease = parseReleaseInfoJson(content)
                latestVersionInfo = VersionInfo.fromTagName(latestRelease.tagName)
                Logger.printDebug { "$latestVersionInfo" }
                if (latestVersionInfo.versionCode > currentVersionCode) {
                    Logger.printInfo { "Found new version of ForkAlloy ${latestRelease.tagName}" }
                    showUpdateDialog(bypassBackgroundCheck = !silent || fromManagerApp)
                } else {
                    Logger.printInfo { "no update found for ForkAlloy" }
                    if (!silent) Utils.showToastLong(uiStrings.upToDate)
                }
            } catch (e: Throwable) {
                Logger.printException({ "checkUpdate error" }, e)
                if (!silent) Utils.showToastLong(uiStrings.checkFailed)
            } finally {
                checking.set(false)
            }
        }
    }

    private fun showUpdateDialog(bypassBackgroundCheck: Boolean = false) {
        launch(Dispatchers.Main) {
            try {
                val activity = currentActivity.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
                    ?: return@launch
                // The auto check runs from a random cold start, which is often a background one.
                // A dialog belongs to the app the user is looking at, not to the launcher of a
                // push notification.
                if (!bypassBackgroundCheck && !UserNotice.isHostVisible()) {
                    Logger.printInfo { "Update dialog withheld, host app is in the background." }
                    return@launch
                }
                val dark = darkThemeOverride?.invoke() ?: Utils.isDarkModeEnabled()
                val theme =
                    if (dark) R.style.Theme_DeviceDefault_Dialog_Alert
                    else R.style.Theme_DeviceDefault_Light_Dialog_Alert
                val title = runCatching {
                    String.format(uiStrings.updateTitleFormat, latestVersionInfo.versionName)
                }.getOrElse {
                    "Found new version of ForkAlloy ${latestVersionInfo.versionName}"
                }
                val dialog = AlertDialog.Builder(activity, theme)
                    .setTitle(title)
                    .setMessage(
                        Html.fromHtml(latestRelease.releaseNoteHtml, Html.FROM_HTML_MODE_LEGACY),
                    ).setPositiveButton(R.string.ok) { _, _ ->
                        openReleasePage()
                    }.setNegativeButton(activity.getString(R.string.cancel), null)
                    .create()
                dialog.show()
                dialog.findViewById<TextView>(R.id.message)?.movementMethod =
                    LinkMovementMethod.getInstance()
            } catch (e: Throwable) {
                Logger.printException({ "showUpdateDialog error" }, e)
            }
        }
    }

    private fun openReleasePage() {
        try {
            val activity = currentActivity.get() ?: return
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(latestRelease.releaseUrl))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
            Utils.showToastLong(e.message.toString())
        }
    }
}
