package io.github.nexalloy

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import org.luckypray.dexkit.DexKitBridge
import java.io.File
import java.lang.reflect.Modifier

// Only run against locally supplied APKs. The regular fingerprint suite discovers
// Fingerprints.kt files, whereas community ports keep private matchers beside each hook.
class CommunityApkTest {
    private fun openApk(apk: File): DexKitBridge {
        try {
            System.loadLibrary("dexkit")
        } catch (_: UnsatisfiedLinkError) {
            System.loadLibrary("libdexkit")
        }
        return DexKitBridge.create(apk.absolutePath)
    }

    @TestFactory
    fun directMethods(): List<DynamicTest> {
        val targets = mapOf(
            "com.android.camera" to "Lcom/xiaomi/onetrack/OneTrack;->isDisable()Z",
            "com.android.contacts" to "Lcom/xiaomi/onetrack/OneTrack;->isDisable()Z",
            "com.android.soundrecorder" to "Lcom/xiaomi/onetrack/OneTrack;->isDisable()Z",
            "com.xiaomi.scanner" to "Lcom/xiaomi/onetrack/OneTrack;->isDisable()Z",
            "com.alibaba.aliexpresshd" to "Lcom/google/firebase/analytics/FirebaseAnalytics;->logEvent(Ljava/lang/String;Landroid/os/Bundle;)V",
            "com.apple.android.music" to "Lcom/apple/android/music/mediaapi/models/Song;->equals(Ljava/lang/Object;)Z",
            "advanced.scientific.calculator.calc991.plus" to "Lcom/applovin/impl/sdk/NativeCrashReporter;->a()Z",
        )
        return targets.mapNotNull { (pkg, descriptor) ->
            val apk = File("binaries/.port48/$pkg.apk")
            if (!apk.isFile) return@mapNotNull null
            DynamicTest.dynamicTest(pkg) {
                openApk(apk).use { bridge ->
                    if (descriptor.contains("/onetrack/")) {
                        val methods = bridge.getClassData("com.xiaomi.onetrack.OneTrack")!!.methods
                        assertTrue(methods.any { it.name == "track" && it.returnTypeName == "void" }, pkg)
                    }
                    val target = bridge.getMethodData(descriptor)
                    assertTrue(target != null && !Modifier.isAbstract(target.modifiers), descriptor)
                }
            }
        }
    }

    @TestFactory
    fun twitchComscoreMethods(): List<DynamicTest> {
        val apk = File("binaries/.port48/tv.twitch.android.app.apk")
        if (!apk.isFile) return emptyList()
        val required = mapOf(
            "com.comscore.Analytics" to setOf(
                "start", "notifyEnterForeground", "notifyExitForeground", "notifyUxActive", "notifyUxInactive",
                "notifyViewEvent", "notifyHiddenEvent", "notifyDistributedContentViewEvent", "flushOfflineCache",
            ),
            "com.comscore.Configuration" to setOf("isEnabled"),
            "com.comscore.streaming.StreamingAnalytics" to setOf(
                "createPlaybackSession", "loopPlaybackSession", "setMetadata", "startFromDvrWindowOffset",
                "startFromPosition",
            ),
        )
        return listOf(DynamicTest.dynamicTest("Twitch Comscore") {
            openApk(apk).use { bridge ->
                for ((className, names) in required) {
                    val methods = bridge.getClassData(className)?.methods.orEmpty()
                    for (name in names) {
                        assertTrue(methods.any { it.name == name && !Modifier.isAbstract(it.modifiers) }, "$className.$name")
                    }
                }
            }
        })
    }

    @TestFactory
    fun localMatchers(): List<DynamicTest> {
        val inputs = File("binaries/.port48")
        if (!inputs.isDirectory) return emptyList()
        val checks = mapOf(
            "com.miui.notes" to ("device.DevicePatchesKt" to listOf("miuiNotesOneTrackInit")),
            "com.miui.screenrecorder" to ("device.DevicePatchesKt" to listOf("screenRecorderFrameRateSetup")),
            "com.x8bit.bitwarden" to ("tools.ToolsPatchesKt" to listOf("bitwardenTypefaceResourceLoaders")),
            "com.miui.mediaeditor" to ("xiaomi.XiaomiPatchesKt" to listOf("mediaEditorPushSetup")),
            "com.android.calendar" to ("xiaomi.XiaomiPatchesKt" to listOf("calendarOneTrackSetup")),
            "ai.x.grok" to ("social.SocialPatchesKt" to listOf("grokEvents", "hightouchQueue")),
            "com.deepseek.chat" to ("social.SocialPatchesKt" to listOf(
                "unitMarker", "monitorInit", "sendEvents", "automaticCheck",
            )),
            "com.alibaba.aliexpresshd" to ("media.MediaPatchesKt" to listOf(
                "trackerTargets", "promotionTargets", "splashTargets",
            )),
            "com.anthropic.claude" to ("a.GroupAPatchesKt" to listOf("claudeSentryDsnWriters")),
            "com.google.android.apps.translate" to ("google.GooglePatchesKt" to listOf(
                "translateClearcutCaller", "translateLogSampler",
            )),
            "com.github.android" to ("b.GroupBPatchesKt" to listOf("githubAnalyticsSwitchReaders")),
            "com.google.android.apps.docs" to ("b.GroupBPatchesKt" to listOf("driveGeminiBooleanReaders")),
            "com.whatsapp" to ("c.PortedCommunityPatchesKt" to listOf("waTypingMethods")),
            "com.sina.weibo" to ("c.PortedCommunityPatchesKt" to listOf(
                "weiboFeedAdMethods", "weiboSearchAdMethods",
                "weiboSplashMethods", "weiboSupergroupMethods",
            )),
        )
        return checks.mapNotNull { (pkg, target) ->
            val apk = inputs.resolve("$pkg.apk")
            if (!apk.isFile) return@mapNotNull null
            DynamicTest.dynamicTest(pkg) {
                val owner = Class.forName("io.github.nexalloy.community.ported.${target.first}")
                openApk(apk).use { bridge ->
                    for (name in target.second) {
                        val field = owner.getDeclaredField(name).apply { isAccessible = true }
                        @Suppress("UNCHECKED_CAST")
                        val matches = (field.get(null) as FindMethodListFunc).invoke(bridge)
                        if (target.first.startsWith("device.") || target.first.startsWith("xiaomi.") || pkg in setOf(
                                "com.alibaba.aliexpresshd", "com.anthropic.claude", "com.deepseek.chat", "ai.x.grok",
                                "com.google.android.apps.translate",
                            )) {
                            assertEquals(1, matches.size, name)
                        }
                        println("$pkg $name matched ${matches.size}")
                        assertTrue(matches.isNotEmpty() && matches.none { Modifier.isAbstract(it.modifiers) }, name)
                    }
                }
            }
        }
    }
}
