package io.github.nexalloy.revanced.shared.screencapture

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import io.github.nexalloy.findClassOrNull
import io.github.nexalloy.hookMethod
import java.lang.reflect.Modifier

/**
 * Shared Xposed hook helper that strips [WindowManager.LayoutParams.FLAG_SECURE] from window
 * flags/attributes and optional WindowManager/Activity lifecycle surfaces.
 */
internal object WindowFlagSecureHook {
    const val SECURE_FLAG = WindowManager.LayoutParams.FLAG_SECURE

    fun clearSecure(params: WindowManager.LayoutParams?) {
        if (params != null && (params.flags and SECURE_FLAG) != 0) {
            params.flags = params.flags and SECURE_FLAG.inv()
        }
    }

    fun install(
        appContext: Application? = null,
        hookSetAttributes: Boolean = true,
        hookWindowManagerImpl: Boolean = false,
        onStrip: (() -> Unit)? = null,
    ) {
        val intType = Int::class.javaPrimitiveType!!

        Window::class.java
            .getDeclaredMethod("addFlags", intType)
            .hookMethod {
                before { param ->
                    val flags = param.args[0] as Int
                    if ((flags and SECURE_FLAG) != 0) {
                        param.args[0] = flags and SECURE_FLAG.inv()
                        onStrip?.invoke()
                    }
                }
            }

        Window::class.java
            .getDeclaredMethod("setFlags", intType, intType)
            .hookMethod {
                before { param ->
                    val flags = param.args[0] as Int
                    val mask = param.args[1] as Int
                    if ((flags and SECURE_FLAG) != 0 || (mask and SECURE_FLAG) != 0) {
                        val stripped = (flags and SECURE_FLAG) != 0
                        param.args[0] = flags and SECURE_FLAG.inv()
                        param.args[1] = mask or SECURE_FLAG
                        if (stripped) onStrip?.invoke()
                    }
                }
            }

        if (hookSetAttributes) {
            Window::class.java
                .getDeclaredMethod("setAttributes", WindowManager.LayoutParams::class.java)
                .hookMethod {
                    before { param -> clearSecure(param.args[0] as? WindowManager.LayoutParams) }
                }
        }

        if (hookWindowManagerImpl) {
            runCatching {
                val impl = Class.forName("android.view.WindowManagerImpl")
                listOf("addView", "updateViewLayout").forEach { name ->
                    impl.getDeclaredMethod(name, View::class.java, ViewGroup.LayoutParams::class.java)
                        .hookMethod {
                            before { param ->
                                clearSecure(param.args[1] as? WindowManager.LayoutParams)
                            }
                        }
                }
            }
        }

        if (appContext != null) {
            appContext.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) {
                    runCatching { activity.window?.clearFlags(SECURE_FLAG) }
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
                override fun onActivityStarted(activity: Activity) {}
                override fun onActivityPaused(activity: Activity) {}
                override fun onActivityStopped(activity: Activity) {}
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                override fun onActivityDestroyed(activity: Activity) {}
            })
        }
    }

    /**
     * Blocks Android 14+ Activity screen-capture callbacks (register + unregister so callers
     * never fail unregistering an unhooked callback) and Android 15-17 screen-recording callbacks
     * via both internal ScreenRecordingCallbacks and public WindowManagerImpl entry points.
     */
    fun blockCaptureDetectionCallbacks(): Int {
        var hooked = 0
        Activity::class.java.declaredMethods
            .filter {
                it.name == "registerScreenCaptureCallback" ||
                    it.name == "unregisterScreenCaptureCallback"
            }
            .forEach { m ->
                runCatching {
                    m.hookMethod { before { param -> param.result = null } }
                    hooked++
                }
            }

        if (Build.VERSION.SDK_INT >= 35) {
            hookNoOpMethods(
                "android.view.ScreenRecordingCallbacks",
                setOf("addCallback", "removeCallback", "notifyCallbacks"),
            ) { hooked++ }
            hookNoOpMethods(
                "android.view.WindowManagerImpl",
                setOf("addScreenRecordingCallback", "removeScreenRecordingCallback"),
            ) { hooked++ }
        }
        return hooked
    }

    private fun hookNoOpMethods(className: String, names: Set<String>, onHooked: () -> Unit) {
        val cls = className.findClassOrNull(null) ?: return
        cls.declaredMethods
            .filter { !Modifier.isAbstract(it.modifiers) && it.name in names }
            .forEach { m ->
                runCatching {
                    m.isAccessible = true
                    val result: Any? = if (m.returnType == Int::class.javaPrimitiveType) 0 else null
                    m.hookMethod { before { param -> param.result = result } }
                    onHooked()
                }
            }
    }
}
