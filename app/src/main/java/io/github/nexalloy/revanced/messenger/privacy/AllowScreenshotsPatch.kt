package io.github.nexalloy.revanced.messenger.privacy

import android.app.Activity
import android.net.Uri
import android.os.Build
import app.morphe.extension.shared.Logger
import io.github.nexalloy.findClassOrNull
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.screencapture.WindowFlagSecureHook
import java.lang.reflect.Modifier

val AllowScreenshots = patch(
    name = "Allow screenshots",
    description = "Lets you screenshot protected chat media, including view-once and Quicksnap, " +
        "and stops the screenshot notice to the other person.",
) {
    WindowFlagSecureHook.install(appContext = appContext)

    "com.facebook.screenshot.ScreenshotContentObserver".findClassOrNull(classLoader)
        ?.getDeclaredMethod("onChange", Boolean::class.javaPrimitiveType, Uri::class.java)
        ?.hookMethod { before { param -> param.result = null } }
        ?: Logger.printInfo { "Messenger: ScreenshotContentObserver not present, screenshot notice not blocked" }

    Activity::class.java.declaredMethods
        .filter { it.name == "registerScreenCaptureCallback" }
        .forEach { m -> m.hookMethod { before { param -> param.result = null } } }

    if (Build.VERSION.SDK_INT >= 35) {
        "android.view.ScreenRecordingCallbacks".findClassOrNull(null)?.declaredMethods
            ?.filter {
                !Modifier.isAbstract(it.modifiers) &&
                    (it.name == "addCallback" || it.name == "removeCallback" || it.name == "notifyCallbacks")
            }
            ?.forEach { m ->
                m.isAccessible = true
                val result: Any? = if (m.returnType == Int::class.javaPrimitiveType) 0 else null
                m.hookMethod { before { param -> param.result = result } }
            }
    }
}
