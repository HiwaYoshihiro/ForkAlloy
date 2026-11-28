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

    // These three labelled the sponsored row after it had already been fetched. Threads 457
    // dropped every Compose source-information string they were anchored on, so they cannot
    // resolve until the composables are re-found structurally. With the two layers above in
    // place there is no sponsored content left to label, so this is cosmetic loss, not a hole.
    layer("label:paid-partnership") { ::paidPartnershipLabelFingerprint.hookMethod(XC_MethodReplacement.DO_NOTHING) }
    layer("label:ad-metadata") { ::adMetadataFingerprint.hookMethod(XC_MethodReplacement.DO_NOTHING) }
    layer("label:sponsored-header") { ::sponsoredLabelInHeaderFingerprint.hookMethod(XC_MethodReplacement.DO_NOTHING) }

    layer("spool-injector") { ::spoolAdInjectorFingerprint.hookMethod(XC_MethodReplacement.returnConstant(true)) }
    layer("permalink") {
        ::permalinkAdResultFingerprint.hookMethod {
            before { param ->
                param.args[0] = emptyList<Any>()
                param.args[1] = 0
            }
        }
    }
}
