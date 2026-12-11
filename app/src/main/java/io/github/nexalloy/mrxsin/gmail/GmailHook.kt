package io.github.nexalloy.mrxsin.gmail

import io.github.nexalloy.Patch
import io.github.nexalloy.mrxsin.gmail.ads.HideAds
import io.github.nexalloy.mrxsin.gmail.community.BlockRemoteImages
import io.github.nexalloy.mrxsin.gmail.community.HideAI
import io.github.nexalloy.mrxsin.gmail.community.HideUpsells
import io.github.nexalloy.mrxsin.gmail.community.RemoveTelemetry
import io.github.nexalloy.mrxsin.gmail.community.StripLinkTrackers
import io.github.nexalloy.mrxsin.gmail.community.TurnOffSmartCompose

const val GMAIL_PACKAGE_NAME = "com.google.android.gm"

val GmailPatches = arrayOf<Patch>(
    HideAds,
    HideAI,
    HideUpsells,
    TurnOffSmartCompose,
    BlockRemoteImages,
    StripLinkTrackers,
    RemoveTelemetry,
)
