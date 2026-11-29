package io.github.nexalloy.revanced.instagram.reels

import android.view.View
import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

/**
 * Both features watch the same call: the moment the tab bar is handed its tabs. The bar is a plain
 * Android View with its original name, and it rebuilds itself on this call whenever the tab list
 * changes, so a re-ordered tab bar is noticed too.
 */
private var installed = false

private fun PatchExecutor.watchTabBar() {
    if (installed) return
    installed = true
    ::tabBarSetTabsFingerprint.hookMethod {
        after { param ->
            val bar = param.thisObject as? View ?: return@after
            val models = param.args.getOrNull(0) as? List<*> ?: return@after
            ReelsTabs.onTabsSet(bar, models)
        }
    }
}

val OpenReelsOnLaunch = patch(
    name = "Open Reels when Instagram starts",
    description = "Switches to the Reels tab by itself once the app is up, so the feed is one tap " +
        "away from being skipped entirely. It presses the tab exactly like a tap would, so nothing " +
        "else about the tab bar changes.",
) {
    ReelsTabs.openOnLaunch = true
    watchTabBar()
}

val AutoScrollReels = patch(
    name = "Auto-scroll Reels",
    description = "Moves to the next reel every 6 seconds while the Reels tab is open, and stops " +
        "the moment you leave it. Useful for hands-free watching; it never runs outside Reels.",
) {
    ReelsTabs.autoScroll = true
    watchTabBar()
}
