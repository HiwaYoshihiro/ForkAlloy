package io.github.nexalloy.common

import android.R
import android.app.Activity
import android.app.AlertDialog
import android.app.Instrumentation
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import android.text.Html
import android.text.method.LinkMovementMethod
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.FileProvider
import app.morphe.extension.shared.Logger
import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import io.github.libxposed.api.XposedInterface
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.UserNotice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

data class ReleaseApkAsset(
    val downloadUrl: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String? = null,
)

data class ReleaseInfo(
    val tagName: String,
    val releaseNoteHtml: String,
    val releaseUrl: String,
    val apkAsset: ReleaseApkAsset? = null,
)

internal fun parseSha256Digest(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (!trimmed.startsWith("sha256:", ignoreCase = true)) return null
    val hex = trimmed.substring(7).trim().lowercase(Locale.ROOT)
    if (hex.length != 64 || hex.any { it !in '0'..'9' && it !in 'a'..'f' }) return null
    return hex
}

internal fun selectReleaseApkAsset(assets: JsonArray?): ReleaseApkAsset? {
    if (assets == null || assets.size() == 0) return null
    val candidates = ArrayList<ReleaseApkAsset>(assets.size())
    for (el in assets) {
        if (!el.isJsonObject) continue
        val obj = el.asJsonObject
        val name = obj.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        val url = obj.get("browser_download_url")?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        if (!name.endsWith(".apk", ignoreCase = true)) continue
        if (!url.startsWith("https://", ignoreCase = true)) continue
        val size = obj.get("size")?.takeIf { it.isJsonPrimitive }?.runCatching { asLong }?.getOrNull() ?: -1L
        val digest = obj.get("digest")?.takeIf { it.isJsonPrimitive }?.asString
        candidates += ReleaseApkAsset(
            downloadUrl = url,
            fileName = name,
            sizeBytes = size,
            sha256 = parseSha256Digest(digest),
        )
    }
    if (candidates.isEmpty()) return null
    return candidates.firstOrNull { asset ->
        val lower = asset.fileName.lowercase(Locale.ROOT)
        lower.startsWith("forkalloy") && "unsigned" !in lower && "debug" !in lower
    } ?: candidates.firstOrNull { asset ->
        val lower = asset.fileName.lowercase(Locale.ROOT)
        "unsigned" !in lower && "debug" !in lower
    } ?: candidates.first()
}

internal fun parseReleaseInfoJson(json: String): ReleaseInfo {
    val obj = JsonParser.parseString(json).asJsonObject
    val notes = obj.get("body_html")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
    val assets = obj.get("assets")?.takeIf { it.isJsonArray }?.asJsonArray
    val releaseUrl = obj.get("html_url").asString
    require(releaseUrl.startsWith("https://", ignoreCase = true)) {
        "Refusing non-HTTPS release URL"
    }
    return ReleaseInfo(
        tagName = obj.get("tag_name").asString,
        releaseNoteHtml = notes,
        releaseUrl = releaseUrl,
        apkAsset = selectReleaseApkAsset(assets),
    )
}

internal fun verifyApkSigningDigests(
    installedDigests: Set<String>,
    archiveDigests: Set<String>,
    archiveHasMultipleSigners: Boolean,
    archiveHistoryDigests: Set<String> = emptySet(),
): String? {
    if (installedDigests.isEmpty()) return null
    if (archiveDigests.isEmpty()) return "missing signature"
    if (archiveHasMultipleSigners) {
        return if (installedDigests == archiveDigests) null else "signature mismatch"
    }
    if (installedDigests.intersect(archiveDigests).isNotEmpty()) return null
    if (archiveHistoryDigests.isNotEmpty() && installedDigests.intersect(archiveHistoryDigests).isNotEmpty()) {
        return null
    }
    return "signature mismatch"
}

internal fun sanitizeApkFileName(raw: String?, fallbackTag: String): String {
    val base = raw?.substringAfterLast('/')?.substringAfterLast('\\').orEmpty()
    val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.')
    if (cleaned.isNotEmpty() && cleaned.endsWith(".apk", ignoreCase = true)) {
        return cleaned
    }
    val safeTag = fallbackTag.replace(Regex("[^A-Za-z0-9._-]"), "_").ifEmpty { "latest" }
    return "ForkAlloy-$safeTag.apk"
}

internal fun computeSha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(32 * 1024)
    FileInputStream(file).use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    val bytes = digest.digest()
    val out = StringBuilder(bytes.size * 2)
    for (b in bytes) {
        val v = b.toInt() and 0xFF
        out.append("0123456789abcdef"[v ushr 4])
        out.append("0123456789abcdef"[v and 0x0F])
    }
    return out.toString()
}

internal fun formatByteSize(bytes: Long): String {
    if (bytes < 0L) return ""
    val kb = 1024.0
    val mb = kb * 1024.0
    return when {
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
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
const val EXTRA_CHECK_UPDATE = "io.github.nexalloy.extra.CHECK_UPDATE"

data class UpdateUiStrings(
    val checkFailed: String = "Could not check for updates.",
    val upToDate: String = "ForkAlloy is up to date.",
    val updateTitleFormat: String = "Found new version of ForkAlloy %1\$s",
    val updateNow: String = "Update now",
    val openReleasePage: String = "Open page",
    val downloadingTitleFormat: String = "Downloading ForkAlloy %1\$s",
    val downloadingProgressFormat: String = "%1\$s / %2\$s (%3\$d%%)",
    val downloadingIndeterminateFormat: String = "%1\$s downloaded",
    val verifyingUpdate: String = "Verifying package…",
    val installingUpdate: String = "Installing update…",
    val updateFailedFormat: String = "Update failed: %1\$s",
    val allowUnknownSources: String = "Allow ForkAlloy to install updates, then tap Update again.",
    val rootInstallFallback: String = "Root install unavailable, opening system installer…",
    val verifyMismatchFormat: String = "APK verification failed (%1\$s)",
    val retry: String = "Retry",
)

class UpdateChecker(
    private val uiStrings: UpdateUiStrings = UpdateUiStrings(),
    private val darkThemeOverride: (() -> Boolean)? = null,
    private val fromManagerApp: Boolean = false,
) : CoroutineScope {
    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val MAX_REDIRECTS = 5
        private const val IO_BUFFER_BYTES = 32 * 1024
        private const val ROOT_INSTALL_TIMEOUT_SECONDS = 120L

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
    private val downloading = AtomicBoolean(false)
    private val activeProgressDialog = AtomicReference<AlertDialog?>(null)

    @Volatile
    private var activeDownloadJob: Job? = null

    @Volatile
    var runOnce = false

    fun setActivity(activity: Activity) {
        currentActivity = WeakReference(activity)
    }

    fun cancel() {
        activeDownloadJob?.cancel()
        activeProgressDialog.getAndSet(null)?.let { dialog ->
            val activity = currentActivity.get()
            if (Looper.myLooper() == Looper.getMainLooper()) {
                runCatching { if (dialog.isShowing) dialog.dismiss() }
            } else {
                activity?.runOnUiThread {
                    runCatching { if (dialog.isShowing) dialog.dismiss() }
                }
            }
        }
        job.cancel()
    }

    private fun dismissProgressDialog(dialog: AlertDialog?) {
        if (dialog == null) return
        activeProgressDialog.compareAndSet(dialog, null)
        runCatching {
            if (dialog.isShowing) dialog.dismiss()
        }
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

    private fun openHttpsConnection(initialUrl: String, accept: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS + 1) {
            val parsed = URL(currentUrl)
            require(parsed.protocol.equals("https", ignoreCase = true)) {
                "Refusing non-HTTPS URL: ${parsed.protocol}"
            }
            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "ForkAlloy/${BuildConfig.VERSION_NAME}")
            }
            val code = try {
                conn.responseCode
            } catch (t: Throwable) {
                conn.disconnect()
                throw t
            }
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                require(!location.isNullOrBlank()) { "Redirect missing Location header (HTTP $code)" }
                currentUrl = URL(parsed, location).toString()
                return@repeat
            }
            return conn
        }
        error("Too many redirects")
    }

    private fun fetchGitHubReleaseJson(url: String): String? {
        val connection = openHttpsConnection(url, "application/vnd.github.html+json")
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

    private fun dialogTheme(): Int {
        val dark = darkThemeOverride?.invoke() ?: Utils.isDarkModeEnabled()
        return if (dark) R.style.Theme_DeviceDefault_Dialog_Alert
        else R.style.Theme_DeviceDefault_Light_Dialog_Alert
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
                val asset = latestRelease.apkAsset
                val title = runCatching {
                    String.format(uiStrings.updateTitleFormat, latestVersionInfo.versionName)
                }.getOrElse {
                    "Found new version of ForkAlloy ${latestVersionInfo.versionName}"
                }
                val noteHtml = buildString {
                    append(latestRelease.releaseNoteHtml)
                    if (fromManagerApp && asset != null && asset.sizeBytes > 0L) {
                        append("<br><small>")
                        append(asset.fileName)
                        append(" · ")
                        append(formatByteSize(asset.sizeBytes))
                        append("</small>")
                    }
                }
                val builder = AlertDialog.Builder(activity, dialogTheme())
                    .setTitle(title)
                    .setMessage(Html.fromHtml(noteHtml, Html.FROM_HTML_MODE_LEGACY))
                    .setNegativeButton(activity.getString(R.string.cancel), null)

                if (fromManagerApp && asset != null) {
                    builder
                        .setPositiveButton(uiStrings.updateNow) { _, _ ->
                            startInAppUpdate(activity, asset, latestRelease.tagName)
                        }
                        .setNeutralButton(uiStrings.openReleasePage) { _, _ ->
                            openReleasePage()
                        }
                } else if (!fromManagerApp) {
                    builder
                        .setPositiveButton(uiStrings.updateNow) { _, _ ->
                            openManagerForUpdate(activity)
                        }
                        .setNeutralButton(uiStrings.openReleasePage) { _, _ ->
                            openReleasePage()
                        }
                } else {
                    builder.setPositiveButton(R.string.ok) { _, _ ->
                        openReleasePage()
                    }
                }
                val dialog = builder.create()
                dialog.show()
                dialog.findViewById<TextView>(R.id.message)?.movementMethod =
                    LinkMovementMethod.getInstance()
            } catch (e: Throwable) {
                Logger.printException({ "showUpdateDialog error" }, e)
            }
        }
    }

    private fun startInAppUpdate(activity: Activity, asset: ReleaseApkAsset, tagName: String) {
        if (!downloading.compareAndSet(false, true)) return

        val pad = (activity.resources.displayMetrics.density * 20).toInt()
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 4)
        }
        val statusText = TextView(activity).apply {
            gravity = Gravity.START
            text = String.format(
                uiStrings.downloadingIndeterminateFormat,
                formatByteSize(0L),
            )
        }
        val progressBar = ProgressBar(activity, null, R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            max = 100
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = pad / 2 }
        }
        container.addView(statusText)
        container.addView(progressBar)

        val title = runCatching {
            String.format(uiStrings.downloadingTitleFormat, latestVersionInfo.versionName)
        }.getOrElse { "Downloading ForkAlloy ${latestVersionInfo.versionName}" }

        val appContext = activity.applicationContext
        val activityPkg = activity.packageName
        val activityCls = activity.javaClass.name
        val activityRef = WeakReference(activity)
        val progressDialog = AlertDialog.Builder(activity, dialogTheme())
            .setTitle(title)
            .setView(container)
            .setCancelable(false)
            .setNegativeButton(activity.getString(R.string.cancel)) { _, _ ->
                activeDownloadJob?.cancel()
            }
            .create()
        progressDialog.setOnDismissListener {
            activeProgressDialog.compareAndSet(progressDialog, null)
        }
        activeProgressDialog.set(progressDialog)
        progressDialog.show()

        val dlJob = launch {
            val updatesDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
            val safeName = sanitizeApkFileName(asset.fileName, tagName)
            val targetApk = File(updatesDir, safeName)
            val partFile = File(updatesDir, "$safeName.part")
            try {
                // Keep only the current release file to avoid stale cached APKs accumulating.
                updatesDir.listFiles()?.forEach { f ->
                    if (f != targetApk && f != partFile) runCatching { f.delete() }
                }

                val hasIntegrityHint = asset.sha256 != null || asset.sizeBytes > 0L
                val cachedValid = hasIntegrityHint &&
                    targetApk.isFile &&
                    targetApk.length() > 0L &&
                    (asset.sizeBytes <= 0L || targetApk.length() == asset.sizeBytes) &&
                    (asset.sha256 == null || computeSha256Hex(targetApk) == asset.sha256)

                if (!cachedValid) {
                    downloadApk(asset, partFile) { downloaded, total ->
                        withContext(Dispatchers.Main) {
                            if (!progressDialog.isShowing) return@withContext
                            if (total > 0L) {
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                progressBar.isIndeterminate = false
                                progressBar.progress = pct
                                statusText.text = String.format(
                                    uiStrings.downloadingProgressFormat,
                                    formatByteSize(downloaded),
                                    formatByteSize(total),
                                    pct,
                                )
                            } else {
                                progressBar.isIndeterminate = true
                                statusText.text = String.format(
                                    uiStrings.downloadingIndeterminateFormat,
                                    formatByteSize(downloaded),
                                )
                            }
                        }
                    }
                    if (targetApk.exists()) targetApk.delete()
                    if (!partFile.renameTo(targetApk)) {
                        partFile.copyTo(targetApk, overwrite = true)
                        partFile.delete()
                    }
                }

                withContext(Dispatchers.Main) {
                    progressBar.isIndeterminate = true
                    statusText.text = uiStrings.verifyingUpdate
                }
                val verifyError = verifyDownloadedApk(appContext, targetApk, asset)
                if (verifyError != null) {
                    runCatching { targetApk.delete() }
                    error(String.format(uiStrings.verifyMismatchFormat, verifyError))
                }

                withContext(Dispatchers.Main) {
                    progressBar.isIndeterminate = true
                    statusText.text = uiStrings.installingUpdate
                }
                val rootOk = tryRootSilentInstall(activityPkg, activityCls, targetApk)
                withContext(Dispatchers.Main) {
                    dismissProgressDialog(progressDialog)
                    val host = activityRef.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
                        ?: return@withContext
                    if (!rootOk) {
                        Utils.showToastLong(uiStrings.rootInstallFallback)
                        launchSystemInstaller(host, targetApk)
                    }
                }
            } catch (_: CancellationException) {
                runCatching { partFile.delete() }
                withContext(NonCancellable + Dispatchers.Main) {
                    dismissProgressDialog(progressDialog)
                }
            } catch (e: Throwable) {
                runCatching { partFile.delete() }
                Logger.printException({ "in-app update failed" }, e)
                withContext(NonCancellable + Dispatchers.Main) {
                    dismissProgressDialog(progressDialog)
                    val host = activityRef.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
                        ?: return@withContext
                    showUpdateErrorDialog(host, asset, tagName, e.message ?: e.javaClass.simpleName)
                }
            } finally {
                downloading.set(false)
                activeDownloadJob = null
            }
        }
        activeDownloadJob = dlJob
    }

    private suspend fun downloadApk(
        asset: ReleaseApkAsset,
        dest: File,
        onProgress: suspend (downloaded: Long, total: Long) -> Unit,
    ) {
        val connection = openHttpsConnection(asset.downloadUrl, "application/octet-stream")
        try {
            val statusCode = connection.responseCode
            if (statusCode != HttpURLConnection.HTTP_OK) {
                error("HTTP $statusCode")
            }
            val headerLen = connection.contentLengthLong
            val total = if (headerLen > 0L) headerLen else asset.sizeBytes
            val buffer = ByteArray(IO_BUFFER_BYTES)
            var downloaded = 0L
            var lastUiMs = 0L
            connection.inputStream.use { input ->
                FileOutputStream(dest).use { output ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastUiMs >= 100L || (total > 0L && downloaded >= total)) {
                            lastUiMs = now
                            onProgress(downloaded, total)
                        }
                    }
                    output.flush()
                }
            }
            if (downloaded <= 0L) error("Empty download")
            if (asset.sizeBytes > 0L && downloaded != asset.sizeBytes) {
                error("size ${downloaded}/${asset.sizeBytes}")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun verifyDownloadedApk(
        context: android.content.Context,
        apkFile: File,
        asset: ReleaseApkAsset,
    ): String? {
        if (!apkFile.isFile || apkFile.length() <= 0L) return "missing file"
        if (asset.sizeBytes > 0L && apkFile.length() != asset.sizeBytes) {
            return "size mismatch"
        }
        if (asset.sha256 != null) {
            val actual = computeSha256Hex(apkFile)
            if (actual != asset.sha256) return "sha256 mismatch"
        }
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archive = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return "invalid APK"
        if (archive.packageName != context.packageName) {
            return "wrong package: ${archive.packageName}"
        }
        if (archive.longVersionCode < currentVersionCode.toLong()) {
            return "downgrade blocked"
        }
        val installed = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull()
        val installedInfo = installed?.signingInfo
        val archiveInfo = archive.signingInfo
        val installedSigs = installedInfo?.apkContentsSigners?.map { sha256HexBytes(it.toByteArray()) }?.toSet().orEmpty()
        val archiveSigs = archiveInfo?.apkContentsSigners?.map { sha256HexBytes(it.toByteArray()) }?.toSet().orEmpty()
        val archiveHistory = if (archiveInfo != null && !archiveInfo.hasMultipleSigners()) {
            archiveInfo.signingCertificateHistory?.map { sha256HexBytes(it.toByteArray()) }?.toSet().orEmpty()
        } else {
            emptySet()
        }
        return verifyApkSigningDigests(
            installedDigests = installedSigs,
            archiveDigests = archiveSigs,
            archiveHasMultipleSigners = archiveInfo?.hasMultipleSigners() == true,
            archiveHistoryDigests = archiveHistory,
        )
    }

    private fun sha256HexBytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val out = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            out.append("0123456789abcdef"[v ushr 4])
            out.append("0123456789abcdef"[v and 0x0F])
        }
        return out.toString()
    }

    private fun tryRootSilentInstall(pkg: String, cls: String, apkFile: File): Boolean {
        val safeIdent = Regex("^[A-Za-z0-9_.]+$")
        if (!safeIdent.matches(pkg) || !safeIdent.matches(cls)) return false
        val size = apkFile.length()
        if (size <= 0L) return false
        val script =
            "pm install -r -S $size; rc=\$?; " +
                "if [ \$rc -eq 0 ]; then (sleep 1; am start -n $pkg/$cls) >/dev/null 2>&1 & fi; " +
                "exit \$rc"
        var proc: Process? = null
        return runCatching {
            val started = ProcessBuilder("su", "-c", script)
                .redirectErrorStream(true)
                .start()
            proc = started
            val outBuf = StringBuffer()
            val readerThread = Thread {
                runCatching {
                    started.inputStream.bufferedReader().use { r ->
                        val lineBuf = CharArray(512)
                        while (true) {
                            val n = r.read(lineBuf)
                            if (n <= 0) break
                            if (outBuf.length < 4096) outBuf.append(lineBuf, 0, n)
                        }
                    }
                }
            }.apply { isDaemon = true; start() }
            FileInputStream(apkFile).use { input ->
                started.outputStream.use { out ->
                    val buf = ByteArray(IO_BUFFER_BYTES)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                    out.flush()
                }
            }
            val finished = started.waitFor(ROOT_INSTALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                started.destroyForcibly()
                Logger.printInfo { "Root install timed out" }
                return@runCatching false
            }
            readerThread.join(1000L)
            val output = outBuf.toString()
            val ok = started.exitValue() == 0 && output.contains("Success")
            if (!ok) {
                Logger.printInfo { "Root install exit=${started.exitValue()} out=${output.trim()}" }
            }
            ok
        }.getOrElse {
            proc?.destroyForcibly()
            Logger.printInfo { "Root install unavailable: ${it.javaClass.simpleName}: ${it.message}" }
            false
        }
    }

    private fun launchSystemInstaller(activity: Activity, apkFile: File) {
        try {
            if (!activity.packageManager.canRequestPackageInstalls()) {
                Utils.showToastLong(uiStrings.allowUnknownSources)
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activity.packageName}"),
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                activity.startActivity(permIntent)
                return
            }
            val uri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        } catch (e: Throwable) {
            Logger.printException({ "launchSystemInstaller error" }, e)
            Utils.showToastLong(e.message ?: e.javaClass.simpleName)
            openReleasePage()
        }
    }

    private fun showUpdateErrorDialog(
        activity: Activity,
        asset: ReleaseApkAsset,
        tagName: String,
        detail: String,
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        AlertDialog.Builder(activity, dialogTheme())
            .setTitle(latestVersionInfo.versionName)
            .setMessage(String.format(uiStrings.updateFailedFormat, detail))
            .setPositiveButton(uiStrings.retry) { _, _ ->
                startInAppUpdate(activity, asset, tagName)
            }
            .setNeutralButton(uiStrings.openReleasePage) { _, _ ->
                openReleasePage()
            }
            .setNegativeButton(activity.getString(R.string.cancel), null)
            .show()
    }

    private fun openManagerForUpdate(activity: Activity) {
        val launched = runCatching {
            val intent = activity.packageManager.getLaunchIntentForPackage(BuildConfig.APPLICATION_ID)
                ?: Intent().setClassName(
                    BuildConfig.APPLICATION_ID,
                    "io.github.nexalloy.activity.SettingsActivity",
                )
            intent.putExtra(EXTRA_CHECK_UPDATE, true)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            activity.startActivity(intent)
        }.isSuccess
        if (!launched) {
            openReleasePage()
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
