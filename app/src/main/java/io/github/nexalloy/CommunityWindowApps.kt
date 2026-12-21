package io.github.nexalloy

import android.app.Activity
import io.github.nexalloy.community.appsflyer.appsFlyerEvent
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import android.view.WindowManager.LayoutParams.FLAG_SECURE

// Package presence in the Morphe catalog does not imply compatibility with its bytecode patches.
// Only offer these controls on an explicit allowlist, disabled by default.
internal val communityWindowApps = listOf(
    "advanced.scientific.calculator.calc991.plus" to "Scientific Calculator 991+",
    "ai.x.grok" to "Grok",
    "bin.mt.plus" to "MT Manager",
    "cn.wps.moffice_eng" to "WPS Office",
    "com.JindoBlu.OfflineGames" to "Offline Games",
    "com.alibaba.aliexpresshd" to "AliExpress",
    "com.android.calendar" to "Xiaomi Calendar",
    "com.android.camera" to "Xiaomi Camera",
    "com.android.chrome" to "Google Chrome",
    "com.android.contacts" to "Contacts",
    "com.android.soundrecorder" to "Xiaomi Recorder",
    "com.android.vending" to "Google Play Store",
    "com.anthropic.claude" to "Claude",
    "com.apple.android.music" to "Apple Music",
    "com.deepseek.chat" to "DeepSeek",
    "com.discord" to "Discord",
    "com.facebook.aura" to "Facebook Aura",
    "com.github.android" to "GitHub",
    "com.google.android.apps.bard" to "Gemini",
    "com.google.android.apps.chromecast.app" to "Google Home",
    "com.google.android.apps.docs" to "Google Drive",
    "com.google.android.apps.magazines" to "Google News",
    "com.google.android.apps.maps" to "Google Maps",
    "com.google.android.apps.translate" to "Google Translate",
    "com.google.android.deskclock" to "Clock",
    "com.intsig.camscanner" to "CamScanner",
    "com.lemon.lvoverseas" to "CapCut",
    "com.microsoft.office.excel" to "Excel",
    "com.microsoft.office.word" to "Word",
    "com.miui.gallery" to "Xiaomi Gallery",
    "com.miui.home" to "HyperOS Launcher",
    "com.miui.mediaeditor" to "Xiaomi Gallery Editor",
    "com.miui.notes" to "Xiaomi Notes",
    "com.miui.screenrecorder" to "Xiaomi Screen Recorder",
    "com.miui.weather2" to "Xiaomi Weather",
    "com.omarea.vtools" to "Scene",
    "com.shopee.vn" to "Shopee",
    "com.sina.weibo" to "Weibo",
    "com.tencent.mobileqq" to "QQ",
    "com.termux" to "Termux",
    "com.truedevelopersstudio.automatictap.autoclicker" to "Auto Clicker",
    "com.valvesoftware.android.steam.community" to "Steam",
    "com.whatsapp" to "WhatsApp",
    "com.x8bit.bitwarden" to "Bitwarden",
    "com.xiaomi.scanner" to "Xiaomi Scanner",
    "moe.shizuku.privileged.api" to "Shizuku",
    "tv.danmaku.bili" to "Bilibili",
    "tv.twitch.android.app" to "Twitch",
).map { (pkg, label) ->
    AppPatchInfo(label, pkg, { windowPatches(pkg) + portedPatchesForPackage(pkg) })
}

private fun windowPatches(pkg: String) = buildList {
    add(windowFlag(pkg, "Keep screen awake", "Prevent screen timeout while this app is visible.", FLAG_KEEP_SCREEN_ON))
    add(windowFlag(pkg, "Protect screen content", "Block screenshots and screen recording of this app's activities.", FLAG_SECURE))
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

private fun windowFlag(pkg: String, name: String, description: String, flag: Int) =
    patch(name, description, use = false) {
        Activity::class.java.getDeclaredMethod("onPostResume").hookMethod {
            after { param ->
                val activity = param.thisObject as? Activity ?: return@after
                if (activity.packageName == pkg && !activity.isFinishing && !activity.isDestroyed) {
                    activity.window?.addFlags(flag)
                }
            }
        }
    }
