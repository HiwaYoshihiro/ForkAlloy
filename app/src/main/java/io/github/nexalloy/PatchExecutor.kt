@file:OptIn(DexKitExperimentalApi::class)

package io.github.nexalloy

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context.MODE_PRIVATE
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.webkit.WebView
import app.morphe.extension.shared.Logger
import app.morphe.extension.shared.ResourceUtils
import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedInterface.Hooker
import io.github.libxposed.api.XposedModuleInterface
import io.github.nexalloy.BuildConfig.DEBUG
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.FingerprintQueryCache
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.DexKitCacheBridge
import org.luckypray.dexkit.annotations.DexKitExperimentalApi
import org.luckypray.dexkit.result.ClassData
import org.luckypray.dexkit.result.FieldData
import org.luckypray.dexkit.result.MethodData
import org.luckypray.dexkit.wrap.DexClass
import org.luckypray.dexkit.wrap.DexField
import org.luckypray.dexkit.wrap.DexMethod
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Member
import java.lang.reflect.Method
import java.util.concurrent.Executors
import kotlin.reflect.KProperty0
import kotlin.system.measureTimeMillis

private val EMPTY_PARAM_CLASSES = emptyArray<Class<*>>()

internal object DexKitNative {
    @Volatile
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (!loaded) {
                System.loadLibrary("dexkit")
                loaded = true
            }
        }
    }
}

private object DiagnosticsWriter {
    private val executor by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "forkalloy-diagnostics").apply { isDaemon = true }
        }
    }

    fun submit(task: () -> Unit) {
        executor.execute {
            runCatching(task).onFailure { XposedBridge.log(it) }
        }
    }
}

typealias FindFunc = DexKitBridge.() -> Any
typealias FindClassFunc = DexKitBridge.() -> ClassData
typealias FindMethodFunc = DexKitBridge.() -> MethodData
typealias FindMethodListFunc = DexKitBridge.() -> List<MethodData>
typealias FindFieldFunc = DexKitBridge.() -> FieldData
typealias FindFieldListFunc = DexKitBridge.() -> List<FieldData>

fun patch(
    name: String = "",
    description: String = "",
    use: Boolean = true,
    func: PatchExecutor.() -> Unit
) =
    Patch(name, description, use, func)

class Patch(
    val name: String,
    val description: String,
    val use: Boolean,
    val run: PatchExecutor.() -> Unit
)

abstract class IHook(val xposed: XposedInterface) : XposedInterface by xposed {
    abstract val classLoader: ClassLoader

    /**
     * Hook application is tolerant; single-value reads are strict.
     *
     * A patch usually hooks several independent sites. Host apps rename and repackage things
     * every release, so on any given build a few fingerprints stop resolving. Before this,
     * the first miss threw and `executePatches` marked the whole patch failed — so a patch
     * with 26 working hooks and 2 broken ones hooked nothing at all.
     *
     * Rules:
     *  - `hookMethod` and `dexMethodList` log the miss and carry on.
     *  - `.method`, `.dexMethod`, `.clazz`, `.field` still throw, because a patch that reads
     *    a resolved member cannot do its work without it and should fail loudly.
     *
     * Misses still show up: a fingerprint that never resolved is absent from the DexKit cache
     * in the target app's shared_prefs, which is how the runtime audit counts them.
     */
    fun DexMethod.hookMethod(callback: XC_MethodHook) {
        runCatching { toMember().hookMethod(callback) }.onFailure { logHookMiss(this@IHook, this, it) }
    }

    fun DexMethod.hookMethod(block: HookDsl<IHookCallback>.() -> Unit) {
        runCatching { toMember().hookMethod(block) }.onFailure { logHookMiss(this@IHook, this, it) }
    }

    protected open fun recordHookMiss(label: String) {}

    internal fun logHookMiss(scope: Any, method: DexMethod, err: Throwable) {
        recordHookMiss("${method.className}->${method.name} (${err.javaClass.simpleName})")
        runCatching {
            app.morphe.extension.shared.Logger.printInfo {
                "hook skipped ${method.className}->${method.name}: " +
                    "${err.javaClass.simpleName}: ${err.message}"
            }
        }
    }

    private fun DexMethod.resolveParamClasses(): Array<Class<*>> {
        if (paramTypeNames.isEmpty()) return EMPTY_PARAM_CLASSES
        return Array(paramTypeNames.size) { index ->
            XposedHelpers.findClass(paramTypeNames[index], classLoader)
        }
    }

    fun DexClass.toClass() = getInstance(classLoader)
    fun DexMethod.toMethod(): Method {
        var clz: Class<*>? = classLoader.loadClass(className)
        val paramClasses = resolveParamClasses()
        while (clz != null) {
            try {
                return clz.getDeclaredMethod(name, *paramClasses).apply { isAccessible = true }
            } catch (_: NoSuchMethodException) {
                clz = clz.superclass
            }
        }
        throw NoSuchMethodException("Method $this not found")
    }

    fun DexMethod.toConstructor(): Constructor<*> {
        var clz: Class<*>? = classLoader.loadClass(className)
        val paramClasses = resolveParamClasses()
        while (clz != null) {
            try {
                return clz.getDeclaredConstructor(*paramClasses).apply { isAccessible = true }
            } catch (_: NoSuchMethodException) {
                clz = clz.superclass
            }
        }
        throw NoSuchMethodException("Method $this not found")
    }

    fun DexMethod.toMember(): Member {
        return when {
            isMethod -> toMethod()
            isConstructor -> toConstructor()
            else -> throw NotImplementedError()
        }
    }

    fun DexField.toField() = getFieldInstance(classLoader)

    override fun getApiVersion(): Int = xposed.apiVersion
}

@Suppress("UNCHECKED_CAST")
class SharedPrefCache(
    val pref: SharedPreferences,
    private val onCacheMiss: () -> Unit = {},
) : DexKitCacheBridge.Cache {
    constructor(app: Application, onCacheMiss: () -> Unit = {}) : this(
        app.getSharedPreferences("xpmorphe", MODE_PRIVATE)!!,
        onCacheMiss,
    )

    private val map = mutableMapOf<String, String>().apply {
        pref.all.forEach { (k, v) ->
            if (v is String) put(k, v)
        }
    }

    @Volatile
    var dirty: Boolean = false
        private set

    override fun clearAll() {
        if (map.isNotEmpty()) {
            map.clear()
            dirty = true
        }
    }

    override fun getString(key: String, default: String?): String? {
        val value = map[key]
        if (value != null) return value
        onCacheMiss()
        return default
    }

    /** Reads a cached value without invoking [onCacheMiss] (used for negative-cache probes). */
    fun peekString(key: String): String? = map[key]

    override fun getAllKeys(): Collection<String> = map.keys

    override fun getStringList(
        key: String, default: List<String>?
    ): List<String>? {
        val value = map[key]
        if (value != null) {
            return if (value.isBlank()) emptyList() else value.split('|')
        }
        onCacheMiss()
        return default
    }

    override fun putString(key: String, value: String) {
        if (map.put(key, value) != value) {
            dirty = true
        }
    }

    override fun putStringList(key: String, value: List<String>) {
        val joined = value.joinToString("|")
        if (map.put(key, joined) != joined) {
            dirty = true
        }
    }

    override fun remove(key: String) {
        if (map.remove(key) != null) {
            dirty = true
        }
    }

    fun saveCache(): Boolean {
        if (!dirty) return false
        val edit = pref.edit()
        edit.clear()
        map.forEach { (k, v) ->
            edit.putString(k, v)
        }
        edit.apply()
        dirty = false
        return true
    }
}

class FingerprintNotFoundException(
    key: String, cause: Throwable? = null, detail: String? = null
) : Exception(
    "Fingerprint $key not found" + (
        detail?.let { ": $it" }
            ?: cause?.let { ": ${it.javaClass.simpleName}: ${it.message}" }
            ?: ""
    ),
    cause,
)

class DependedHookFailedException(
    subHookName: String, exception: Throwable
) : Exception("Depended hook $subHookName failed.", exception)

@SuppressLint("CommitPrefEdits")
class PatchExecutor(
    val appContext: Application,
    val lpparam: XposedModuleInterface.PackageReadyParam,
    xposed: XposedInterface
) : IHook(xposed) {
    override val classLoader = lpparam.classLoader

    /**
     * @see io.github.nexalloy.activity.AppPatchSettingsActivity.AppPatchSettingsFragment.onCreate
     * */
    private val patchPreferences = xposed.getRemotePreferences(lpparam.packageName)

    private lateinit var patches: Array<Patch>
    private val appliedPatches = mutableSetOf<Patch>()
    private val failedPatches = mutableListOf<Patch>()
    private val skippedPatches = mutableSetOf<Patch>()
    private val hookMisses = mutableSetOf<String>()
    private val hookFailures = mutableMapOf<String, String>()
    private var initializationProgress: InitializationProgress? = null

    override fun recordHookMiss(label: String) {
        hookMisses.add(label)
    }

    // cache
    private val moduleRel = BuildConfig.COMMIT_HASH
    private val hostPackageInfo: PackageInfo by lazy(LazyThreadSafetyMode.NONE) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.packageManager.getPackageInfo(
                appContext.packageName,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            @Suppress("DEPRECATION")
            appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        }
    }
    private var cache = SharedPrefCache(appContext) { DexKitNative.ensureLoaded() }
    private val dexSource: DexSource = dexSourceByPackage[lpparam.packageName] ?: DexSource.APK_PATH

    init {
        DexKitCacheBridge.init(cache)
    }

    private fun openDexKit() = when (dexSource) {
        DexSource.CLASS_LOADER -> DexKitCacheBridge.create(lpparam.packageName, classLoader)
        DexSource.APK_PATH -> DexKitCacheBridge.create("", lpparam.applicationInfo.sourceDir)
        DexSource.APK_WITH_SPLITS ->
            if (lpparam.applicationInfo.splitSourceDirs.isNullOrEmpty()) {
                DexKitCacheBridge.create("", lpparam.applicationInfo.sourceDir)
            } else {
                // The default class loader already holds base.apk + installed (non-isolated) splits.
                DexKitCacheBridge.create(lpparam.packageName, classLoader)
            }
    }

    private var dexkitBridge: DexKitCacheBridge.RecyclableBridge? = null
    private val dexkit: DexKitCacheBridge.RecyclableBridge
        get() = dexkitBridge ?: openDexKit().also { dexkitBridge = it }

    fun applyPatches(patches: Array<Patch>) {
        this.patches = patches
        if (dexSource == DexSource.CLASS_LOADER) {
            dexGate = KatanaDexGate(this).also { it.start() }
            return
        }
        val t = measureTimeMillis {
            try {
                loadCacheIfValid()
                executePatches()
                finalizePatching()
                logDebugInfo()
            } finally {
                initializationProgress?.close()
                initializationProgress = null
                dexkitBridge?.let { bridge ->
                    dexkitBridge = null
                    // Release native C++ DexKit buffers off the main thread to avoid ANR / scout stalls.
                    DiagnosticsWriter.submit {
                        runCatching { bridge.close() }
                        FingerprintQueryCache.shared.clearClosedBridges()
                    }
                } ?: FingerprintQueryCache.shared.clearClosedBridges()
            }
        }
        Logger.printDebug { "${lpparam.packageName} handleLoadPackage: ${t}ms" }
    }

    fun isPatchEnabled(patch: Patch): Boolean =
        patchPreferences.getBoolean(patch.name, patch.use)

    private var dexGate: KatanaDexGate? = null
    private var cacheChecked = false

    internal val enabledPatchCount: Int
        get() = patches.count { patchPreferences.getBoolean(it.name, it.use) }

    internal val outstandingPatchCount: Int
        get() = enabledPatchCount - appliedPatches.size

    internal fun runDeferredAttempt(finalAttempt: Boolean, probe: () -> Boolean): Boolean {
        if (!finalAttempt && !runCatching { probe() }.getOrDefault(false)) {
            Logger.printDebug { "${lpparam.packageName}: dex not ready yet, will retry" }
            return false
        }
        if (!cacheChecked) {
            loadCacheIfValid()
            cacheChecked = true
        }
        try {
            failedPatches.clear()
            skippedPatches.clear()
            val t = measureTimeMillis { executePatches() }
            Logger.printDebug {
                "${lpparam.packageName} attempt: ${t}ms applied=${appliedPatches.size}/$enabledPatchCount"
            }
            val done = outstandingPatchCount <= 0 && failedPatches.isEmpty()
            if (done || finalAttempt) {
                finalizePatching()
                logDebugInfo()
            }
            return done
        } finally {
            dexkitBridge?.let { bridge ->
                runCatching { bridge.close() }
                dexkitBridge = null
            }
        }
    }
    
    @Suppress("UNCHECKED_CAST")
    private fun loadCacheIfValid() {
        // cache by host update time + module version
        // also no cache if is DEBUG
        val packageInfo = hostPackageInfo

        val id = "${packageInfo.lastUpdateTime}-$moduleRel"
        val cachedId = cache.getString("id", null)
        val isCached = cachedId.equals(id) && !DEBUG

        Logger.printInfo { "cache ID : $id" }
        Logger.printInfo { "cached ID: ${cachedId ?: ""}" }
        Logger.printInfo { "Using cached keys: $isCached" }

        if (!isCached) {
            DexKitNative.ensureLoaded()
            cache.clearAll()
            cache.putString("id", id)
            val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Application.getProcessName()
            } else {
                appContext.getSystemService(ActivityManager::class.java).runningAppProcesses
                    ?.firstOrNull { it.pid == Process.myPid() }?.processName
            }
            if (lpparam.packageName == "com.google.android.youtube" && processName == lpparam.packageName) {
                initializationProgress = runCatching {
                    InitializationProgress.start(appContext, enabledPatchCount)
                }.onFailure { XposedBridge.log(it) }.getOrNull()
            }
            if (initializationProgress == null) {
                UserNotice.show("ForkAlloy is initializing, please wait...")
            }
        }
    }

    private fun executePatches() {
        var enabledProgress = 0
        initializationProgress?.update(0)
        patches.forEach { hook ->
            if (appliedPatches.contains(hook)) return@forEach
            val isEnabled = isPatchEnabled(hook)
            if (!isEnabled) {
                // A disabled patch was never given a chance to run, so it must not be counted as
                // applied. Reports used to fold it into the applied total, which made
                // "applied: 42 / 42" true on a build where 76 of 157 toggles were off.
                skippedPatches.add(hook)
                return@forEach // Pref Key
            }
            runCatching { runPatch(hook) }.onFailure { err ->
                XposedBridge.log(err)
                // Same reason as in dependsOn: the report is the only place this survives on a
                // device without a readable logcat.
                hookFailures[hook.name] = "${err.javaClass.simpleName}: ${err.message}"
                failedPatches.add(hook)
            }.onSuccess {
                appliedPatches.add(hook)
            }
            enabledProgress++
            initializationProgress?.update(enabledProgress)
        }
    }

    private fun runPatch(hook: Patch) {
        // Match settings: internal dependencies keep the enclosing patch's label visible.
        if (hook.name.isBlank() || hook.name.startsWith("<")) {
            hook.run(this)
            return
        }
        val previousName = initializationProgress?.setPatchName(hook.name)
        try {
            hook.run(this)
        } finally {
            initializationProgress?.setPatchName(previousName)
        }
    }

    private fun finalizePatching() {
        cache.saveCache()
        writeDiagnostics()
        val success = failedPatches.isEmpty()
        if (!success) {
            XposedBridge.log("${lpparam.applicationInfo.packageName} version: ${getAppVersion()}")
            UserNotice.show("Error while apply following patches:\n${failedPatches.joinToString { it.name }}")
        }
    }

    /**
     * Drops a plain-text report in the target app's own files directory so the module can be
     * audited without logcat. Several ROMs ship a user build where the log buffers are
     * unreadable and LSPosed's module log stays empty unless verbose logging is enabled.
     *
     * Path: /data/data/<target>/files/forkalloy-report.txt
     */
    private fun writeDiagnostics() {
        val targetPackage = lpparam.applicationInfo.packageName
        val targetVersion = getAppVersion()
        val patchList = patches
        val failedSnapshot = HashSet(failedPatches)
        val skippedSnapshot = HashSet(skippedPatches)
        val failuresSnapshot = HashMap(hookFailures)
        val missesSnapshot = ArrayList(hookMisses)
        val ctx = appContext
        DiagnosticsWriter.submit {
            val applied = patchList.filter { it !in failedSnapshot && it !in skippedSnapshot }
            val enabledCount = patchList.size - skippedSnapshot.size
            val sortedFailures = if (failuresSnapshot.isEmpty()) null else failuresSnapshot.toSortedMap()
            if (missesSnapshot.size > 1) missesSnapshot.sort()
            val text = buildString(1024) {
                append("ForkAlloy ").append(BuildConfig.VERSION_NAME)
                    .append(" (").append(BuildConfig.COMMIT_HASH).append(")\n")
                append("target : ").append(targetPackage).append(' ').append(targetVersion).append('\n')
                append('\n')
                // Three numbers, because two of them used to hide each other: patches switched off
                // in the UI were silently counted as applied, so "42 / 42" could describe a build
                // where most toggles were off and nothing had run.
                append("applied: ").append(applied.size)
                    .append(" / ").append(enabledCount).append(" enabled")
                    .append(" / ").append(patchList.size).append(" total\n")
                applied.forEach { append("  ok       ").append(it.name).append('\n') }
                patchList.filter { it in failedSnapshot }.forEach { append("  FAILED   ").append(it.name).append('\n') }
                if (skippedSnapshot.isNotEmpty()) {
                    append('\n')
                    append("switched off in ForkAlloy, so not applied (").append(skippedSnapshot.size).append("):\n")
                    patchList.filter { it in skippedSnapshot }.forEach {
                        append("  off      ").append(it.name).append('\n')
                    }
                }
                if (sortedFailures != null) {
                    append('\n')
                    append("why each patch aborted:\n")
                    sortedFailures.forEach { (name, why) ->
                        append("  ").append(name).append(" -> ").append(why).append('\n')
                    }
                }
                append('\n')
                append("hook misses on this build:\n")
                if (missesSnapshot.isEmpty()) append("  none\n")
                else missesSnapshot.forEach { append("  - ").append(it).append('\n') }
                // A popup that never came is not a bug on its own: the module only speaks to
                // someone already looking at the app, so say what it chose.
                append('\n')
                append("module messages: ").append(UserNotice.summary()).append('\n')
            }
            val filesDir = ctx.filesDir
            filesDir.mkdirs()
            java.io.File(filesDir, "forkalloy-report.txt").writeText(text)
        }
    }

    private fun logDebugInfo() {
        val success = failedPatches.isEmpty()
        if (DEBUG) {
            XposedBridge.log("${lpparam.applicationInfo.packageName} version: ${getAppVersion()}")
            if (success) {
                Utils.showToastLong("apply patches success")
            }
        }
    }

    private fun getAppVersion(): String {
        val packageInfo = hostPackageInfo
        val versionName = packageInfo.versionName
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION") packageInfo.versionCode
        }
        return "$versionName ($versionCode)"
    }

    fun dependsOn(vararg patches: Patch) {
        patches.forEach { hook ->
            if (appliedPatches.contains(hook)) return@forEach
            runCatching { runPatch(hook) }.onFailure { err ->
                // Keep the message: it is the only trace of why a patch body aborted on a
                // device where logcat is unusable.
                hookFailures[hook.name] = "${err.javaClass.simpleName}: ${err.message}"
                throw DependedHookFailedException(hook.name, err)
            }.onSuccess {
                appliedPatches.add(hook)
            }
        }
    }

    val KProperty0<FindMethodFunc>.dexMethod
        get() = getDexMethod(this.name, this.get())

    val KProperty0<FindMethodFunc>.method
        get() = dexMethod.toMethod()

    @get:JvmName("getFingerprintPropertyMethod")
    val KProperty0<Fingerprint>.method: Method
        get() {
            val fingerprint = get()
            return getDexMethod(name) { fingerprint() }.toMethod()
        }

    val KProperty0<FindMethodFunc>.constructor
        get() = dexMethod.toConstructor()

    val KProperty0<FindMethodFunc>.member
        get() = dexMethod.toMember()

    val KProperty0<FindMethodFunc>.memberOrNull
        get() = runCatching { this.member }.getOrNull()

    /**
     * Same tolerance as [hookMethod], for call sites that need to *look at* the target before
     * deciding what to do with it. Prefer these over [method] / [clazz] wherever the patch can
     * carry on without the member; keep the strict properties where it cannot.
     */
    val KProperty0<FindMethodFunc>.methodOrNull: Method?
        get() = runCatching { method }.onFailure { logResolveMiss(this, it) }.getOrNull()

    val KProperty0<FindClassFunc>.clazzOrNull: Class<*>?
        get() = runCatching { clazz }.onFailure { logResolveMiss(this, it) }.getOrNull()

    fun KProperty0<FindMethodFunc>.hookMethod(block: HookDsl<IHookCallback>.() -> Unit) {
        runCatching { dexMethod }.onFailure { logResolveMiss(this, it) }
            .onSuccess { runCatching { it.hookMethod(block) }.onFailure { e -> logHookMiss(this@PatchExecutor, it, e) } }
    }
    fun KProperty0<FindMethodFunc>.hookMethod(callback: XC_MethodHook) {
        runCatching { dexMethod }.onFailure { logResolveMiss(this, it) }
            .onSuccess { runCatching { it.hookMethod(callback) }.onFailure { e -> logHookMiss(this@PatchExecutor, it, e) } }
    }

    private fun logResolveMiss(prop: kotlin.reflect.KProperty0<*>, err: Throwable) {
        hookMisses.add("${prop.name} (${err.javaClass.simpleName})")
        Logger.printInfo {
            "fingerprint skipped ${prop.name}: ${err.javaClass.simpleName}: ${err.message}"
        }
    }

    /**
     * Applies a layer that is allowed to be missing, and returns whether it landed.
     *
     * A patch usually hooks several independent sites. When the host app renames something,
     * one fingerprint stops resolving while the others keep working — but `executePatches`
     * catches failures at patch granularity, so without this the first dead fingerprint
     * aborts every layer after it and the whole patch reports as failed.
     *
     * Use this for any layer whose loss degrades the feature instead of disabling it: an ad
     * fetcher that stops running still stops ads, even if the label-hider above it is gone.
     *
     * The failure is logged at info level, not swallowed — it shows up in LSPosed logs and in
     * the per-patch status, it just does not take the rest of the patch down with it.
     */
    fun layer(label: String, block: () -> Unit): Boolean =
        runCatching(block)
            .onFailure { err ->
                Logger.printInfo {
                    "[$label] layer unavailable: ${err.javaClass.simpleName}: ${err.message}"
                }
            }
            .isSuccess

    /**
     * A list fingerprint that fails to resolve yields an empty list instead of throwing.
     *
     * Every current caller walks the result with `forEach { it.hookMethod { } }`, so an empty
     * list simply means those hooks do not land — the rest of the patch still runs. Reading a
     * single member still throws, so patches that cannot work without it fail loudly.
     */
    val KProperty0<FindMethodListFunc>.dexMethodList
        get() = runCatching { getDexMethods(this.name, this.get()) }
            .onFailure { logResolveMiss(this, it) }
            .getOrDefault(emptyList())

    val KProperty0<FindFieldFunc>.dexField
        get() = getDexField(this.name, this.get())

    val KProperty0<FindFieldFunc>.field
        get() = dexField.toField()

    val KProperty0<FindFieldFunc>.fieldOrNull: Field?
        get() = runCatching { field }.onFailure { logResolveMiss(this, it) }.getOrNull()

    val KProperty0<FindFieldListFunc>.fieldList: List<Field>
        get() = dexkit.getFieldsDirect(this.name, wrapFindList(this.name, this.get()) { it.descriptor })
            .map { it.toField() }

    val KProperty0<FindFieldFunc>.declaredClass
        get() = classLoader.loadClass(dexField.declaredClassName)

    val KProperty0<FindFieldFunc>.type
        get() = classLoader.loadClass(dexField.className)

    val KProperty0<FindClassFunc>.dexClass
        get() = getDexClass(this.name, this.get())

    val KProperty0<FindClassFunc>.clazz
        get() = dexClass.toClass()

    // Fingerprint object extensions

    private val Fingerprint.cacheKey
        get() = this::class.simpleName ?: error("Anonymous Fingerprint has no cache key")

    fun Fingerprint.hookMethod(block: HookDsl<IHookCallback>.() -> Unit) {
        runCatching { getDexMethod(cacheKey) { this@hookMethod.run() } }
            .onFailure { Logger.printInfo { "fingerprint skipped $cacheKey: ${it.javaClass.simpleName}: ${it.message}" } }
            .onSuccess { dm -> runCatching { dm.hookMethod(block) }.onFailure { logHookMiss(this@PatchExecutor, dm, it) } }
    }

    fun Fingerprint.hookMethod(callback: XC_MethodHook) {
        runCatching { getDexMethod(cacheKey) { this@hookMethod.run() } }
            .onFailure { Logger.printInfo { "fingerprint skipped $cacheKey: ${it.javaClass.simpleName}: ${it.message}" } }
            .onSuccess { dm -> runCatching { dm.hookMethod(callback) }.onFailure { logHookMiss(this@PatchExecutor, dm, it) } }
    }

    val Fingerprint.dexMethod get() = getDexMethod(cacheKey) { this@dexMethod.run() }

    val Fingerprint.member get() = dexMethod.toMember()

    val Fingerprint.memberOrNull get() = runCatching { this.member }.getOrNull()

    val Fingerprint.method get() = dexMethod.toMethod()

    val Fingerprint.declaredClass get() = classLoader.loadClass(dexMethod.declaredClassName)

    val Fingerprint.constructor get() = dexMethod.toConstructor()

    private inline fun <reified T : Any> wrapFind(
        key: String,
        crossinline funcFunc: DexKitBridge.() -> T,
        crossinline onError: (Throwable) -> Unit = {},
        crossinline serializer: (T) -> String
    ): DexKitBridge.() -> T? {
        return {
            try {
                funcFunc().also { Logger.printInfo { "$key Matches: ${serializer(it)}" } }
            } catch (e: Exception) {
                Logger.printInfo({ "Fingerprint $key Not Found" }, e)
                onError(e)
                null
            }
        }
    }

    private inline fun <reified T : Any> wrapFindList(
        key: String,
        crossinline funcFunc: DexKitBridge.() -> List<T>,
        crossinline serializer: (T) -> String
    ): DexKitBridge.() -> List<T> {
        return {
            try {
                funcFunc().also {
                    Logger.printInfo { "$key Matches: ${it.joinToString { serializer(it) }}" }
                }
            } catch (e: Exception) {
                Logger.printInfo({ "Fingerprint $key Not Found" }, e)
                emptyList()
            }
        }
    }

    private val allowNegativeCache: Boolean
        get() = dexSource != DexSource.CLASS_LOADER

    private fun cachedMissReason(kind: String, key: String): String? =
        if (allowNegativeCache) cache.peekString("miss:$kind:$key") else null

    private fun recordMiss(kind: String, key: String, failure: Throwable?) {
        if (!allowNegativeCache) return
        val reason = failure?.let { "${it.javaClass.simpleName}: ${it.message}" } ?: "No result"
        cache.putString("miss:$kind:$key", reason)
    }

    private inline fun getDexClass(
        key: String, crossinline findFunc: DexKitBridge.() -> ClassData
    ): DexClass {
        cachedMissReason("c", key)?.let { throw FingerprintNotFoundException(key, detail = it) }
        var failure: Throwable? = null
        return dexkit.getClassDirectOrNull(key, wrapFind(key, findFunc, { failure = it }) { it.descriptor })
            ?: run {
                recordMiss("c", key, failure)
                throw FingerprintNotFoundException(key, failure)
            }
    }

    private inline fun getDexMethod(
        key: String, crossinline findFunc: DexKitBridge.() -> MethodData
    ): DexMethod {
        cachedMissReason("m", key)?.let { throw FingerprintNotFoundException(key, detail = it) }
        var failure: Throwable? = null
        return dexkit.getMethodDirectOrNull(key, wrapFind(key, findFunc, { failure = it }) { it.descriptor })
            ?: run {
                recordMiss("m", key, failure)
                throw FingerprintNotFoundException(key, failure)
            }
    }

    private inline fun getDexField(
        key: String, crossinline findFunc: DexKitBridge.() -> FieldData
    ): DexField {
        cachedMissReason("f", key)?.let { throw FingerprintNotFoundException(key, detail = it) }
        var failure: Throwable? = null
        return dexkit.getFieldDirectOrNull(key, wrapFind(key, findFunc, { failure = it }) { it.descriptor })
            ?: run {
                recordMiss("f", key, failure)
                throw FingerprintNotFoundException(key, failure)
            }
    }

    private inline fun getDexMethods(
        key: String, crossinline findFunc: DexKitBridge.() -> List<MethodData>
    ): List<DexMethod> = dexkit.getMethodsDirectOrEmpty(
        key, wrapFindList(key, findFunc) { it.descriptor })
}

val ExtensionResourceHook = patch {
    appContext.addModuleAssets()
    // Morphe creates a separate configuration context for an explicit language.
    Utils.getContext().takeIf { it !== appContext }?.addModuleAssets()
    ResourceUtils.fallbackPackageName = BuildConfig.APPLICATION_ID

    appContext.callMethod(
        "registerActivityLifecycleCallbacks", object : Application.ActivityLifecycleCallbacks {
            var handleWebView: Boolean = false

            override fun onActivityCreated(activity: Activity, bundle: Bundle?) {
                Logger.printDebug { "onActivityCreated $activity" }
                if (!handleWebView) {
                    WebView(activity).destroy()
                    appContext.addModuleAssets()
                    handleWebView = true
                }

                activity.addModuleAssets()
            }

            override fun onActivityDestroyed(activity: Activity) {
                Logger.printDebug { "onActivityDestroyed $activity" }
            }

            override fun onActivityPaused(activity: Activity) {
                Logger.printDebug { "onActivityPaused $activity" }
            }

            override fun onActivityResumed(activity: Activity) {
                Logger.printDebug { "onActivityResumed $activity" }
                activity.addModuleAssets()
            }

            override fun onActivitySaveInstanceState(activity: Activity, bundle: Bundle) {
                Logger.printDebug { "onActivitySaveInstanceState $activity" }
            }

            override fun onActivityStarted(activity: Activity) {
                Logger.printDebug { "onActivityStarted $activity" }
            }

            override fun onActivityStopped(activity: Activity) {
                Logger.printDebug { "onActivityStopped $activity" }
            }
        })
}
