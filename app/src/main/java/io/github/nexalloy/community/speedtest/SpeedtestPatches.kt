package io.github.nexalloy.community.speedtest

import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.patch
import org.luckypray.dexkit.query.enums.StringMatchType
import java.lang.reflect.Modifier

const val SPEEDTEST_PACKAGE_NAME = "org.zwanoo.android.speedtest"

internal val speedtestAdFreeAccountFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass { className("com.ookla.speedtest.purchase.google.", StringMatchType.StartsWith) }
            returnType = "boolean"
            paramCount = 0
            usingEqStrings("VERIFIED")
        }
    }.single { !Modifier.isAbstract(it.modifiers) }
}

internal val speedtestRegisterDevMetricsLoggerFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass { className("com.ookla.tools.logging.", StringMatchType.StartsWith) }
            modifiers = Modifier.PUBLIC or Modifier.STATIC or Modifier.FINAL
            returnType = "void"
            paramTypes("com.ookla.tools.logging.O2DevMetricsLogger")
        }
    }.single()
}

internal val speedtestRegisterEventLoggerFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass { className("com.ookla.tools.logging.", StringMatchType.StartsWith) }
            modifiers = Modifier.PUBLIC or Modifier.STATIC or Modifier.FINAL
            returnType = "void"
            paramTypes("com.ookla.tools.logging.O2EventLogger")
        }
    }.single()
}

val UnlockAdFree = patch(
    name = "Unlock ad-free",
    description = "Reports the Speedtest account as ad-free to remove banner and interstitial ads.",
) {
    ::speedtestAdFreeAccountFingerprint.method.hookMethod {
        before { it.result = true }
    }
}

val DisableAnalytics = patch(
    name = "Disable analytics",
    description = "Drops Ookla DevMetrics and event logger registrations and disables Firebase Analytics logging.",
) {
    var landed = 0
    if (layer("speedtest:devmetrics") {
            ::speedtestRegisterDevMetricsLoggerFingerprint.method.hookMethod {
                before { it.result = null }
            }
        }
    ) landed++
    if (layer("speedtest:event-logger") {
            ::speedtestRegisterEventLoggerFingerprint.method.hookMethod {
                before { it.result = null }
            }
        }
    ) landed++
    layer("speedtest:firebase") {
        val firebase = classLoader.loadClass("com.google.firebase.analytics.FirebaseAnalytics")
        // R8 can rename logEvent while retaining its signature.
        val candidates = firebase.declaredMethods.filter {
            !Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE &&
                it.parameterTypes.contentEquals(arrayOf(String::class.java, android.os.Bundle::class.java))
        }
        val logEvent = candidates.singleOrNull { it.name == "logEvent" } ?: candidates.single()
        logEvent.hookMethod {
            before { it.result = null }
        }
    }
    check(landed > 0) { "No Ookla logging registration hook resolved" }
}

val SpeedtestPatches = arrayOf<Patch>(
    UnlockAdFree,
    DisableAnalytics,
)
