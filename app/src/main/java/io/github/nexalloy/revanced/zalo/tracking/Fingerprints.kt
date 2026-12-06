package io.github.nexalloy.revanced.zalo.tracking

import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.findMethodDirect

val adsTrackingReceiverFingerprint = findMethodDirect {
    Fingerprint(
        name = "onReceive",
        returnType = "V",
        parameters = listOf("Landroid/content/Context;", "Landroid/content/Intent;"),
        strings = listOf(
            "com.zing.zalo.ads.receiver.AdsTrackingManager.HitUrls",
            "com.zing.zalo.ads.receiver.AdsTrackingManager.SubmitBatch",
        ),
    )()
}
