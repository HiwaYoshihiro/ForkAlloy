package io.github.nexalloy.community.shazam

import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

const val SHAZAM_PACKAGE_NAME = "com.shazam.android"

private const val FIREBASE_ANALYTICS = "com.google.firebase.analytics.FirebaseAnalytics"
private const val FIREBASE_CRASHLYTICS = "com.google.firebase.crashlytics.FirebaseCrashlytics"
private const val CRASHLYTICS_COLLECTION_KEY = "firebase_crashlytics_collection_enabled"

internal val shazamFirebaseAnalyticsLogEventFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = FIREBASE_ANALYTICS
            name = "logEvent"
            paramTypes("java.lang.String", "android.os.Bundle")
        }
    }.single { !Modifier.isAbstract(it.modifiers) }
}

internal val shazamCrashlyticsArbiterGettersFingerprint = findMethodListDirect {
    findClass {
        matcher { usingEqStrings(CRASHLYTICS_COLLECTION_KEY) }
    }.flatMap { cls ->
        cls.methods.filter {
            !Modifier.isAbstract(it.modifiers) &&
                it.returnTypeName == "boolean" &&
                it.paramCount == 0
        }
    }
}

internal val shazamCrashlyticsCollectionEnabledFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = FIREBASE_CRASHLYTICS
            name = "isCrashlyticsCollectionEnabled"
            returnType = "boolean"
            paramCount = 0
        }
    }.single { !Modifier.isAbstract(it.modifiers) }
}

internal val shazamCrashlyticsReportingMethodsFingerprint = findMethodListDirect {
    val cls = getClassData(FIREBASE_CRASHLYTICS) ?: return@findMethodListDirect emptyList()
    cls.methods.filter {
        !Modifier.isAbstract(it.modifiers) && (it.name == "recordException" || it.name == "log")
    }
}

val DisableTelemetry = patch(
    name = "Disable telemetry",
    description = "Disables Firebase Analytics event logging and Crashlytics crash reporting.",
) {
    var landed = 0

    if (layer("shazam:firebase-analytics") {
            ::shazamFirebaseAnalyticsLogEventFingerprint.method.hookMethod {
                before { it.result = null }
            }
        }
    ) landed++

    if (layer("shazam:crashlytics-arbiter") {
            val getters = ::shazamCrashlyticsArbiterGettersFingerprint.dexMethodList
            check(getters.isNotEmpty()) { "No Crashlytics collection arbiter getters found" }
            getters.forEach { getter ->
                getter.hookMethod {
                    before { it.result = false }
                }
            }
        }
    ) landed++

    layer("shazam:crashlytics-public") {
        ::shazamCrashlyticsCollectionEnabledFingerprint.method.hookMethod {
            before { it.result = false }
        }
    }

    layer("shazam:crashlytics-reporting") {
        ::shazamCrashlyticsReportingMethodsFingerprint.dexMethodList.forEach { m ->
            m.hookMethod {
                before { it.result = null }
            }
        }
    }

    check(landed > 0) { "No Shazam telemetry hook resolved" }
}

val ShazamPatches = arrayOf<Patch>(
    DisableTelemetry,
)
