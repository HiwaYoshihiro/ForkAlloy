package io.github.nexalloy.community.ported.google

import io.github.nexalloy.Patch
import io.github.nexalloy.community.ported.hideViews
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

internal fun googlePatches(packageName: String): Array<Patch> = when (packageName) {
    "com.android.chrome" -> arrayOf(hideChromeSignInPromos(packageName))
    "com.google.android.apps.magazines" -> arrayOf(hideGoogleNewsAdCreatives(packageName))
    "com.google.android.apps.chromecast.app" -> arrayOf(hideNestAwarePromotion(packageName))
    "com.google.android.apps.translate" -> arrayOf(disableTranslateTelemetry())
    else -> emptyArray()
}

// bearinmindcat/morphe-patches TranslateRemoveTelemetryPatch, Clearcut layer.
// The manifest and survey-network layers are build-time changes. Translate's
// Clearcut caller still asks its sampler whether to upload; force that decision
// to NO_UPLOAD while keeping the queue and callback machinery intact.
private val translateClearcutCaller = findMethodListDirect {
    findMethod {
        matcher {
            usingEqStrings("The event was not logged due to sampling.")
            usingStrings("ClearcutLoggerApiImpl")
            returnType = "void"
            paramCount = 1
        }
    }.filter { method ->
        if (Modifier.isAbstract(method.modifiers)) return@filter false
        val code = method.instructions
        code.indices.any { index ->
            val call = code[index].methodRef ?: return@any false
            call.returnTypeName == "boolean" && call.paramCount == 0 &&
                code.subList(maxOf(0, index - 4), index).any {
                    it.fieldRef?.typeName == call.declaredClassName
                }
        }
    }
}

private val translateLogSampler = findMethodListDirect {
    val caller = translateClearcutCaller().singleOrNull() ?: return@findMethodListDirect emptyList()
    val call = caller.instructions.firstOrNull {
        val ref = it.methodRef
        ref != null && ref.returnTypeName == "boolean" && ref.paramCount == 0 &&
            !ref.declaredClassName.startsWith("java.")
    }?.methodRef ?: return@findMethodListDirect emptyList()
    getClassData(call.declaredClassName)?.methods?.filter {
        it.name == call.name && it.returnTypeName == "boolean" && it.paramCount == 0 &&
            !Modifier.isAbstract(it.modifiers)
    }.orEmpty()
}

private fun disableTranslateTelemetry() = patch(
    name = "Limit Clearcut telemetry",
    description = "Marks Google Translate's Clearcut log events as dropped by sampling before they upload.",
    use = false,
) {
    check(::translateClearcutCaller.dexMethodList.size == 1) { "Google Translate Clearcut sender changed" }
    val sampler = ::translateLogSampler.dexMethodList
    check(sampler.size == 1) { "Google Translate Clearcut sampler changed" }
    sampler.forEach { method ->
        method.hookMethod {
            before { it.result = false }
        }
    }
}

private fun hideChromeSignInPromos(packageName: String) = patch(
    name = "Hide sign-in promos",
    description = "Hides Chrome's account sign-in promotion cards while leaving account controls available.",
    use = false,
) {
    hideViews(
        packageName,
        setOf(
            "account_menu_promo_card",
            "signin_promo_view_container",
            "signin_promo_view_container_stub",
            "autofill_and_passwords_signin_promo",
        ),
    )
}

private fun hideGoogleNewsAdCreatives(packageName: String) = patch(
    name = "Hide sponsored creatives",
    description = "Hides Google News ad creative and sponsored-label views when they appear in the feed.",
    use = false,
) {
    hideViews(packageName, setOf("li_ad_creative", "li_ad_label_container", "li_ad_label"))
}

private fun hideNestAwarePromotion(packageName: String) = patch(
    name = "Hide Nest Aware banner",
    description = "Hides Google Home's Nest Aware promotion banner in camera history.",
    use = false,
) {
    hideViews(packageName, setOf("history_item_promotion_banner"))
}
