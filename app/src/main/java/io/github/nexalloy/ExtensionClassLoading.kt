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

/**
 * Resolve module classes at framework inflation entry points. Changing the host's parent
 * ClassLoader would make ART fall back to Java class lookup for the entire application.
 */
fun hookExtensionClassLoading(moduleLoader: ClassLoader) {
    val viewConstructors = ConcurrentHashMap<String, Constructor<out View>>()
    runCatching {
        val createView = LayoutInflater::class.java.getDeclaredMethod(
            "createView", Context::class.java, String::class.java, String::class.java,
            AttributeSet::class.java
        )
        createView.hookMethod {
            before { param ->
                val rawName = param.args[1] as String
                val prefix = param.args[2] as String?
                val name = if (prefix == null) {
                    if (!rawName.startsWith(EXTENSION_PREFIX)) return@before
                    rawName
                } else {
                    if (!prefix.startsWith(EXTENSION_PREFIX) && !EXTENSION_PREFIX.startsWith(prefix)) {
                        return@before
                    }
                    val combined = prefix + rawName
                    if (!combined.startsWith(EXTENSION_PREFIX)) return@before
                    combined
                }
                val inflater = param.thisObject as LayoutInflater
                val context = param.args[0] as Context
                val attrs = param.args[3] as AttributeSet?
                param.inflateExtension(name) {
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
                val name = param.args[0] as String
                if (!name.startsWith(EXTENSION_PREFIX)) return@before
                param.inflateExtension(name) {
                    moduleLoader.loadClass(name).asSubclass(Drawable::class.java)
                        .getConstructor().newInstance()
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
                val name = param.args[1] as String
                if (!name.startsWith(EXTENSION_PREFIX)) return@before
                try {
                    val fragment = moduleLoader.loadClass(name).asSubclass(Fragment::class.java)
                        .getConstructor().newInstance()
                    (param.args[2] as Bundle?)?.let { args ->
                        args.classLoader = fragment.javaClass.classLoader
                        fragment.arguments = args
                    }
                    param.result = fragment
                } catch (e: Exception) {
                    param.throwable = Fragment.InstantiationException("Unable to instantiate fragment $name", e)
                }
            }
        }
    }.onFailure { XposedBridge.log(it) }
}

private inline fun MethodHookParam.inflateExtension(name: String, create: () -> Any) {
    try {
        result = create()
    } catch (e: Exception) {
        throwable = InflateException("Error inflating module class $name", e)
    }
}
