package io.github.nexalloy.revanced.shared.screencapture

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import io.github.nexalloy.hookMethod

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
                        param.args[0] = flags and SECURE_FLAG.inv()
                        param.args[1] = mask or SECURE_FLAG
                        onStrip?.invoke()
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
                    runCatching { activity.window.clearFlags(SECURE_FLAG) }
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
}
