package io.github.nexalloy.revanced.facebook.privacy

import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.screencapture.WindowFlagSecureHook

val AllowScreenCapture = patch(
    name = "Allow screenshots & recording",
    description = "Removes FLAG_SECURE so screenshots and screen recordings work everywhere in Facebook.",
) {
    WindowFlagSecureHook.install(appContext = appContext, hookWindowManagerImpl = true)
}
