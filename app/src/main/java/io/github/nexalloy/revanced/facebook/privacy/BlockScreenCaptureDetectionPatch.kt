package io.github.nexalloy.revanced.facebook.privacy

import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.screencapture.WindowFlagSecureHook
import java.lang.reflect.Modifier

val BlockScreenCaptureDetection = patch(
    name = "Block screenshot detection",
    description = "Stops Facebook from detecting screenshots and screen recordings.",
) {
    WindowFlagSecureHook.blockCaptureDetectionCallbacks()

    android.os.FileObserver::class.java.declaredMethods
        .filter { !Modifier.isAbstract(it.modifiers) && (it.name == "startWatching" || it.name == "onEvent") }
        .forEach { m -> m.hookMethod { before { param -> param.result = null } } }
}
