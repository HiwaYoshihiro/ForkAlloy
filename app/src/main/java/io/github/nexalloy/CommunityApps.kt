package io.github.nexalloy

import io.github.nexalloy.community.appsflyer.appsFlyerEvent

// Package presence in the Morphe catalog does not imply compatibility with its bytecode patches.
// Only offer these controls on an explicit allowlist, disabled by default.
internal val communityApps = listOf(
    "advanced.scientific.calculator.calc991.plus" to "Scientific Calculator 991+",
    "ai.x.grok" to "Grok",
    "cn.wps.moffice_eng" to "WPS Office",
    "com.alibaba.aliexpresshd" to "AliExpress",
    "com.android.calendar" to "Xiaomi Calendar",
    "com.android.camera" to "Xiaomi Camera",
    "com.android.chrome" to "Google Chrome",
    "com.android.contacts" to "Contacts",
    "com.android.soundrecorder" to "Xiaomi Recorder",
    "com.anthropic.claude" to "Claude",
    "com.apple.android.music" to "Apple Music",
    "com.deepseek.chat" to "DeepSeek",
    "com.discord" to "Discord",
    "com.github.android" to "GitHub",
    "com.google.android.apps.chromecast.app" to "Google Home",
    "com.google.android.apps.docs" to "Google Drive",
    "com.google.android.apps.magazines" to "Google News",
    "com.google.android.apps.maps" to "Google Maps",
    "com.google.android.apps.translate" to "Google Translate",
    "com.intsig.camscanner" to "CamScanner",
    "com.lemon.lvoverseas" to "CapCut",
    "com.miui.mediaeditor" to "Xiaomi Gallery Editor",
    "com.miui.notes" to "Xiaomi Notes",
    "com.miui.screenrecorder" to "Xiaomi Screen Recorder",
    "com.shopee.vn" to "Shopee",
    "com.sina.weibo" to "Weibo",
    "com.truedevelopersstudio.automatictap.autoclicker" to "Auto Clicker",
    "com.valvesoftware.android.steam.community" to "Steam",
    "com.whatsapp" to "WhatsApp",
    "com.x8bit.bitwarden" to "Bitwarden",
    "com.xiaomi.scanner" to "Xiaomi Scanner",
    "tv.twitch.android.app" to "Twitch",
).map { (pkg, label) ->
    AppPatchInfo(label, pkg, { communityPatches(pkg) + portedPatchesForPackage(pkg) })
}

private fun communityPatches(pkg: String) = buildList {
    if (pkg in setOf("ai.x.grok", "com.discord", "com.lemon.lvoverseas", "com.shopee.vn")) {
        add(patch("Limit AppsFlyer events", "Skip logEvent calls without a completion listener.", use = false) {
            ::appsFlyerEvent.hookMethod { before { it.result = null } }
        })
    }
    if (pkg == "com.alibaba.aliexpresshd" || pkg == "com.lemon.lvoverseas") {
        add(patch("Limit Firebase Analytics", "Skip explicit Firebase Analytics logEvent calls.", use = false) {
            classLoader.loadClass("com.google.firebase.analytics.FirebaseAnalytics")
                .getDeclaredMethod("logEvent", String::class.java, android.os.Bundle::class.java)
                .hookMethod { before { it.result = null } }
        })
    }
    if (pkg == "tv.twitch.android.app") {
        add(patch("Limit Crashlytics reports", "Skip manual logs and non-fatal exception reports.", use = false) {
            val reports = classLoader.loadClass("com.google.firebase.crashlytics.FirebaseCrashlytics")
                .declaredMethods.filter {
                    it.returnType == Void.TYPE && ((it.name == "log" && it.parameterTypes.toList() == listOf(String::class.java)) ||
                        (it.name == "recordException" && it.parameterTypes.firstOrNull() == Throwable::class.java))
                }
            check(reports.isNotEmpty())
            reports.forEach { method -> method.hookMethod { before { it.result = null } } }
        })
    }
}.toTypedArray()
