package io.github.nexalloy.morphe.twitter.premium.downloads

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement.returnConstant
import de.robv.android.xposed.XposedBridge
import io.github.nexalloy.patch
import io.github.nexalloy.ScopedHook
import java.lang.reflect.Member

val UnlockDownloads = patch(
    name = "Unlock downloads",
    description = "Unlocks media downloads and offline video saving in the X app.",
) {
    val subscriptionChecks: List<Member> = ::handlerSubscriptionChecksFingerprint.dexMethodList
        .map { it.toMember() }
    if (subscriptionChecks.isEmpty()) {
        throw Exception("No subscription checks resolved for NewX download handlers")
    }

    val forceChecksWhileRunning = ScopedHook().apply {
        subscriptionChecks.forEach { check ->
            hookInnerMethod(check, before = {}, after = { param -> param.result = true })
        }
    }

    ::timelineDownloadHandlerFingerprint.hookMethod(forceChecksWhileRunning)
    ::videoTabDownloadHandlersFingerprint.dexMethodList.forEach { handler ->
        handler.hookMethod(forceChecksWhileRunning)
    }

    ::hasAnyPremiumFingerprint.hookMethod(returnConstant(true))
    ::offlinePremiumFingerprint.hookMethod(returnConstant(true))
    // X 12.49+ removed the subscriptions_feature_offline_video gate; hook it when present on older builds.
    ::offlineVideoEnabledFingerprints.dexMethodList.forEach { it.hookMethod(returnConstant(true)) }

    listOf(
        Triple(::videoDownloadableField, ::videoDownloadableAccessors, true),
        Triple(::gifDownloadableField, ::gifDownloadableAccessors, true),
        // R8 can inline MediaContentImage's simple boolean getter and drop the method completely;
        // constructor hooks still force the underlying field to true.
        Triple(::imageDownloadableField, ::imageDownloadableAccessors, false),
    ).forEach { (fieldRef, accessorsRef, requireAccessors) ->
        val field = fieldRef.field.apply { isAccessible = true }

        val accessors = accessorsRef.dexMethodList
        if (accessors.isEmpty() && requireAccessors) throw Exception("No isDownloadable accessor for ${field.declaringClass.name}")
        accessors.forEach { it.hookMethod(returnConstant(true)) }

        XposedBridge.hookAllConstructors(field.declaringClass, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                param.thisObject?.let { runCatching { field.setBoolean(it, true) } }
            }
        })
    }
}
