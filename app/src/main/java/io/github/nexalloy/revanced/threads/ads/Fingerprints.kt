package io.github.nexalloy.revanced.threads.ads

import io.github.nexalloy.FingerprintNotApplicableException
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import org.luckypray.dexkit.DexKitBridge

private const val SPOOL = "com.instagram.barcelona.feed.data.cache.BarcelonaSpoolFeedCacheHandler"

val adFetchSponsoredContentFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = "void"
            usingStrings("onFetchSponsoredContent")
        }
    }.single()
}

val adContentDeliveredFingerprint = findMethodDirect {
    findMethod {
        matcher {
            usingStrings("onSponsoredContentDelivered")
        }
    }.single()
}

private fun DexKitBridge.legacyLabel(marker: String) = findMethod {
    matcher { usingStrings(marker) }
}.let { matches ->
    if (matches.isEmpty() && getClassData(SPOOL) == null) {
        // Only accept the stripped layout when the modern callbacks actually resolve.
        adFetchSponsoredContentFingerprint()
        adContentDeliveredFingerprint()
        throw FingerprintNotApplicableException("No legacy Compose source info for $marker")
    }
    matches.filter { it.returnTypeName == "void" }
}

val paidPartnershipLabelFingerprints = findMethodListDirect {
    legacyLabel("feed.post.ui.PaidPartnershipLabel (PaidPartnershipLabel.kt:")
}

val adMetadataFingerprints = findMethodListDirect {
    legacyLabel("sponsored.ui.AdMetadata (AdMetadata.kt:")
}

val sponsoredLabelInHeaderFingerprints = findMethodListDirect {
    legacyLabel("sponsored.ui.SponsoredLabelInHeader (SponsoredLabel.kt:")
}

val spoolAdInjectorFingerprints = findMethodListDirect {
    if (getClassData(SPOOL) == null) {
        adFetchSponsoredContentFingerprint()
        adContentDeliveredFingerprint()
        throw FingerprintNotApplicableException("Legacy spool cache handler absent")
    }
    findMethod {
        matcher {
            declaredClass = SPOOL
            returnType = "boolean"
            paramCount = 2
        }
    }
}

val permalinkAdResultFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = "java.lang.Object"
            usingEqStrings("text_feed/threads_permalink_ads/")
        }
    }.single().invokes.single { it.isConstructor && it.paramTypeNames == listOf("java.util.List", "int") }
}
