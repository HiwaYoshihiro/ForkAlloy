package io.github.nexalloy.revanced.threads.ads

import de.robv.android.xposed.XC_MethodReplacement
import io.github.nexalloy.patch

val HideAds = patch(
    name = "Hide ads",
    description = "Hides injected ads, sponsored content, and paid partnership posts in Threads feed, " +
        "and the ads shown among the replies when you open a post.",
) {
    // The two layers that matter: stop the ad being fetched, stop it being delivered. Both are
    // anchored on the callback names the ad pipeline reports through, which survive obfuscation.
    layer("fetch") { ::adFetchSponsoredContentFingerprint.hookMethod(XC_MethodReplacement.DO_NOTHING) }
    layer("deliver") { ::adContentDeliveredFingerprint.hookMethod(XC_MethodReplacement.DO_NOTHING) }

    // Legacy pre-457 Compose label & spool cache layers: Threads 457 dropped Compose source-info
    // strings and replaced BarcelonaSpoolFeedCacheHandler. Keep them optional so older builds still
    // hook them without reporting false hook misses on 457+, where fetch/deliver/permalink block ads.
    layer("label:paid-partnership") {
        ::paidPartnershipLabelFingerprints.dexMethodList.forEach { it.hookMethod(XC_MethodReplacement.DO_NOTHING) }
    }
    layer("label:ad-metadata") {
        ::adMetadataFingerprints.dexMethodList.forEach { it.hookMethod(XC_MethodReplacement.DO_NOTHING) }
    }
    layer("label:sponsored-header") {
        ::sponsoredLabelInHeaderFingerprints.dexMethodList.forEach { it.hookMethod(XC_MethodReplacement.DO_NOTHING) }
    }

    layer("spool-injector") {
        ::spoolAdInjectorFingerprints.dexMethodList.forEach { it.hookMethod(XC_MethodReplacement.returnConstant(true)) }
    }
    layer("permalink") {
        ::permalinkAdResultFingerprint.hookMethod {
            before { param ->
                param.args[0] = emptyList<Any>()
                param.args[1] = 0
            }
        }
    }
}
