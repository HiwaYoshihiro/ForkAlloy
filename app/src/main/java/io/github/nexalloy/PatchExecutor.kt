@file:OptIn(DexKitExperimentalApi::class)

package io.github.nexalloy

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.Context.MODE_PRIVATE
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.webkit.WebView
import app.morphe.extension.shared.Logger
import app.morphe.extension.shared.ResourceUtils
import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModuleInterface
import io.github.nexalloy.BuildConfig.DEBUG
import io.github.nexalloy.morphe.CachingResourceFinder
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.FingerprintQueryCache
import io.github.nexalloy.morphe.resourceMappings
import org.json.JSONArray
import org.json.JSONObject
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.DexKitCacheBridge
import org.luckypray.dexkit.annotations.DexKitExperimentalApi
import org.luckypray.dexkit.exceptions.NoResultException
import org.luckypray.dexkit.exceptions.NonUniqueResultException
import org.luckypray.dexkit.result.ClassData
import org.luckypray.dexkit.result.FieldData
import org.luckypray.dexkit.result.MethodData
import org.luckypray.dexkit.wrap.DexClass
import org.luckypray.dexkit.wrap.DexField
import org.luckypray.dexkit.wrap.DexMethod
import java.io.File
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Member
import java.lang.reflect.Method
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.jvm.internal.CallableReference
import kotlin.jvm.internal.ClassBasedDeclarationContainer
import kotlin.reflect.KProperty0
import kotlin.system.measureTimeMillis

private const val CACHE_NO_RESULT = "CACHE_NO_RESULT"
private const val CACHE_NON_UNIQUE = "CACHE_NON_UNIQUE"
private const val NOT_APPLICABLE_PREFIX = "NOT_APPLICABLE: "

private val EMPTY_PARAM_CLASSES = emptyArray<Class<*>>()
private const val EXTENDED_IDLE_TIMEOUT_MS = 30_000L
private const val DEFAULT_IDLE_TIMEOUT_MS = 5_000L

internal fun KProperty0<*>.cacheKey(): String {
    val owner = ((this as? CallableReference)?.owner as? ClassBasedDeclarationContainer)?.jClass?.name
    return if (owner != null) "$owner#$name" else name
}

internal object DelegatingDexKitCache : DexKitCacheBridge.Cache {
    @Volatile
    private var delegate: DexKitCacheBridge.Cache? = null
    private val initialized = AtomicBoolean(false)

    fun bind(cache: DexKitCacheBridge.Cache) {
        delegate = cache
        if (initialized.compareAndSet(false, true)) {
            runCatching { DexKitCacheBridge.init(this) }
        }
    }

    private fun requireDelegate(): DexKitCacheBridge.Cache =
        delegate ?: error("DelegatingDexKitCache is not bound")

    override fun clearAll() = requireDelegate().clearAll()
    override fun getString(key: String, default: String?): String? = requireDelegate().getString(key, default)
    override fun getAllKeys(): Collection<String> = requireDelegate().getAllKeys()
    override fun getStringList(key: String, default: List<String>?): List<String>? =
        requireDelegate().getStringList(key, default)
    override fun putString(key: String, value: String) = requireDelegate().putString(key, value)
    override fun putStringList(key: String, value: List<String>) = requireDelegate().putStringList(key, value)
    override fun remove(key: String) = requireDelegate().remove(key)
}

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
        runCatching {
            executor.execute {
                runCatching(task).onFailure { XposedBridge.log(it) }
            }
        }.onFailure { XposedBridge.log(it) }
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
        if (err is FingerprintNotApplicableException || err.cause is FingerprintNotApplicableException) return
        recordHookMiss("${method.className}->${method.name} (${err.javaClass.simpleName})")
        runCatching {
            app.morphe.extension.shared.Logger.printInfo {
                "hook skipped ${method.className}->${method.name}: " +
                    "${err.javaClass.simpleName}: ${err.message}"
            }
        }
    }

    private val resolvedClasses = ConcurrentHashMap<String, Class<*>>()
    private val resolvedMembers = ConcurrentHashMap<String, Member>()
    private val resolvedFields = ConcurrentHashMap<String, Field>()

    private fun resolveClassFast(name: String): Class<*> {
        when (name) {
            "boolean" -> return Boolean::class.javaPrimitiveType!!
            "byte" -> return Byte::class.javaPrimitiveType!!
            "short" -> return Short::class.javaPrimitiveType!!
            "char" -> return Char::class.javaPrimitiveType!!
            "int" -> return Int::class.javaPrimitiveType!!
            "long" -> return Long::class.javaPrimitiveType!!
            "float" -> return Float::class.javaPrimitiveType!!
            "double" -> return Double::class.javaPrimitiveType!!
            "void" -> return Void.TYPE
            "java.lang.String" -> return String::class.java
            "java.lang.Object" -> return Any::class.java
            "java.lang.Integer" -> return Int::class.javaObjectType
            "java.lang.Long" -> return Long::class.javaObjectType
            "java.lang.Boolean" -> return Boolean::class.javaObjectType
            "java.util.List" -> return List::class.java
            "java.util.Map" -> return Map::class.java
            "android.content.Context" -> return android.content.Context::class.java
            "android.view.View" -> return View::class.java
            "android.os.Bundle" -> return Bundle::class.java
        }
        resolvedClasses[name]?.let { return it }
        val loaded = if (name.endsWith("[]")) {
            XposedHelpers.findClass(name, classLoader)
        } else {
            runCatching { classLoader.loadClass(name) }.getOrElse {
                XposedHelpers.findClass(name, classLoader)
            }
        }
        resolvedClasses[name] = loaded
        return loaded
    }

    private fun DexMethod.resolveParamClasses(): Array<Class<*>> {
        val params = paramTypeNames
        if (params.isEmpty()) return EMPTY_PARAM_CLASSES
        return Array(params.size) { index -> resolveClassFast(params[index]) }
    }

    fun DexClass.toClass(): Class<*> = resolveClassFast(typeName)
    fun DexMethod.toMethod(): Method {
        val key = toString()
        (resolvedMembers[key] as? Method)?.let { return it }
        val startClass = resolveClassFast(className)
        var clz: Class<*>? = startClass
        val paramClasses = resolveParamClasses()
        while (clz != null) {
            try {
                val method = clz.getDeclaredMethod(name, *paramClasses).apply { isAccessible = true }
                resolvedMembers[key] = method
                return method
            } catch (_: NoSuchMethodException) {
                clz = clz.superclass
            }
        }
        try {
            // Fall back to public interface default/static methods inherited by startClass.
            val method = startClass.getMethod(name, *paramClasses).apply { isAccessible = true }
            resolvedMembers[key] = method
            return method
        } catch (_: NoSuchMethodException) {
            throw NoSuchMethodException("Method $this not found")
        }
    }

    fun DexMethod.toConstructor(): Constructor<*> {
        val key = toString()
        (resolvedMembers[key] as? Constructor<*>)?.let { return it }
        val clz = resolveClassFast(className)
        val paramClasses = resolveParamClasses()
        return try {
            clz.getDeclaredConstructor(*paramClasses).apply { isAccessible = true }
                .also { resolvedMembers[key] = it }
        } catch (_: NoSuchMethodException) {
            throw NoSuchMethodException("Constructor $this not found")
        }
    }

    fun DexMethod.toMember(): Member {
        val key = toString()
        resolvedMembers[key]?.let { return it }
        return when {
            isMethod -> toMethod()
            isConstructor -> toConstructor()
            else -> throw NotImplementedError()
        }
    }

    fun DexField.toField(): Field {
        val key = toString()
        resolvedFields[key]?.let { return it }
        val resolved = getFieldInstance(classLoader).apply { isAccessible = true }
        resolvedFields[key] = resolved
        return resolved
    }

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

    private val map = ConcurrentHashMap<String, String>().apply {
        pref.all.forEach { (k, v) ->
            if (v is String) put(k, v)
        }
    }

    @Volatile
    private var cleared = false
    private val dirtyPuts = ConcurrentHashMap<String, String>()
    private val dirtyRemovals = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    var dirty: Boolean = false
        private set

    override fun clearAll() {
        if (map.isNotEmpty() || dirtyPuts.isNotEmpty()) {
            map.clear()
            dirtyPuts.clear()
            dirtyRemovals.clear()
            cleared = true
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

    override fun getAllKeys(): Collection<String> = map.keys.toList()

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
            dirtyRemovals.remove(key)
            dirtyPuts[key] = value
            dirty = true
        }
    }

    override fun putStringList(key: String, value: List<String>) {
        val joined = value.joinToString("|")
        if (map.put(key, joined) != joined) {
            dirtyRemovals.remove(key)
            dirtyPuts[key] = joined
            dirty = true
        }
    }

    override fun remove(key: String) {
        if (map.remove(key) != null) {
            dirtyPuts.remove(key)
            if (!cleared) dirtyRemovals.add(key)
            dirty = true
        }
    }

    fun saveCache(): Boolean {
        if (!dirty) return false
        val edit = pref.edit()
        if (cleared) edit.clear()
        dirtyRemovals.forEach { edit.remove(it) }
        dirtyPuts.forEach { (k, v) -> edit.putString(k, v) }
        edit.apply()
        cleared = false
        dirtyPuts.clear()
        dirtyRemovals.clear()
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

internal fun buildCachedMissException(key: String, reason: String): FingerprintNotFoundException =
    if (reason.startsWith(NOT_APPLICABLE_PREFIX) || reason.startsWith("FingerprintNotApplicableException")) {
        FingerprintNotFoundException(key, cause = FingerprintNotApplicableException(reason))
    } else {
        FingerprintNotFoundException(key, detail = reason)
    }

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
    private val hookMisses = Collections.synchronizedSet(mutableSetOf<String>())
    private val degradedLayers = Collections.synchronizedSet(mutableSetOf<String>())
    private val hookFailures = mutableMapOf<String, String>()
    private val cacheHitCount = AtomicInteger(0)
    private val cacheMissCount = AtomicInteger(0)
    private val bridgeCreateCount = AtomicInteger(0)
    private var scanDurationMs: Long = 0L
    private var usedCacheOnRun: Boolean = false
    private var initializationProgress: InitializationProgress? = null

    private val bridgeTelemetryListener = object : DexKitCacheBridge.CacheBridgeListener() {
        override fun onQuerySuccess(info: DexKitCacheBridge.QuerySuccessEvent) {
            when (info.source) {
                DexKitCacheBridge.ResultSource.CACHE -> cacheHitCount.incrementAndGet()
                DexKitCacheBridge.ResultSource.QUERY -> cacheMissCount.incrementAndGet()
            }
        }

        override fun onQueryFailure(info: DexKitCacheBridge.QueryFailureEvent) {
            if (info.source == DexKitCacheBridge.ResultSource.QUERY) {
                cacheMissCount.incrementAndGet()
            }
        }

        override fun onBridgeCreated(appTag: String) {
            bridgeCreateCount.incrementAndGet()
        }
    }

    override fun recordHookMiss(label: String) {
        hookMisses.add(label)
    }

    // cache
    private val moduleRel = BuildConfig.COMMIT_HASH
    private val hostPackageInfo: PackageInfo by lazy(LazyThreadSafetyMode.NONE) {
        appContext.packageManager.getPackageInfo(
            appContext.packageName,
            PackageManager.PackageInfoFlags.of(0),
        )
    }
    private val currentCacheId: String by lazy(LazyThreadSafetyMode.NONE) {
        val packageInfo = hostPackageInfo
        val apkStamp = runCatching {
            val f = File(modulePath)
            "${f.lastModified()}_${f.length()}"
        }.getOrDefault("0")
        "${packageInfo.longVersionCode}-${packageInfo.lastUpdateTime}-${BuildConfig.VERSION_CODE}-${BuildConfig.PATCH_VERSION}-$moduleRel-$apkStamp"
    }
    private var cache = BinaryCacheStore(
        context = appContext,
        onCacheMiss = { DexKitNative.ensureLoaded() },
        onWriteError = { err ->
            XposedBridge.log("[ForkAlloy] BinaryCache save failed: ${err.javaClass.simpleName}: ${err.message}")
        },
    )
    private val resolvedDexCache = ConcurrentHashMap<String, Any>()
    private val dexSource: DexSource = dexSourceByPackage[lpparam.packageName] ?: DexSource.APK_PATH
    private val bridgeAppTag: String by lazy(LazyThreadSafetyMode.NONE) {
        when (dexSource) {
            DexSource.CLASS_LOADER -> lpparam.packageName
            DexSource.APK_PATH -> ""
            DexSource.APK_WITH_SPLITS ->
                if (lpparam.applicationInfo.splitSourceDirs.isNullOrEmpty()) "" else lpparam.packageName
        }
    }
    private val encodedBridgeAppTag: String by lazy(LazyThreadSafetyMode.NONE) {
        encodeCacheKeySegment(bridgeAppTag)
    }

    init {
        DelegatingDexKitCache.bind(cache)
    }

    private fun bindPersistedResourceFinder() {
        resourceMappings = CachingResourceFinder(
            initialLoader = { key ->
                val persisted = cache.getResourceId(key)
                if (persisted == 0 && !allowNegativeCache) null else persisted
            },
            onResolved = { key, id ->
                if (id != 0 || allowNegativeCache) cache.putResourceId(key, id)
            },
        ) { type, name ->
            appContext.resources.getIdentifier(name, type, lpparam.packageName)
        }
    }

    private fun openDexKit() = when (dexSource) {
        DexSource.CLASS_LOADER -> DexKitCacheBridge.create(bridgeAppTag, classLoader)
        DexSource.APK_PATH -> DexKitCacheBridge.create(bridgeAppTag, lpparam.applicationInfo.sourceDir)
        DexSource.APK_WITH_SPLITS ->
            if (bridgeAppTag.isEmpty()) {
                DexKitCacheBridge.create(bridgeAppTag, lpparam.applicationInfo.sourceDir)
            } else {
                // The default class loader already holds base.apk + installed (non-isolated) splits.
                DexKitCacheBridge.create(bridgeAppTag, classLoader)
            }
    }

    private var dexkitBridge: DexKitCacheBridge.RecyclableBridge? = null
    private val dexkit: DexKitCacheBridge.RecyclableBridge
        get() {
            DexKitNative.ensureLoaded()
            return dexkitBridge ?: openDexKit().also { dexkitBridge = it }
        }

    fun applyPatches(patches: Array<Patch>, isPatchedProbe: (() -> Boolean)? = null) {
        this.patches = patches
        if (dexSource == DexSource.CLASS_LOADER) {
            loadCacheIfValid()
            cacheChecked = true
            bindPersistedResourceFinder()
            if (isPatchedProbe != null && checkIsPatched(isPatchedProbe)) {
                return
            }
            dexGate = KatanaDexGate(this).also { it.start() }
            return
        }
        DexKitCacheBridge.idleTimeoutMillis = EXTENDED_IDLE_TIMEOUT_MS
        DexKitCacheBridge.addListener(bridgeTelemetryListener)
        val t = measureTimeMillis {
            try {
                loadCacheIfValid()
                bindPersistedResourceFinder()
                if (isPatchedProbe != null && checkIsPatched(isPatchedProbe)) {
                    return
                }
                executePatches()
            } finally {
                DexKitCacheBridge.removeListener(bridgeTelemetryListener)
                DexKitCacheBridge.idleTimeoutMillis = DEFAULT_IDLE_TIMEOUT_MS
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
        scanDurationMs = t
        finalizePatching()
        logDebugInfo()
        Logger.printDebug { "${lpparam.packageName} handleLoadPackage: ${t}ms" }
    }

    private fun checkIsPatched(probe: () -> Boolean): Boolean {
        val patched = if (usedCacheOnRun && cache.isPatchedChecked) {
            cache.isPatched
        } else {
            probe().also { cache.setPatched(it) }
        }
        if (patched) {
            if (!DEBUG) cache.saveAsync(DiagnosticsWriter::submit)
            UserNotice.show("ForkAlloy module does not work with patched app")
        }
        return patched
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
        DexKitCacheBridge.idleTimeoutMillis = EXTENDED_IDLE_TIMEOUT_MS
        DexKitCacheBridge.addListener(bridgeTelemetryListener)
        var done = false
        try {
            failedPatches.clear()
            skippedPatches.clear()
            hookFailures.clear()
            val t = measureTimeMillis { executePatches() }
            scanDurationMs += t
            Logger.printDebug {
                "${lpparam.packageName} attempt: ${t}ms applied=${appliedPatches.size}/$enabledPatchCount"
            }
            done = outstandingPatchCount <= 0 && failedPatches.isEmpty()
            if (done || finalAttempt) {
                finalizePatching()
                logDebugInfo()
            }
            return done
        } finally {
            DexKitCacheBridge.removeListener(bridgeTelemetryListener)
            DexKitCacheBridge.idleTimeoutMillis = DEFAULT_IDLE_TIMEOUT_MS
            dexkitBridge?.let { bridge ->
                dexkitBridge = null
                DiagnosticsWriter.submit {
                    runCatching { bridge.close() }
                    FingerprintQueryCache.shared.clearClosedBridges()
                }
            } ?: FingerprintQueryCache.shared.clearClosedBridges()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadCacheIfValid() {
        val id = currentCacheId
        val isCached = !DEBUG && cache.load(id)
        usedCacheOnRun = isCached
        if (!isCached) {
            resolvedDexCache.clear()
            DiagnosticsWriter.submit { BinaryCacheStore.deleteLegacyXml(appContext) }
            val processName = runCatching { Application.getProcessName() }.getOrNull()
            if (lpparam.packageName == "com.google.android.youtube" && processName == lpparam.packageName) {
                initializationProgress = runCatching {
                    InitializationProgress.start(appContext, enabledPatchCount)
                }.onFailure { XposedBridge.log(it) }.getOrNull()
            }
            if (initializationProgress == null) {
                UserNotice.show("ForkAlloy is initializing, please wait...")
            }
        }
        Logger.printInfo { "cache ID : $id" }
        Logger.printInfo { "Using cached keys: $isCached" }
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
                hookFailures[patchLabel(hook)] = "${err.javaClass.simpleName}: ${err.message}"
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
        if (!DEBUG) {
            cache.saveAsync(DiagnosticsWriter::submit)
        }
        writeDiagnostics()
        val success = failedPatches.isEmpty()
        if (!success) {
            XposedBridge.log("${lpparam.applicationInfo.packageName} version: ${getAppVersion()}")
            UserNotice.show("Error while apply following patches:\n${failedPatches.joinToString { patchLabel(it) }}")
        }
    }

    /**
     * Drops a plain-text report and structured JSON diagnostics in the target app's files directory
     * so the module can be audited without logcat.
     *
     * Paths: /data/data/<target>/files/forkalloy-report.txt & forkalloy-diagnostics.json
     */
    private fun writeDiagnostics() {
        val targetPackage = lpparam.applicationInfo.packageName
        val targetVersion = getAppVersion()
        val processName = runCatching { Application.getProcessName() }.getOrNull() ?: targetPackage
        val patchList = patches
        val appliedSnapshot = HashSet(appliedPatches)
        val failedSnapshot = HashSet(failedPatches)
        val skippedSnapshot = HashSet(skippedPatches)
        val failuresSnapshot = HashMap(hookFailures)
        val missesSnapshot = synchronized(hookMisses) { ArrayList(hookMisses) }
        val degradedSnapshot = synchronized(degradedLayers) { ArrayList(degradedLayers) }
        val durationSnapshot = scanDurationMs
        val cachedRunSnapshot = usedCacheOnRun
        val cacheHitsSnapshot = cacheHitCount.get()
        val cacheMissesSnapshot = cacheMissCount.get()
        val bridgesSnapshot = bridgeCreateCount.get()
        val ctx = appContext
        DiagnosticsWriter.submit {
            val applied = patchList.filter { it in appliedSnapshot }
            val enabledCount = patchList.size - skippedSnapshot.size
            val sortedFailures = if (failuresSnapshot.isEmpty()) null else failuresSnapshot.toSortedMap()
            if (missesSnapshot.size > 1) missesSnapshot.sort()
            if (degradedSnapshot.size > 1) degradedSnapshot.sort()
            val text = buildString(1024) {
                append("ForkAlloy ").append(BuildConfig.VERSION_NAME)
                    .append(" (").append(BuildConfig.COMMIT_HASH).append(")\n")
                append("target : ").append(targetPackage).append(' ').append(targetVersion)
                    .append(" [").append(processName).append("]\n")
                append("timing : ").append(durationSnapshot).append("ms (")
                    .append(if (cachedRunSnapshot) "warm cache" else "cold scan")
                    .append(", hits=").append(cacheHitsSnapshot)
                    .append(", misses=").append(cacheMissesSnapshot)
                    .append(", bridges=").append(bridgesSnapshot).append(")\n")
                append('\n')
                append("applied: ").append(applied.size)
                    .append(" / ").append(enabledCount).append(" enabled")
                    .append(" / ").append(patchList.size).append(" total\n")
                applied.forEach { append("  ok       ").append(patchLabel(it)).append('\n') }
                patchList.filter { it in failedSnapshot }.forEach { append("  FAILED   ").append(patchLabel(it)).append('\n') }
                if (skippedSnapshot.isNotEmpty()) {
                    append('\n')
                    append("switched off in ForkAlloy, so not applied (").append(skippedSnapshot.size).append("):\n")
                    patchList.filter { it in skippedSnapshot }.forEach {
                        append("  off      ").append(patchLabel(it)).append('\n')
                    }
                }
                if (sortedFailures != null) {
                    append('\n')
                    append("why each patch aborted:\n")
                    sortedFailures.forEach { (name, why) ->
                        append("  ").append(name).append(" -> ").append(why).append('\n')
                    }
                }
                if (degradedSnapshot.isNotEmpty()) {
                    append('\n')
                    append("degraded optional layers:\n")
                    degradedSnapshot.forEach { append("  - ").append(it).append('\n') }
                }
                append('\n')
                append("hook misses on this build:\n")
                if (missesSnapshot.isEmpty()) append("  none\n")
                else missesSnapshot.forEach { append("  - ").append(it).append('\n') }
                append('\n')
                append("module messages: ").append(UserNotice.summary()).append('\n')
            }
            val json = JSONObject().apply {
                put("moduleVersion", BuildConfig.VERSION_NAME)
                put("moduleCommit", BuildConfig.COMMIT_HASH)
                put("packageName", targetPackage)
                put("targetVersion", targetVersion)
                put("processName", processName)
                put("scanDurationMs", durationSnapshot)
                put("warmCache", cachedRunSnapshot)
                put("cacheHits", cacheHitsSnapshot)
                put("cacheMisses", cacheMissesSnapshot)
                put("bridgeCreations", bridgesSnapshot)
                put("appliedCount", applied.size)
                put("enabledCount", enabledCount)
                put("totalCount", patchList.size)
                put("failedPatches", JSONObject().apply {
                    sortedFailures?.forEach { (k, v) -> put(k, v) }
                })
                put("degradedLayers", JSONArray(degradedSnapshot))
                put("hookMisses", JSONArray(missesSnapshot))
                put("timestampMs", System.currentTimeMillis())
            }.toString(2)
            val filesDir = ctx.filesDir
            filesDir.mkdirs()
            writeTextAtomically(File(filesDir, "forkalloy-report.txt"), text)
            writeTextAtomically(File(filesDir, "forkalloy-diagnostics.json"), json)
        }
    }

    private fun writeTextAtomically(target: File, content: String) {
        val temp = File(target.parentFile, "${target.name}.${System.nanoTime()}.tmp")
        runCatching {
            temp.writeText(content)
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        }.onFailure {
            runCatching { temp.delete() }
            target.writeText(content)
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
        val versionCode = packageInfo.longVersionCode
        return "$versionName ($versionCode)"
    }

    @SuppressLint("DuplicateCreateDexKit")
    internal fun loadAsyncDexValue(
        key: String,
        parse: (String) -> Boolean,
        query: (DexKitBridge) -> String,
    ) {
        val fullKey = "$key@$currentCacheId"
        val asyncPrefs = appContext.getSharedPreferences("xpmorphe_async", MODE_PRIVATE)
        asyncPrefs.getString(fullKey, null)?.let { cached ->
            if (parse(cached)) return
        }
        val sourceDir = lpparam.applicationInfo.sourceDir
        DiagnosticsWriter.submit {
            runCatching {
                DexKitNative.ensureLoaded()
                val computed = DexKitBridge.create(sourceDir).use(query)
                if (parse(computed)) {
                    asyncPrefs.edit().apply {
                        asyncPrefs.all.keys.filter { it.startsWith("$key@") && it != fullKey }
                            .forEach { remove(it) }
                        putString(fullKey, computed)
                    }.apply()
                }
            }.onFailure { err ->
                Logger.printInfo { "Async DexKit query $key failed: ${err.javaClass.simpleName}: ${err.message}" }
            }
        }
    }

    private fun patchLabel(hook: Patch): String =
        hook.name.ifBlank { hook.javaClass.enclosingClass?.simpleName ?: "<unnamed>" }

    fun dependsOn(vararg patches: Patch) {
        patches.forEach { hook ->
            if (appliedPatches.contains(hook)) return@forEach
            val label = patchLabel(hook)
            runCatching { runPatch(hook) }.onFailure { err ->
                // Keep the message: it is the only trace of why a patch body aborted on a
                // device where logcat is unusable.
                hookFailures[label] = "${err.javaClass.simpleName}: ${err.message}"
                throw DependedHookFailedException(label, err)
            }.onSuccess {
                appliedPatches.add(hook)
            }
        }
    }

    val KProperty0<FindMethodFunc>.dexMethod
        get() = getDexMethod(cacheKey(), this.get())

    val KProperty0<FindMethodFunc>.method
        get() = dexMethod.toMethod()

    @get:JvmName("getFingerprintPropertyMethod")
    val KProperty0<Fingerprint>.method: Method
        get() {
            val fingerprint = get()
            return getDexMethod(cacheKey()) { fingerprint() }.toMethod()
        }

    val KProperty0<FindMethodFunc>.constructor
        get() = dexMethod.toConstructor()

    val KProperty0<FindMethodFunc>.member
        get() = dexMethod.toMember()

    val KProperty0<FindMethodFunc>.memberOrNull
        get() = runCatching { this.member }.onFailure { logResolveMiss(this, it) }.getOrNull()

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

    private fun logResolveMiss(prop: KProperty0<*>, err: Throwable) {
        logResolveMissKey(prop.name, err)
    }

    private fun logResolveMissKey(label: String, err: Throwable) {
        if (err is FingerprintNotApplicableException || err.cause is FingerprintNotApplicableException) return
        hookMisses.add("$label (${err.javaClass.simpleName})")
        Logger.printInfo {
            "fingerprint skipped $label: ${err.javaClass.simpleName}: ${err.message}"
        }
    }

    /**
     * Applies a layer that is allowed to be missing, and returns whether it landed.
     */
    fun layer(label: String, block: () -> Unit): Boolean =
        runCatching(block)
            .onFailure { err ->
                degradedLayers.add("$label (${err.javaClass.simpleName})")
                Logger.printInfo {
                    "[$label] layer unavailable: ${err.javaClass.simpleName}: ${err.message}"
                }
            }
            .isSuccess

    /**
     * A list fingerprint that fails to resolve yields an empty list instead of throwing.
     */
    val KProperty0<FindMethodListFunc>.dexMethodList
        get() = runCatching { getDexMethods(cacheKey(), this.get()) }
            .onFailure { logResolveMiss(this, it) }
            .getOrDefault(emptyList())

    val KProperty0<FindFieldFunc>.dexField
        get() = getDexField(cacheKey(), this.get())

    val KProperty0<FindFieldFunc>.field
        get() = dexField.toField()

    val KProperty0<FindFieldFunc>.fieldOrNull: Field?
        get() = runCatching { field }.onFailure { logResolveMiss(this, it) }.getOrNull()

    val KProperty0<FindFieldListFunc>.fieldList: List<Field>
        get() = getDexFields(cacheKey(), this.get()).map { it.toField() }

    val KProperty0<FindFieldFunc>.declaredClass
        get() = classLoader.loadClass(dexField.declaredClassName)

    val KProperty0<FindFieldFunc>.type
        get() = classLoader.loadClass(dexField.className)

    val KProperty0<FindClassFunc>.dexClass
        get() = getDexClass(cacheKey(), this.get())

    val KProperty0<FindClassFunc>.clazz
        get() = dexClass.toClass()

    // Fingerprint object extensions

    private val Fingerprint.cacheKey
        get() = this::class.java.name

    fun Fingerprint.hookMethod(block: HookDsl<IHookCallback>.() -> Unit) {
        runCatching { getDexMethod(cacheKey) { this@hookMethod.run() } }
            .onFailure { logResolveMissKey(this@hookMethod::class.simpleName ?: cacheKey, it) }
            .onSuccess { dm -> runCatching { dm.hookMethod(block) }.onFailure { logHookMiss(this@PatchExecutor, dm, it) } }
    }

    fun Fingerprint.hookMethod(callback: XC_MethodHook) {
        runCatching { getDexMethod(cacheKey) { this@hookMethod.run() } }
            .onFailure { logResolveMissKey(this@hookMethod::class.simpleName ?: cacheKey, it) }
            .onSuccess { dm -> runCatching { dm.hookMethod(callback) }.onFailure { logHookMiss(this@PatchExecutor, dm, it) } }
    }

    val Fingerprint.dexMethod get() = getDexMethod(cacheKey) { this@dexMethod.run() }

    val Fingerprint.member get() = dexMethod.toMember()

    val Fingerprint.memberOrNull get() = runCatching { this.member }.onFailure {
        logResolveMissKey(this@memberOrNull::class.simpleName ?: cacheKey, it)
    }.getOrNull()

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
            } catch (e: FingerprintNotApplicableException) {
                Logger.printDebug { "$key not applicable: ${e.message}" }
                onError(e)
                null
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
        crossinline onError: (Throwable) -> Unit = {},
        crossinline serializer: (T) -> String
    ): DexKitBridge.() -> List<T> {
        return {
            try {
                funcFunc().also {
                    Logger.printInfo { "$key Matches: ${it.joinToString { serializer(it) }}" }
                }
            } catch (e: FingerprintNotApplicableException) {
                Logger.printDebug { "$key not applicable: ${e.message}" }
                emptyList()
            } catch (e: Exception) {
                Logger.printInfo({ "Fingerprint $key Not Found" }, e)
                onError(e)
                emptyList()
            }
        }
    }

    private val allowNegativeCache: Boolean
        get() = dexSource != DexSource.CLASS_LOADER

    private fun isDeterministicMiss(failure: Throwable?): Boolean =
        failure == null ||
            failure is NoResultException ||
            failure is NonUniqueResultException ||
            failure is NoSuchElementException ||
            failure is FingerprintNotApplicableException ||
            failure.cause is FingerprintNotApplicableException

    private fun cachedMissReason(kind: String, key: String): String? =
        if (allowNegativeCache) cache.peekString("miss:$kind:$key") else null

    private fun recordMiss(kind: String, key: String, failure: Throwable?) {
        if (!allowNegativeCache || !isDeterministicMiss(failure)) return
        val effective = if (failure?.cause is FingerprintNotApplicableException) failure.cause else failure
        val reason = when (effective) {
            null -> "No result"
            is FingerprintNotApplicableException -> "$NOT_APPLICABLE_PREFIX${effective.message.orEmpty()}"
            else -> "${effective.javaClass.simpleName}: ${effective.message}"
        }
        cache.putString("miss:$kind:$key", reason)
    }

    private fun isSentinelValue(raw: String): Boolean =
        raw == CACHE_NO_RESULT || raw == CACHE_NON_UNIQUE

    private inline fun getDexClass(
        key: String, crossinline findFunc: DexKitBridge.() -> ClassData
    ): DexClass {
        val memKey = "c:$key"
        (resolvedDexCache[memKey] as? DexClass)?.let { return it }
        cachedMissReason("c", key)?.let { throw buildCachedMissException(key, it) }
        val raw = cache.peekString(dexKitUserCacheKey(encodedBridgeAppTag, 'c', 's', key))
        if (raw != null && !isSentinelValue(raw)) {
            runCatching { DexClass.deserialize(raw) }.getOrNull()?.let { cls ->
                cacheHitCount.incrementAndGet()
                resolvedDexCache[memKey] = cls
                return cls
            }
        }
        var failure: Throwable? = null
        return dexkit.getClassDirectOrNull(key, wrapFind(key, findFunc, { failure = it }) { it.descriptor })
            ?.also { resolvedDexCache[memKey] = it }
            ?: run {
                recordMiss("c", key, failure)
                throw FingerprintNotFoundException(key, failure)
            }
    }

    private inline fun getDexMethod(
        key: String, crossinline findFunc: DexKitBridge.() -> MethodData
    ): DexMethod {
        val memKey = "m:$key"
        (resolvedDexCache[memKey] as? DexMethod)?.let { return it }
        cachedMissReason("m", key)?.let { throw buildCachedMissException(key, it) }
        val raw = cache.peekString(dexKitUserCacheKey(encodedBridgeAppTag, 'm', 's', key))
        if (raw != null && !isSentinelValue(raw)) {
            runCatching { DexMethod.deserialize(raw) }.getOrNull()?.let { method ->
                cacheHitCount.incrementAndGet()
                resolvedDexCache[memKey] = method
                return method
            }
        }
        var failure: Throwable? = null
        return dexkit.getMethodDirectOrNull(key, wrapFind(key, findFunc, { failure = it }) { it.descriptor })
            ?.also { resolvedDexCache[memKey] = it }
            ?: run {
                recordMiss("m", key, failure)
                throw FingerprintNotFoundException(key, failure)
            }
    }

    private inline fun getDexField(
        key: String, crossinline findFunc: DexKitBridge.() -> FieldData
    ): DexField {
        val memKey = "f:$key"
        (resolvedDexCache[memKey] as? DexField)?.let { return it }
        cachedMissReason("f", key)?.let { throw buildCachedMissException(key, it) }
        val raw = cache.peekString(dexKitUserCacheKey(encodedBridgeAppTag, 'f', 's', key))
        if (raw != null && !isSentinelValue(raw)) {
            runCatching { DexField.deserialize(raw) }.getOrNull()?.let { field ->
                cacheHitCount.incrementAndGet()
                resolvedDexCache[memKey] = field
                return field
            }
        }
        var failure: Throwable? = null
        return dexkit.getFieldDirectOrNull(key, wrapFind(key, findFunc, { failure = it }) { it.descriptor })
            ?.also { resolvedDexCache[memKey] = it }
            ?: run {
                recordMiss("f", key, failure)
                throw FingerprintNotFoundException(key, failure)
            }
    }

    @Suppress("UNCHECKED_CAST")
    private inline fun getDexMethods(
        key: String, crossinline findFunc: DexKitBridge.() -> List<MethodData>
    ): List<DexMethod> {
        val memKey = "ml:$key"
        (resolvedDexCache[memKey] as? List<DexMethod>)?.let { return it }
        val cacheKey = dexKitUserCacheKey(encodedBridgeAppTag, 'm', 'l', key)
        val raw = cache.peekString(cacheKey)
        if (raw != null && (allowNegativeCache || raw.isNotBlank())) {
            runCatching {
                if (raw.isBlank()) emptyList() else raw.split('|').map(DexMethod::deserialize)
            }.getOrNull()?.let { list ->
                cacheHitCount.incrementAndGet()
                resolvedDexCache[memKey] = list
                return list
            }
        }
        var error: Throwable? = null
        val list = dexkit.getMethodsDirectOrEmpty(
            key, wrapFindList(key, findFunc, { error = it }) { it.descriptor }
        )
        error?.let { logResolveMissKey(key.substringAfter('#'), it) }
        if (allowNegativeCache && (error == null || isDeterministicMiss(error))) {
            resolvedDexCache[memKey] = list
        } else if (list.isNotEmpty()) {
            resolvedDexCache[memKey] = list
        } else if (!allowNegativeCache || (error != null && !isDeterministicMiss(error))) {
            // Avoid leaving DexKit's cached empty list behind on deferred ClassLoader retries
            // or transient non-deterministic errors.
            cache.remove(cacheKey)
        }
        return list
    }

    @Suppress("UNCHECKED_CAST")
    private inline fun getDexFields(
        key: String, crossinline findFunc: DexKitBridge.() -> List<FieldData>
    ): List<DexField> {
        val memKey = "fl:$key"
        (resolvedDexCache[memKey] as? List<DexField>)?.let { return it }
        val raw = cache.peekString(dexKitUserCacheKey(encodedBridgeAppTag, 'f', 'l', key))
        if (!raw.isNullOrBlank()) {
            runCatching {
                raw.split('|').map(DexField::deserialize)
            }.getOrNull()?.let { list ->
                cacheHitCount.incrementAndGet()
                resolvedDexCache[memKey] = list
                return list
            }
        }
        var error: Throwable? = null
        val list = dexkit.getFieldsDirect(
            key, wrapFindList(key, findFunc, { error = it }) { it.descriptor }
        )
        error?.let { logResolveMissKey(key.substringAfter('#'), it) }
        if (allowNegativeCache && (error == null || isDeterministicMiss(error))) {
            resolvedDexCache[memKey] = list
        } else if (list.isNotEmpty()) {
            resolvedDexCache[memKey] = list
        }
        return list
    }
}

val ExtensionResourceHook = patch(name = "<ExtensionResourceHook>") {
    // Injected resources keep the module package even when accessed via the host context.
    ResourceUtils.fallbackPackageName = BuildConfig.APPLICATION_ID
    appContext.addModuleAssets()
    // Morphe creates a separate configuration context for an explicit language.
    Utils.getContext().takeIf { it !== appContext }?.addModuleAssets()

    // Chromium's first WebView construction resets AssetManager paths. Hook WebView
    // lazily and unhook once instead of paying Chromium's cold-start memory/CPU cost eagerly.
    val webViewResynced = AtomicBoolean(false)
    val webViewHooks = Collections.synchronizedList(mutableListOf<XC_MethodHook.Unhook>())
    runCatching {
        WebView::class.java.declaredConstructors.forEach { ctor ->
            webViewHooks += XposedBridge.hookMethod(ctor, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!webViewResynced.compareAndSet(false, true)) return
                    runCatching {
                        appContext.addModuleAssets(force = true)
                        Utils.getContext()?.takeIf { it !== appContext }?.addModuleAssets(force = true)
                        (param.thisObject as? View)?.context?.addModuleAssets(force = true)
                    }
                    synchronized(webViewHooks) {
                        webViewHooks.forEach { runCatching { it.unhook() } }
                        webViewHooks.clear()
                    }
                }
            })
        }
    }.onFailure { XposedBridge.log(it) }

    appContext.callMethod(
        "registerActivityLifecycleCallbacks", object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, bundle: Bundle?) {
                Logger.printDebug { "onActivityCreated $activity" }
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
