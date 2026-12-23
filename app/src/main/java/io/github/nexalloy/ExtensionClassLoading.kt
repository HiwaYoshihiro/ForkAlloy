@file:Suppress("DEPRECATION")

package io.github.nexalloy

import android.app.Fragment
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.AttributeSet
import android.view.InflateException
import android.view.LayoutInflater
import android.view.View
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.reflect.Constructor
import java.util.concurrent.ConcurrentHashMap

private const val EXTENSION_PREFIX = "app.morphe.extension."
private const val EXTENSION_PREFIX_LEN = EXTENSION_PREFIX.length
private const val MAX_NEGATIVE_CACHE = 64

private fun isExtensionClassName(name: String): Boolean =
    name.length > EXTENSION_PREFIX_LEN &&
        name[0] == 'a' &&
        name[4] == 'm' &&
        name.startsWith(EXTENSION_PREFIX)

private fun resolveExtensionName(rawName: String, prefix: String?): String? {
    if (prefix.isNullOrEmpty()) return rawName.takeIf(::isExtensionClassName)
    if (prefix.length >= EXTENSION_PREFIX_LEN) {
        if (rawName.isEmpty() || prefix[0] != 'a' || prefix[4] != 'm' || !prefix.startsWith(EXTENSION_PREFIX)) {
            return null
        }
        return prefix + rawName
    }
    if (prefix[0] != 'a' || !EXTENSION_PREFIX.startsWith(prefix)) return null
    val remaining = EXTENSION_PREFIX_LEN - prefix.length
    if (rawName.length <= remaining || !rawName.regionMatches(0, EXTENSION_PREFIX, prefix.length, remaining)) {
        return null
    }
    return prefix + rawName
}

private fun isCacheableLoadFailure(e: Exception): Boolean =
    e is ClassNotFoundException || e is NoSuchMethodException || e is ClassCastException

private fun recordMissing(missing: ConcurrentHashMap<String, Boolean>, name: String, error: Exception) {
    if (isCacheableLoadFailure(error) && missing.size < MAX_NEGATIVE_CACHE) {
        missing[name] = true
    }
}

/**
 * Resolve module classes at framework inflation entry points. Changing the host's parent
 * ClassLoader would make ART fall back to Java class lookup for the entire application.
 */
fun hookExtensionClassLoading(moduleLoader: ClassLoader) {
    val viewConstructors = ConcurrentHashMap<String, Constructor<out View>>()
    val missingViews = ConcurrentHashMap<String, Boolean>()
    val drawableConstructors = ConcurrentHashMap<String, Constructor<out Drawable>>()
    val missingDrawables = ConcurrentHashMap<String, Boolean>()
    val fragmentConstructors = ConcurrentHashMap<String, Constructor<out Fragment>>()
    val missingFragments = ConcurrentHashMap<String, Boolean>()
    runCatching {
        val createView = LayoutInflater::class.java.getDeclaredMethod(
            "createView", Context::class.java, String::class.java, String::class.java,
            AttributeSet::class.java
        )
        createView.hookMethod {
            before { param ->
                val rawName = param.args.getOrNull(1) as? String ?: return@before
                val prefix = param.args.getOrNull(2) as? String
                val name = resolveExtensionName(rawName, prefix) ?: return@before
                val inflater = param.thisObject as? LayoutInflater ?: return@before
                val context = param.args.getOrNull(0) as? Context ?: return@before
                val attrs = param.args.getOrNull(3) as? AttributeSet
                if (missingViews.containsKey(name)) {
                    param.throwable = InflateException("Error inflating module class $name")
                    return@before
                }
                param.inflateExtension(name, missingViews) {
                    val constructor = viewConstructors.getOrPut(name) {
                        moduleLoader.loadClass(name).asSubclass(View::class.java)
                            .getConstructor(Context::class.java, AttributeSet::class.java)
                    }
                    if (inflater.filter?.onLoadClass(constructor.declaringClass) == false) {
                        throw InflateException("Class not allowed to be inflated: $name")
                    }
                    constructor.newInstance(context, attrs)
                }
            }
        }
    }.onFailure { XposedBridge.log(it) }

    runCatching {
        XposedHelpers.findMethodExact(
            XposedHelpers.findClass("android.graphics.drawable.DrawableInflater", null),
            "inflateFromClass", String::class.java
        ).hookMethod {
            before { param ->
                val name = param.args.getOrNull(0) as? String ?: return@before
                if (!isExtensionClassName(name)) return@before
                if (missingDrawables.containsKey(name)) {
                    param.throwable = InflateException("Error inflating module class $name")
                    return@before
                }
                param.inflateExtension(name, missingDrawables) {
                    val ctor = drawableConstructors.getOrPut(name) {
                        moduleLoader.loadClass(name).asSubclass(Drawable::class.java).getConstructor()
                    }
                    ctor.newInstance()
                }
            }
        }
    }.onFailure { XposedBridge.log(it) }

    // FragmentManager restores saved module fragments by name through the host context.
    runCatching {
        Fragment::class.java.getDeclaredMethod(
            "instantiate", Context::class.java, String::class.java, Bundle::class.java
        ).hookMethod {
            before { param ->
                val name = param.args.getOrNull(1) as? String ?: return@before
                if (!isExtensionClassName(name)) return@before
                if (missingFragments.containsKey(name)) {
                    param.throwable = Fragment.InstantiationException("Unable to instantiate fragment $name", null)
                    return@before
                }
                try {
                    val ctor = fragmentConstructors.getOrPut(name) {
                        moduleLoader.loadClass(name).asSubclass(Fragment::class.java).getConstructor()
                    }
                    val fragment = ctor.newInstance()
                    (param.args.getOrNull(2) as? Bundle)?.let { args ->
                        args.classLoader = fragment.javaClass.classLoader
                        fragment.arguments = args
                    }
                    param.result = fragment
                } catch (e: Exception) {
                    recordMissing(missingFragments, name, e)
                    param.throwable = Fragment.InstantiationException("Unable to instantiate fragment $name", e)
                }
            }
        }
    }.onFailure { XposedBridge.log(it) }
}

private inline fun MethodHookParam.inflateExtension(
    name: String,
    missing: ConcurrentHashMap<String, Boolean>,
    create: () -> Any,
) {
    try {
        result = create()
    } catch (e: Exception) {
        recordMissing(missing, name, e)
        throwable = InflateException("Error inflating module class $name", e)
    }
}
