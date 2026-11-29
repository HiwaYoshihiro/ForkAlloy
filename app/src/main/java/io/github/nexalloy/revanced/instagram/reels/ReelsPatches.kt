package io.github.nexalloy.revanced.instagram.reels

import android.view.View
import app.morphe.extension.shared.Logger
import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

private const val TAG = "[Fancy reels]"

/** Watches the tab bar so the launch press can find the Reels tab. Installed once. */
private var watchingBar = false

private fun PatchExecutor.watchTabBar() {
    if (watchingBar) return
    watchingBar = true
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
        "away from being skipped entirely. It presses the tab exactly like a tap would.",
) {
    ReelsTabs.openOnLaunch = true
    watchTabBar()
}

/**
 * Instagram ships Reels auto-scroll: a preference, an expiry, and its own `ClipsAutoScroller` that
 * advances when a reel finishes. It is just off by default here.
 *
 * Rather than run a timer beside it - which would fight it and ignore everything Instagram knows
 * about the current reel - this answers its own question with "yes": the getter every check reads,
 * and each one-argument boolean that asks it. That also makes the Auto scroll switch in the
 * Playback sheet show as on, because it reads the same getter.
 */
val AutoScrollReels = patch(
    name = "Auto-scroll Reels",
    description = "Turns on Instagram's own Reels auto-scroll, so the next reel starts by itself " +
        "when one ends. It is the app's own scroller, not a timer, so it still respects the video " +
        "length and stops when you leave Reels.",
) {
    ::autoScrollEnabledGetterFingerprint.hookMethod {
        after { param -> param.result = true }
    }

    val decisions = ::autoScrollDecisionFingerprint.dexMethodList
    check(decisions.isNotEmpty()) { "no auto-scroll decision reads the preference" }
    decisions.forEach { decision ->
        decision.toMethod().hookMethod {
            after { param -> param.result = true }
        }
    }
    Logger.printInfo { "$TAG forced ${decisions.size} auto-scroll decisions on" }
}
