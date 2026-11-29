package io.github.nexalloy.revanced.instagram.reels

import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.ClassData

internal const val TAB_BAR = "com.instagram.ui.widget.fixedtabbar.FixedTabBar"

private const val ENABLED_KEY = "preference_clips_auto_scroll_enabled"
private const val ENABLED_ANALYTICS = "clipsAutoscrollEnabled"

/**
 * The tab bar's `setTabs(List)`.
 *
 * `FixedTabBar` is a plain Android View, so unlike the Compose screens it kept its own name
 * through 457. Each tab model it is handed carries exactly one String - the destination that tab
 * opens - which is how the Reels entry is found without hardcoding a position; Instagram reorders
 * the bar between builds.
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

/**
 * The class that stores Reels auto-scroll in UserPreferences. Anchored on both of its strings: the
 * preference key it writes and the analytics name it registers itself under.
 */
private fun DexKitBridge.autoScrollPrefHolder(): ClassData =
    findClass { matcher { addMethod { name = "<clinit>"; usingEqStrings(ENABLED_KEY, ENABLED_ANALYTICS) } } }
        .single { it.superClass?.name == "java.lang.Object" }

/** `getClipsAutoscrollEnabled(prefs)`: the class's only one-argument boolean. */
internal val autoScrollEnabledGetterFingerprint = findMethodDirect {
    val holder = autoScrollPrefHolder()
    findMethod {
        matcher {
            declaredClass(holder.name)
            returnType = "boolean"
            paramCount = 1
        }
    }.single()
}

/**
 * Every "is auto-scroll on" decision.
 *
 * Instagram answers that question in more than one place - the viewer, the playback sheet, the
 * short-drama screen - and every one of them ends up calling the getter above. Rather than name
 * four obfuscated methods, this finds each one-argument boolean that reads the getter.
 */
internal val autoScrollDecisionFingerprint = findMethodListDirect {
    val getter = autoScrollEnabledGetterFingerprint().descriptor
    findMethod {
        matcher {
            returnType = "boolean"
            paramCount = 1
            addInvoke(getter)
        }
    }
}
