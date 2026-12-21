package io.github.nexalloy.community.ported.media

import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.morphe.findMethodListDirect

private const val ALIEXPRESS = "com.alibaba.aliexpresshd"
private const val APPLE_MUSIC = "com.apple.android.music"
private const val CALCULATOR = "advanced.scientific.calculator.calc991.plus"

private fun keepAppleMusicSearchSongSelfEqual() = patch(
    name = "Fix search history download icon flicker",
    description = "Keeps a song row stable when Apple Music compares the same search result object to itself.",
    use = false,
) {
    val equals = classLoader
        .loadClass("com.apple.android.music.mediaapi.models.Song")
        .getDeclaredMethod("equals", Any::class.java)
    check(equals.returnType == Boolean::class.javaPrimitiveType) { "Apple Music Song.equals changed" }
    equals.hookMethod {
        before { param ->
            if (param.thisObject === param.args.firstOrNull()) param.result = true
        }
    }
}

private fun disableCalculatorAppLovinCrashReporter() = patch(
    name = "Disable AppLovin crash reporter",
    description = "Prevents the calculator from loading AppLovin's native crash reporter and installing its signal handlers.",
    use = false,
) {
    val loadReporter = classLoader
        .loadClass("com.applovin.impl.sdk.NativeCrashReporter")
        .getDeclaredMethod("a")
    check(loadReporter.returnType == Boolean::class.javaPrimitiveType) {
        "AppLovin native crash reporter loader changed"
    }
    loadReporter.hookMethod { before { it.result = false } }
}

internal fun mediaPatches(packageName: String): Array<Patch> = when (packageName) {
    APPLE_MUSIC -> arrayOf(keepAppleMusicSearchSongSelfEqual())
    CALCULATOR -> arrayOf(disableCalculatorAppLovinCrashReporter())
    ALIEXPRESS -> arrayOf(skipSplash, removePromotions, limitTracker)
    else -> emptyArray()
}

// AliExpress signatures from Quantro100 and hxreborn/morphe-patches.
// Match the current method shape as well as its diagnostic string across releases.
private val splashTargets = findMethodListDirect {
    findMethod {
        matcher {
            paramTypes("com.alibaba.aliexpresshd.home.ui.MainActivity")
            returnType = "boolean"
            usingStrings("tryShowScreen, getNeedToShowScreen cost: ")
        }
    }
}

private val promotionTargets = findMethodListDirect {
    val marker = "isValidActivity, sForbiddenAllPopInDebugMode true, return false"
    findMethod {
        matcher {
            paramTypes("android.app.Activity")
            returnType = "boolean"
            usingStrings(marker)
        }
    }.ifEmpty {
        findMethod {
            matcher {
                paramTypes("android.app.Activity", "java.lang.String", "java.lang.String", "boolean")
                returnType = "void"
                usingStrings(marker)
            }
        }
    }
}

private val trackerTargets = findMethodListDirect {
    findMethod {
        matcher {
            declaredClass = "com.ut.mini.UTTracker"
            name = "send"
            paramTypes("java.util.Map")
            returnType = "void"
        }
    }
}

private val skipSplash = patch(
    name = "Skip splash promotions",
    description = "Skip the AliExpress promotional screen on startup.",
    use = false,
) {
    ::splashTargets.dexMethodList.single().hookMethod { before { it.result = false } }
}

private val removePromotions = patch(
    name = "Remove promotional popups",
    description = "Suppress AliExpress promotional popups while browsing.",
    use = false,
) {
    val target = ::promotionTargets.dexMethodList.single()
    target.hookMethod { before { it.result = if (it.args.size == 1) false else null } }
}

private val limitTracker = patch(
    name = "Limit UT analytics",
    description = "Skip event submission through the AliExpress UT tracker.",
    use = false,
) {
    ::trackerTargets.dexMethodList.single().hookMethod { before { it.result = null } }
}
