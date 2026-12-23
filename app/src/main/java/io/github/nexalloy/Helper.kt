package io.github.nexalloy

import android.content.Context
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import app.morphe.extension.shared.Logger
import app.morphe.extension.shared.Utils
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import io.github.libxposed.api.XposedInterface.PRIORITY_DEFAULT
import java.io.File
import java.lang.Enum.valueOf as javaEnumValueOf
import java.lang.ref.WeakReference
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Member
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

typealias IScopedHookCallback = ScopedHookParam.(MethodHookParam) -> Unit
typealias IHookCallback = (MethodHookParam) -> Unit

fun <T> Array<T>.atLast(index: Int) = this[this.size - index]

private val proxyRef = WeakHashMap<Any, Any>()

/*
 * Bind a proxy to the implement's lifecycle via WeakHashMap.
 *
 *
 * Do not hold a strong reference to `impl` inside the proxy!
 * It will create a strong-reference loop and cause memory leaks.
 *
 * See Implementation note https://docs.oracle.com/en/java/javase/11/docs/api/java.base/java/util/WeakHashMap.html
 * */
internal fun <TImpl> TImpl.bindProxy(proxy: Any) {
    synchronized(proxyRef) {
        proxyRef[this] = proxy
    }
}

/*
 * Creates a GC-safe proxy bound to the implement's lifecycle via WeakHashMap.
 *
 * WARN: Capturing the host instance directly in the closure will create a strong-reference loop and cause memory leaks.
 * */
internal inline fun <reified TProxy : Any, TImpl> TImpl.createProxy(crossinline createProxy: (impl: WeakReference<TImpl>) -> TProxy): TProxy {
    val hostRef = WeakReference(this)
    val proxy = createProxy(hostRef)
    this.bindProxy(proxy)
    return proxy
}

class HookDsl<TCallback>(emptyCallback: TCallback) {
    var priority: Int = PRIORITY_DEFAULT
    var before: TCallback = emptyCallback
    var after: TCallback = emptyCallback
    @PublishedApi
    internal var hasBefore: Boolean = false
    @PublishedApi
    internal var hasAfter: Boolean = false

    fun before(f: TCallback) {
        this.before = f
        this.hasBefore = true
    }

    fun after(f: TCallback) {
        this.after = f
        this.hasAfter = true
    }
}

fun Member.hookMethod(cb: XC_MethodHook) {
    XposedBridge.hookMethod(this, cb)
}

inline fun Member.hookMethod(
    crossinline block: HookDsl<IHookCallback>.() -> Unit
) {
    val builder = HookDsl<IHookCallback> {}.apply(block)
    hookMethodInternal(
        before = if (builder.hasBefore) builder.before else null,
        after = if (builder.hasAfter) builder.after else null,
        priority = builder.priority,
    )
}

fun Member.hookMethodInternal(
    before: IHookCallback?, after: IHookCallback?, priority: Int
) {
    if (before == null && after == null) return
    val target = this
    XposedBridge.hookMethod(target, object : XC_MethodHook(priority) {
        override fun beforeHookedMethod(param: MethodHookParam) {
            if (before == null) return
            try {
                before.invoke(param)
            } catch (t: Throwable) {
                XposedBridge.log("[ForkAlloy] before hook error in ${target.declaringClass.name}->${target.name}: ${t.javaClass.simpleName}: ${t.message}")
                XposedBridge.log(t)
            }
        }

        override fun afterHookedMethod(param: MethodHookParam) {
            if (after == null) return
            try {
                after.invoke(param)
            } catch (t: Throwable) {
                XposedBridge.log("[ForkAlloy] after hook error in ${target.declaringClass.name}->${target.name}: ${t.javaClass.simpleName}: ${t.message}")
                XposedBridge.log(t)
            }
        }
    })
}

data class ScopedHookParam(
    val outerParam: MethodHookParam,
    val innerDepth: Int
)

fun scopedHook(vararg pairs: Pair<Member, HookDsl<IScopedHookCallback>.() -> Unit>): ScopedHook {
    val hook = ScopedHook()
    pairs.forEach { (member, block) ->
        val builder = HookDsl<IScopedHookCallback> {}.apply(block)
        hook.hookInnerMethodInternal(
            member,
            if (builder.hasBefore) builder.before else null,
            if (builder.hasAfter) builder.after else null,
        )
    }
    return hook
}

inline fun scopedHook(
    hookMethod: Member, crossinline f: HookDsl<IScopedHookCallback>.() -> Unit
): ScopedHook {
    val hook = ScopedHook()
    val builder = HookDsl<IScopedHookCallback> {}.apply(f)
    hook.hookInnerMethodInternal(
        hookMethod,
        if (builder.hasBefore) builder.before else null,
        if (builder.hasAfter) builder.after else null,
    )
    return hook
}

internal interface ScopedFrameSource {
    fun currentFrame(): ScopedFrame?
}

internal class ScopedFrame(
    val outerParam: MethodHookParam,
    val parent: ScopedFrame?,
    val enteredDispatchers: Array<ScopedMemberDispatcher> = emptyArray(),
) {
    var innerDepth: Int = 0
}

internal class ScopedInnerBinding(
    val frameSource: ScopedFrameSource,
    val before: IScopedHookCallback?,
    val after: IScopedHookCallback?,
)

/**
 * Multiplexes all [ScopedHook] inner hooks targeting the same [Member] onto a single
 * `XposedBridge.hookMethod` trampoline and skips ThreadLocal lookups whenever no enclosing
 * outer scope is active on any thread (`activeScopes == 0`).
 */
internal class ScopedMemberDispatcher(
    private val registerWithXposed: (ScopedMemberDispatcher) -> Unit,
    private val onError: (Throwable) -> Unit = { XposedBridge.log(it) },
) {
    val activeScopes = AtomicInteger(0)

    @Volatile
    private var bindings: Array<ScopedInnerBinding> = emptyArray()
    private var installed = false

    fun addBinding(binding: ScopedInnerBinding) {
        val shouldInstall = synchronized(this) {
            val current = bindings
            val next = Array(current.size + 1) { idx ->
                if (idx < current.size) current[idx] else binding
            }
            bindings = next
            if (!installed) {
                installed = true
                true
            } else {
                false
            }
        }
        if (shouldInstall) {
            try {
                registerWithXposed(this)
            } catch (t: Throwable) {
                synchronized(this) { installed = false }
                throw t
            }
        }
    }

    internal fun dispatchBefore(param: MethodHookParam) {
        if (activeScopes.get() <= 0) return
        val snapshot = bindings
        for (i in snapshot.indices) {
            val binding = snapshot[i]
            val frame = binding.frameSource.currentFrame() ?: continue
            val depth = frame.innerDepth
            frame.innerDepth = depth + 1
            val before = binding.before ?: continue
            runCatching {
                before.invoke(ScopedHookParam(frame.outerParam, depth), param)
            }.onFailure(onError)
        }
    }

    internal fun dispatchAfter(param: MethodHookParam) {
        if (activeScopes.get() <= 0) return
        val snapshot = bindings
        for (i in snapshot.indices.reversed()) {
            val binding = snapshot[i]
            val frame = binding.frameSource.currentFrame() ?: continue
            val depth = (frame.innerDepth - 1).coerceAtLeast(0)
            frame.innerDepth = depth
            val after = binding.after ?: continue
            runCatching {
                after.invoke(ScopedHookParam(frame.outerParam, depth), param)
            }.onFailure(onError)
        }
    }

    internal val hookCallback: XC_MethodHook by lazy(LazyThreadSafetyMode.NONE) {
        object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) = dispatchBefore(param)
            override fun afterHookedMethod(param: MethodHookParam) = dispatchAfter(param)
        }
    }
}

private val scopedMemberDispatchers = ConcurrentHashMap<Member, ScopedMemberDispatcher>()

internal fun scopedMemberDispatcherFor(member: Member): ScopedMemberDispatcher =
    scopedMemberDispatchers.computeIfAbsent(member) { target ->
        ScopedMemberDispatcher(
            registerWithXposed = { d -> XposedBridge.hookMethod(target, d.hookCallback) },
            onError = { t ->
                XposedBridge.log(
                    "[ForkAlloy] scoped hook error in ${target.declaringClass.name}->${target.name}: " +
                        "${t.javaClass.simpleName}: ${t.message}",
                )
                XposedBridge.log(t)
            },
        )
    }

internal class ScopedScopeTracker : ScopedFrameSource {
    private val threadFrame = ThreadLocal<ScopedFrame>()

    @Volatile
    private var dispatchers: Array<ScopedMemberDispatcher> = emptyArray()

    override fun currentFrame(): ScopedFrame? = threadFrame.get()

    fun registerInnerBinding(
        dispatcher: ScopedMemberDispatcher,
        before: IScopedHookCallback?,
        after: IScopedHookCallback?,
    ) {
        synchronized(this) {
            if (dispatchers.none { it === dispatcher }) {
                val current = dispatchers
                dispatchers = Array(current.size + 1) { idx ->
                    if (idx < current.size) current[idx] else dispatcher
                }
            }
        }
        dispatcher.addBinding(ScopedInnerBinding(this, before, after))
    }

    fun enterOuter(param: MethodHookParam) {
        val prev = threadFrame.get()
        val activeDispatchers = dispatchers
        threadFrame.set(ScopedFrame(param, prev, activeDispatchers))
        for (i in activeDispatchers.indices) {
            activeDispatchers[i].activeScopes.incrementAndGet()
        }
    }

    fun exitOuter() {
        val current = threadFrame.get() ?: return
        val parent = current.parent
        if (parent != null) {
            threadFrame.set(parent)
        } else {
            threadFrame.remove()
        }
        val activeDispatchers = current.enteredDispatchers
        for (i in activeDispatchers.indices) {
            activeDispatchers[i].activeScopes.decrementAndGet()
        }
    }
}

class ScopedHook : XC_MethodHook() {
    private val tracker = ScopedScopeTracker()

    @PublishedApi
    internal fun hookInnerMethodInternal(
        hookMethod: Member,
        before: IScopedHookCallback?,
        after: IScopedHookCallback?,
    ) {
        val dispatcher = scopedMemberDispatcherFor(hookMethod)
        tracker.registerInnerBinding(dispatcher, before, after)
    }

    inline fun hookInnerMethod(
        hookMethod: Member,
        crossinline before: IScopedHookCallback,
        crossinline after: IScopedHookCallback
    ) {
        hookInnerMethodInternal(hookMethod, { param -> before(this, param) }, { param -> after(this, param) })
    }

    internal fun enterScope(param: MethodHookParam) = tracker.enterOuter(param)

    internal fun exitScope() = tracker.exitOuter()

    override fun beforeHookedMethod(param: MethodHookParam) = tracker.enterOuter(param)

    override fun afterHookedMethod(param: MethodHookParam) = tracker.exitOuter()
}

lateinit var modulePath: String

private val moduleApkFile: File by lazy(LazyThreadSafetyMode.PUBLICATION) { File(modulePath) }

private val resourceLoader by lazy {
    val fileDescriptor = ParcelFileDescriptor.open(
        moduleApkFile, ParcelFileDescriptor.MODE_READ_ONLY
    )
    val provider = ResourcesProvider.loadFromApk(fileDescriptor)
    val loader = ResourcesLoader()
    loader.addProvider(provider)
    return@lazy loader
}

private val loadedResources = WeakHashMap<android.content.res.Resources, Boolean>()

fun Context.addModuleAssets(force: Boolean = false) {
    val res = resources
    if (!force && synchronized(loadedResources) { loadedResources.containsKey(res) }) {
        return
    }
    if (!moduleApkFile.exists()) {
        UserNotice.show("ForkAlloy has been updated")
        Utils.restartApp(this)
        return
    }
    res.addLoaders(resourceLoader)
    synchronized(loadedResources) {
        loadedResources[res] = java.lang.Boolean.TRUE
    }
}

// Module layouts (e.g. morphe_sb_inline_sponsor_overlay.xml) reference module classes
// (app.morphe.*) via class attributes. When the host app inflates these layouts, its
// ClassLoader cannot find those classes.
// This method injects the module's ClassLoader into the host's classloader chain by
// replacing host.parent with a proxy ClassLoader that delegates app.morphe.* lookups
// to the module's own ClassLoader before falling back to the original parent.
fun injectSelfClassLoaderToHost(self: ClassLoader, host: ClassLoader) {
    val findClassMethod =
        XposedHelpers.findMethodExact(ClassLoader::class.java, "findClass", String::class.java)
    host.setObjectField("parent", object : ClassLoader(host.parent) {
        override fun findClass(name: String): Class<*> {
            try {
                if (name.startsWith("app.morphe")) {
                    return findClassMethod(self, name) as Class<*>
                }
            } catch (_: ClassNotFoundException) {
                Logger.printException { "Unexcepted ClassNotFoundException: $name" }
            }

            throw ClassNotFoundException(name)
        }
    })
}

fun injectHostClassLoaderToSelf(self: ClassLoader, host: ClassLoader) {
    val findClassMethod =
        XposedHelpers.findMethodExact(ClassLoader::class.java, "findClass", String::class.java)
    self.setObjectField("parent", object : ClassLoader(self.parent) {
        /**
         * In the context of Xposed modules, the class loading hierarchy can be complex.
         * The module's classes are loaded by its own ClassLoader (`self`).
         * The host application's classes are loaded by its ClassLoader (`host`).
         *
         * The goal here is to allow the module to access classes from the host application.
         * We achieve this by creating a new ClassLoader that becomes the parent of `self`.
         * This new parent ClassLoader will first attempt to load classes using `self.findClass()`.
         * If that fails, it will then try to load the class from the `host` ClassLoader.
         *
         * This explicit ordering is crucial for compatibility with various Xposed frameworks:
         * - **LSPosed:** LSPosed's `LspModuleClassLoader` already prioritizes its own `findClass`
         *   before delegating to `parent.loadClass`. So, this customization might seem redundant for LSPosed.
         *
         * - **Other Xposed Frameworks:** Other frameworks might use a standard `PathClassLoader`
         *   as the module's ClassLoader. A standard `PathClassLoader` typically delegates to
         *   `parent.loadClass` *before* attempting `findClass` itself. If the host ClassLoader's parent
         *   is replaced with another intermediary ClassLoader that attempts to load classes from the module
         *   (see `SponsorBlockPatch.kt`), it could lead to infinite recursion.
         *
         * By inserting this intermediary ClassLoader and overriding `findClass` to prioritize
         * `self.findClass()`, we ensure that the module's classes are always checked first,
         * preventing potential infinite recursion and ensuring that stubbed classes are loaded
         * from the host only as a fallback.
         */
        override fun findClass(name: String): Class<*> {
            try {
                return findClassMethod(self, name) as Class<*>
            } catch (_: InvocationTargetException) {
            }

            try {
                return host.loadClass(name)
            } catch (_: ClassNotFoundException) {
            }

            throw ClassNotFoundException(name)
        }
    })
}

@Suppress("UNCHECKED_CAST")
fun Class<*>.enumValueOf(name: String): Enum<*>? {
    return try {
        javaEnumValueOf(this as Class<out Enum<*>>, name)
    } catch (_: IllegalArgumentException) {
        null
    }
}
