package io.github.nexalloy.revanced.messenger.privacy

import app.morphe.extension.shared.Logger
import io.github.nexalloy.findClassOrNull
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.screencapture.WindowFlagSecureHook

val AllowScreenshots = patch(
    name = "Allow screenshots",
    description = "Lets you screenshot protected chat media, including view-once and Quicksnap, " +
        "and stops the screenshot notice to the other person.",
) {
    WindowFlagSecureHook.install(appContext = appContext, hookWindowManagerImpl = true)

    val observers = "com.facebook.screenshot.ScreenshotContentObserver".findClassOrNull(classLoader)
        ?.declaredMethods
        ?.filter { it.name == "onChange" }
        .orEmpty()
    if (observers.isEmpty()) {
        Logger.printInfo { "Messenger: ScreenshotContentObserver not present, screenshot notice not blocked" }
    } else {
        observers.forEach { m -> m.hookMethod { before { param -> param.result = null } } }
    }

    WindowFlagSecureHook.blockCaptureDetectionCallbacks()
}
