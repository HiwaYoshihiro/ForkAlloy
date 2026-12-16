package io.github.nexalloy.activity

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import io.github.libxposed.service.XposedService
import io.github.nexalloy.BuildConfig
import io.github.nexalloy.appPatchConfigurations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class HookedTargetSnapshot(
    val packageName: String,
    val uid: Int,
    val pid: Int,
    val processName: String,
    val stateName: String,
    val isStale: Boolean,
    val loadedVersionCode: Long,
)

internal data class ForkAlloyServiceInfo(
    val frameworkName: String,
    val frameworkVersion: String,
    val frameworkVersionCode: Long,
    val apiVersion: Int,
    val scope: Set<String>,
    val runningTargets: List<HookedTargetSnapshot>,
)

internal interface PreferenceStoreAdapter {
    fun readAll(storeName: String): Map<String, Any?>
    fun replaceAll(storeName: String, values: Map<String, Any?>)
}

internal class XposedPreferenceStoreAdapter(
    private val service: XposedService?,
) : PreferenceStoreAdapter {
    override fun readAll(storeName: String): Map<String, Any?> =
        checkNotNull(service).getRemotePreferences(storeName).all.toMap()

    override fun replaceAll(storeName: String, values: Map<String, Any?>) {
        val prefs = checkNotNull(service).getRemotePreferences(storeName)
        val editor = prefs.edit()
        editor.clear()
        values.forEach { (key, value) -> putTypedPreference(editor, key, value) }
        check(editor.commit()) { "Failed to persist $storeName" }
    }

    private fun putTypedPreference(editor: SharedPreferences.Editor, key: String, value: Any?) {
        when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is Double -> editor.putFloat(key, value.toFloat())
            is String -> editor.putString(key, value)
            is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
        }
    }
}

internal data class BackupExportResult(
    val json: String,
    val appCount: Int,
)

internal data class BackupRestoreResult(
    val restoredPackages: List<String>,
    val restoredEntryCount: Int,
    val restoredManagerKeys: Int,
    val skippedPackages: Int,
    val restoredUiPrefs: ForkAlloyUiPreferences?,
)

/**
 * Lossless JSON exporter & importer for ForkAlloy remote Xposed preferences (all supported target
 * packages + module prefs) and portable UI settings. Uses Gson's tree DOM API so backups work
 * identically under Android R8 minification and local JVM unit tests without reflection rules.
 */
internal object ForkAlloyConfigBackup {
    const val SCHEMA_VERSION = 1
    const val MANAGER_PREFS_STORE = "prefs"
    private val prettyGson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    fun exportJson(
        store: PreferenceStoreAdapter,
        uiPrefs: ForkAlloyUiPreferences,
        packageNames: List<String> = appPatchConfigurations.map { it.packageName },
        appVersionName: String = BuildConfig.VERSION_NAME,
        appVersionCode: Int = BuildConfig.VERSION_CODE,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): String = exportWithSummary(
        store = store,
        uiPrefs = uiPrefs,
        packageNames = packageNames,
        appVersionName = appVersionName,
        appVersionCode = appVersionCode,
        exportedAtMs = exportedAtMs,
    ).json

    fun exportWithSummary(
        store: PreferenceStoreAdapter,
        uiPrefs: ForkAlloyUiPreferences,
        packageNames: List<String> = appPatchConfigurations.map { it.packageName },
        appVersionName: String = BuildConfig.VERSION_NAME,
        appVersionCode: Int = BuildConfig.VERSION_CODE,
        exportedAtMs: Long = System.currentTimeMillis(),
    ): BackupExportResult {
        val root = JsonObject()
        root.addProperty("schema", SCHEMA_VERSION)
        root.addProperty("exportedBy", "ForkAlloy")
        root.addProperty("versionName", appVersionName)
        root.addProperty("versionCode", appVersionCode)
        root.addProperty("exportedAtMs", exportedAtMs)

        root.add(
            "uiPrefs",
            JsonObject().apply {
                addProperty("homeLayout", uiPrefs.homeLayout.key)
                addProperty("fontStyle", uiPrefs.fontStyle.key)
                addProperty("themeMode", uiPrefs.themeMode.key)
                addProperty("performanceMode", uiPrefs.performanceMode.key)
                addProperty("gridLayout", uiPrefs.gridLayout)
                addProperty("catalogSort", uiPrefs.effectiveCatalogSort().name)
                addProperty("installedFirst", uiPrefs.installedFirst)
                addProperty("accentArgb", uiPrefs.accentArgb)
                addProperty("disableAutoCheckUpdate", uiPrefs.disableAutoCheckUpdate)
            },
        )

        val managerMap = store.readAll(MANAGER_PREFS_STORE)
        root.add("managerPrefs", encodePreferenceMap(managerMap))

        val appsObj = JsonObject()
        var appCount = 0
        packageNames.distinct().sorted().forEach { pkg ->
            val values = store.readAll(pkg)
            if (values.isNotEmpty()) {
                appsObj.add(pkg, encodePreferenceMap(values))
                appCount++
            }
        }
        root.add("appPatches", appsObj)
        return BackupExportResult(json = prettyGson.toJson(root), appCount = appCount)
    }

    // Bound input even for document providers that report no file length.
    internal const val MAX_BACKUP_CHARS = 4 * 1024 * 1024

    fun readBackup(reader: java.io.Reader): String = buildString {
        val buffer = CharArray(8192)
        while (true) {
            val count = reader.read(buffer)
            if (count < 0) break
            require(length + count <= MAX_BACKUP_CHARS) { "Backup too large" }
            append(buffer, 0, count)
        }
    }

    fun importJson(
        json: String,
        store: PreferenceStoreAdapter,
        knownPackages: Set<String> = appPatchConfigurations.map { it.packageName }.toSet(),
        baseUiPrefs: ForkAlloyUiPreferences,
    ): BackupRestoreResult {
        require(json.length <= MAX_BACKUP_CHARS)
        val root = JsonParser.parseString(json).asJsonObject
        val sections = listOf("managerPrefs", "appPatches", "uiPrefs")
        require(sections.any(root::has) && sections.all { !root.has(it) || root.get(it).isJsonObject })
        val schema = root.get("schema")?.takeIf { it.isJsonPrimitive }?.asInt ?: -1
        require(schema == SCHEMA_VERSION) { "Unsupported backup schema: $schema" }

        val uiObj = root.get("uiPrefs")?.takeIf { it.isJsonObject }?.asJsonObject
        val nextUiPrefs = if (uiObj != null) {
            val loadedSort = uiObj.optString("catalogSort")?.let { key ->
                runCatching { ForkAlloyCatalogSort.valueOf(key) }.getOrNull()
            }
            val installedFirst = uiObj.optBoolean("installedFirst", baseUiPrefs.installedFirst)
            val resolvedSort = loadedSort ?: if (installedFirst) {
                ForkAlloyCatalogSort.InstalledFirst
            } else {
                ForkAlloyCatalogSort.Alphabetical
            }
            baseUiPrefs.copy(
                homeLayout = ForkAlloyHomeLayout.fromKey(uiObj.optString("homeLayout") ?: baseUiPrefs.homeLayout.key),
                fontStyle = ForkAlloyFontStyle.fromKey(uiObj.optString("fontStyle") ?: baseUiPrefs.fontStyle.key),
                themeMode = ForkAlloyThemeMode.fromKey(uiObj.optString("themeMode") ?: baseUiPrefs.themeMode.key),
                performanceMode = ForkAlloyPerformanceMode.fromKey(
                    uiObj.optString("performanceMode") ?: baseUiPrefs.performanceMode.key,
                ),
                gridLayout = uiObj.optBoolean("gridLayout", baseUiPrefs.gridLayout),
                catalogSort = resolvedSort,
                installedFirst = resolvedSort == ForkAlloyCatalogSort.InstalledFirst,
                accentArgb = uiObj.optLong("accentArgb", baseUiPrefs.accentArgb),
                disableAutoCheckUpdate = uiObj.optBoolean(
                    "disableAutoCheckUpdate",
                    baseUiPrefs.disableAutoCheckUpdate,
                ),
            )
        } else null

        // Decode every known section before the first destructive replace.
        val staged = linkedMapOf<String, Map<String, Any?>>()
        var restoredManagerKeys = 0
        val mgrObj = root.get("managerPrefs")?.takeIf { it.isJsonObject }?.asJsonObject
        if (mgrObj != null) {
            val map = decodePreferenceMap(mgrObj)
            val merged = map.toMutableMap()
            nextUiPrefs?.let { merged["disable_auto_check_update"] = it.disableAutoCheckUpdate }
            if (merged.isNotEmpty()) {
                staged[MANAGER_PREFS_STORE] = merged
                restoredManagerKeys = merged.size
            }
        } else if (nextUiPrefs != null) {
            val current = store.readAll(MANAGER_PREFS_STORE).toMutableMap()
            current["disable_auto_check_update"] = nextUiPrefs.disableAutoCheckUpdate
            staged[MANAGER_PREFS_STORE] = current
            restoredManagerKeys = 1
        }

        val restoredPackages = mutableListOf<String>()
        var restoredEntryCount = 0
        var skippedPackages = 0
        val appsObj = root.get("appPatches")?.takeIf { it.isJsonObject }?.asJsonObject
        if (appsObj != null) {
            for (pkg in appsObj.keySet()) {
                if (pkg !in knownPackages) {
                    skippedPackages++
                    continue
                }
                val appObj = appsObj.get(pkg).asJsonObject
                val map = decodePreferenceMap(appObj)
                staged[pkg] = map
                restoredPackages.add(pkg)
                restoredEntryCount += map.size
            }
        }

        val original = staged.keys.associateWith { store.readAll(it).toMap() }
        val attempted = mutableListOf<String>()
        try {
            for ((name, values) in staged) {
                if (values == original.getValue(name)) continue
                attempted.add(name)
                store.replaceAll(name, values)
            }
        } catch (failure: Exception) {
            // Remote stores have no shared transaction. A failed commit may already
            // have changed the in-memory map, so include that store in rollback.
            for (name in attempted.asReversed()) {
                try {
                    store.replaceAll(name, original.getValue(name))
                } catch (rollback: Exception) {
                    if (rollback !== failure) failure.addSuppressed(rollback)
                }
            }
            throw failure
        }

        return BackupRestoreResult(
            restoredPackages = restoredPackages,
            restoredEntryCount = restoredEntryCount,
            restoredManagerKeys = restoredManagerKeys,
            skippedPackages = skippedPackages,
            restoredUiPrefs = nextUiPrefs,
        )
    }

    private fun encodePreferenceMap(values: Map<String, Any?>): JsonObject {
        val out = JsonObject()
        values.keys.sorted().forEach { key ->
            encodeTypedValue(values[key])?.let { encoded -> out.add(key, encoded) }
        }
        return out
    }

    private fun encodeTypedValue(value: Any?): JsonObject? = when (value) {
        is Boolean -> JsonObject().apply { addProperty("t", "b"); addProperty("v", value) }
        is Int -> JsonObject().apply { addProperty("t", "i"); addProperty("v", value) }
        is Long -> JsonObject().apply { addProperty("t", "l"); addProperty("v", value) }
        is Float -> JsonObject().apply { addProperty("t", "f"); addProperty("v", value) }
        is Double -> JsonObject().apply { addProperty("t", "f"); addProperty("v", value) }
        is String -> JsonObject().apply { addProperty("t", "s"); addProperty("v", value) }
        is Set<*> -> JsonObject().apply {
            addProperty("t", "ss")
            add(
                "v",
                JsonArray().apply { value.filterIsInstance<String>().sorted().forEach(::add) },
            )
        }
        else -> null
    }

    private fun decodePreferenceMap(obj: JsonObject): Map<String, Any?> {
        val out = linkedMapOf<String, Any?>()
        for (key in obj.keySet()) {
            out[key] = requireNotNull(decodeTypedValue(obj.get(key))) { "Invalid preference: $key" }
        }
        return out
    }

    private fun decodeTypedValue(raw: JsonElement?): Any? {
        if (raw == null || raw.isJsonNull) return null
        if (raw.isJsonObject) {
            val obj = raw.asJsonObject
            if (obj.has("t") && obj.has("v")) {
                val valueEl = obj.get("v")
                return when (obj.optString("t")) {
                    "b" -> valueEl.asJsonPrimitive.takeIf { it.isBoolean }?.asBoolean
                    "i" -> valueEl.asJsonPrimitive.takeIf { it.isNumber }?.asString?.toIntOrNull()
                    "l" -> valueEl.asJsonPrimitive.takeIf { it.isNumber }?.asString?.toLongOrNull()
                    "f" -> valueEl.asJsonPrimitive.takeIf { it.isNumber }?.asFloat?.takeIf { it.isFinite() }
                    "s" -> valueEl.asJsonPrimitive.takeIf { it.isString }?.asString
                    "ss" -> decodeStrings(valueEl.asJsonArray)
                    else -> null
                }
            }
            return null
        }
        if (raw.isJsonPrimitive) {
            val prim: JsonPrimitive = raw.asJsonPrimitive
            return when {
                prim.isBoolean -> prim.asBoolean
                prim.isString -> prim.asString
                prim.isNumber -> {
                    val str = prim.asString
                    if ('.' in str || 'e' in str || 'E' in str) {
                        prim.asFloat
                    } else {
                        val l = prim.asLong
                        if (l in Int.MIN_VALUE..Int.MAX_VALUE) l.toInt() else l
                    }
                }
                else -> null
            }
        }
        return if (raw.isJsonArray) decodeStrings(raw.asJsonArray) else null
    }

    private fun decodeStrings(array: JsonArray): Set<String> = array.mapTo(linkedSetOf()) {
        require(it.isJsonPrimitive && it.asJsonPrimitive.isString)
        it.asString
    }
}

private fun JsonObject.optString(key: String): String? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asString

private fun JsonObject.optBoolean(key: String, defaultValue: Boolean): Boolean =
    runCatching { get(key)?.takeIf { it.isJsonPrimitive }?.asBoolean }.getOrNull() ?: defaultValue

private fun JsonObject.optLong(key: String, defaultValue: Long): Long =
    runCatching { get(key)?.takeIf { it.isJsonPrimitive }?.asLong }.getOrNull() ?: defaultValue

internal data class InstalledPackageVersionInfo(
    val versionCode: Long,
    val versionName: String,
)

internal data class AppDiagnosticFiles(
    val packageName: String,
    val reportText: String?,
    val diagnosticsJsonText: String?,
    val status: String?,
    val hookMissCount: Int,
    val degradedLayerCount: Int,
    val cacheHits: Long,
    val cacheMisses: Long,
    val elapsedMs: Long?,
)

internal object DiagnosticsHelper {
    private val VALID_PACKAGE_REGEX = Regex("^[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+$")

    fun readInstalledVersions(
        context: Context,
        packageNames: List<String>,
    ): Map<String, InstalledPackageVersionInfo> {
        val pm = context.packageManager
        val out = LinkedHashMap<String, InstalledPackageVersionInfo>(packageNames.size)
        for (pkg in packageNames) {
            val info = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
            }.getOrNull() ?: continue
            out[pkg] = InstalledPackageVersionInfo(
                versionCode = PackageInfoCompat.getLongVersionCode(info),
                versionName = info.versionName ?: "?",
            )
        }
        return out
    }

    suspend fun readRootAppReportAsync(packageName: String): AppDiagnosticFiles? =
        withContext(Dispatchers.IO) {
            if (!VALID_PACKAGE_REGEX.matches(packageName)) return@withContext null
            val command = "cd '/data/user/0/$packageName/files' || cd '/data/data/$packageName/files' || exit 1; " +
                "head -c ${MAX_REPORT_BYTES + 1} forkalloy-diagnostics.json; printf '\\000'; " +
                "head -c ${MAX_REPORT_BYTES + 1} forkalloy-report.txt; exit 0"
            val output = try {
                val process = ProcessBuilder("su", "-c", command)
                    .redirectError(File("/dev/null")).start()
                readReportOutput(process)
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            } ?: return@withContext null
            val (jsonText, txtText) = decodeReports(output) ?: return@withContext null
            if (jsonText == null && txtText == null) return@withContext null
            val parsed = jsonText?.let {
                runCatching { JsonParser.parseString(it).takeIf { el -> el.isJsonObject }?.asJsonObject }
                    .getOrNull()
            }
            val status = parsed?.optString("status")?.takeIf { it.isNotBlank() }
            val hookMisses = parsed?.get("hookMisses")?.takeIf { it.isJsonArray }?.asJsonArray?.size() ?: 0
            val degradedLayers = parsed?.get("degradedLayers")?.takeIf { it.isJsonArray }?.asJsonArray?.size() ?: 0
            val telemetry = parsed?.get("telemetry")?.takeIf { it.isJsonObject }?.asJsonObject
            AppDiagnosticFiles(
                packageName = packageName,
                reportText = txtText,
                diagnosticsJsonText = jsonText,
                status = status,
                hookMissCount = hookMisses,
                degradedLayerCount = degradedLayers,
                cacheHits = telemetry?.optLong("cacheHits", 0L) ?: 0L,
                cacheMisses = telemetry?.optLong("cacheMisses", 0L) ?: 0L,
                elapsedMs = parsed?.takeIf { it.has("elapsedMs") }?.optLong("elapsedMs", 0L),
            )
        }

    private const val MAX_REPORT_BYTES = 1024 * 1024

    internal fun decodeReports(bytes: ByteArray): Pair<String?, String?>? {
        val split = bytes.indexOf(0)
        if (split < 0 || split != bytes.lastIndexOf(0)) return null
        fun part(start: Int, length: Int) = if (length in 1..MAX_REPORT_BYTES) {
            String(bytes, start, length, Charsets.UTF_8).takeUnless { it.isBlank() }
        } else null
        return part(0, split) to part(split + 1, bytes.size - split - 1)
    }

    // Drain stdout while the process runs. Waiting first deadlocks on reports larger
    // than the OS pipe buffer. The writer caps each file independently.
    internal suspend fun readReportOutput(process: Process): ByteArray? = coroutineScope {
        try {
            val output = async(Dispatchers.IO) { process.inputStream.use { it.readBytes() } }
            val finished = runInterruptible(Dispatchers.IO) { process.waitFor(3, TimeUnit.SECONDS) }
            if (finished && process.exitValue() == 0) output.await() else null
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    fun formatDiagnosticsReport(
        serviceInfo: ForkAlloyServiceInfo?,
        installedVersions: Map<String, InstalledPackageVersionInfo>,
    ): String = buildString {
        appendLine("ForkAlloy Diagnostics (${BuildConfig.VERSION_NAME} / ${BuildConfig.COMMIT_HASH})")
        appendLine("Build: v${BuildConfig.VERSION_CODE}, Patch: ${BuildConfig.PATCH_VERSION}")
        if (serviceInfo == null) {
            appendLine("Xposed Service: Preview Mode (inactive)")
        } else {
            appendLine(
                "Framework: ${serviceInfo.frameworkName} ${serviceInfo.frameworkVersion} " +
                    "(code ${serviceInfo.frameworkVersionCode}, API v${serviceInfo.apiVersion})",
            )
            appendLine("Scoped packages (${serviceInfo.scope.size}): ${serviceInfo.scope.sorted().joinToString()}")
            appendLine("Running hooked processes (${serviceInfo.runningTargets.size}):")
            serviceInfo.runningTargets.forEach { target ->
                val installed = installedVersions[target.packageName]
                val mismatch = installed != null &&
                    target.loadedVersionCode > 0L &&
                    target.loadedVersionCode != installed.versionCode
                val mismatchNote = if (mismatch) {
                    " [VERSION MISMATCH: installed ${installed.versionCode}]"
                } else ""
                appendLine(
                    "  - ${target.processName} (pid=${target.pid}, state=${target.stateName}, " +
                        "loaded=${target.loadedVersionCode})$mismatchNote",
                )
            }
        }
        appendLine()
        appendLine("Installed supported apps (${installedVersions.size}/${appPatchConfigurations.size}):")
        appPatchConfigurations
            .filter { it.packageName in installedVersions }
            .sortedBy { it.appName }
            .forEach { app ->
                val ver = installedVersions[app.packageName]
                val scoped = serviceInfo?.scope?.contains(app.packageName) == true
                appendLine(
                    "  - ${app.appName} (${app.packageName}) v${ver?.versionName} (${ver?.versionCode}) " +
                        if (scoped) "[SCOPED]" else "[NOT SCOPED]",
                )
            }
    }
}
