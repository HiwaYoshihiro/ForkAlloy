package io.github.nexalloy.revanced.instagram.ghost

import app.morphe.extension.shared.Logger
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.screencapture.WindowFlagSecureHook

val ScreenshotPermission = patch(
    name = "Screenshot permission",
    description = "Allows screenshots in DMs, stories, and reels by removing FLAG_SECURE.",
) {
    WindowFlagSecureHook.install(
        hookWindowManagerImpl = true,
        onStrip = { Logger.printDebug { "Ghost: FLAG_SECURE stripped" } },
    )
}
