package io.github.nexalloy.revanced.threads.privacy

import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.screencapture.WindowFlagSecureHook

val DisableScreenshotDetection = patch(
    name = "Disable screenshot detection",
    description = "Threads isn't told when you take a screenshot, and it stops watching your photos for new screenshots.",
) {
    ::screenshotLibraryObserverFingerprint.hookMethod { before { it.result = null } }
    ::screenshotFolderReportFingerprint.hookMethod { before { it.result = null } }
    WindowFlagSecureHook.blockCaptureDetectionCallbacks()
}
