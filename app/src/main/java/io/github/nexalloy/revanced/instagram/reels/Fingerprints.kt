package io.github.nexalloy.revanced.instagram.reels

import io.github.nexalloy.morphe.findMethodDirect

internal const val TAB_BAR = "com.instagram.ui.widget.fixedtabbar.FixedTabBar"

/**
 * The tab bar's `setTabs(List)`.
 *
 * Unlike almost everything else in this screen, `FixedTabBar` kept its name - it is a plain
 * Android View rather than a Compose component, so there is no source-information string to lose.
 * Its own list argument is the tab models, and each model carries one String identifier telling the
 * bar which destination it opens, which is how the Reels entry is found without hardcoding a
 * position: Instagram moves the tab order around between builds.
 */
internal val tabBarSetTabsFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass(TAB_BAR)
            name = "setTabs"
            paramTypes("java.util.List")
        }
    }.single()
}
