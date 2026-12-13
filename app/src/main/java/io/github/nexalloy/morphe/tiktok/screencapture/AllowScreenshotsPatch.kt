package io.github.nexalloy.morphe.tiktok.screencapture

import de.robv.android.xposed.XC_MethodReplacement
import io.github.nexalloy.findClassOrNull
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.tiktok.shared.realMatches
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.screencapture.WindowFlagSecureHook

private const val PAID_LIVE_COURSE_SETTING =
    "com.bytedance.android.livesdk.comp.api.pcs.data.setting.LivePcsCourseVideoAntiScreenshotSetting"

val AllowScreenshots = patch(
    name = "Allow screenshots everywhere",
    description = "Takes FLAG_SECURE off every TikTok window so screenshots and screen recordings " +
        "work on protected screens too (paid LIVE, payment and verification pages, ...), and " +
        "lifts the Circle to Search block on the feed.",
) {
    WindowFlagSecureHook.install(
        hookSetAttributes = true,
        hookWindowManagerImpl = true,
    )


    run {
        val setting = PAID_LIVE_COURSE_SETTING.findClassOrNull(classLoader) ?: error("$PAID_LIVE_COURSE_SETTING not found")
        setting.getDeclaredMethod("getValue").hookMethod(XC_MethodReplacement.returnConstant(false))
    }

    run {
        val getters = ::circleSearchBlockSettingFingerprints.dexMethodList.realMatches()
        check(getters.isNotEmpty()) { "circle_search_block setting not found" }
        getters.forEach { getter ->
            getter.toMethod().hookMethod {
                after { param ->
                    if (param.result is Int && param.result != 0) param.result = 0
                }
            }
        }
    }

}
