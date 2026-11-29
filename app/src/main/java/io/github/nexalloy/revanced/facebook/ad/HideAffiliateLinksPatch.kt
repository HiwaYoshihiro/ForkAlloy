package io.github.nexalloy.revanced.facebook.ad

import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

private val SHOP_CTAS = setOf("AFFILIATE_BANNER", "AFFILIATE_EYEBROW", "PRODUCT_TAGGING", "PRODUCT_TAGGING_V2", "STOREFRONT", "SHOP_SIMILAR")

val HideAffiliateLinks = patch(
    name = "Hide affiliate product links",
    description = "Removes the shopping cards that affiliate links add to reels, feed posts and comments, " +
        "plus Shop now cards on reels. The \"Commission eligible\" label stays.",
) {
    // Four independent surfaces. In 588 the comment card and the CTA filter lost their anchors,
    // so these are applied one at a time and the two that still resolve keep working.
    layer("fb:affiliate-reel-card") {
        ::affiliateReelCardCheckFingerprint.hookMethod { after { param -> if (param.result == true) param.result = false } }
    }
    layer("fb:affiliate-footer-id") {
        ::affiliateFooterIdFingerprint.hookMethod { after { param -> param.result = null } }
    }
    // 588 registers the floating CTA plugins in one switch instead of giving each a reader, so the
    // card is turned off at the gate that decides whether its plugin runs at all.
    layer("fb:affiliate-comment-card") {
        val names = ::affiliatePluginNameFingerprint.method.apply { isAccessible = true }
        val gate = ::affiliateCommentCardFingerprint.method
        val index = (0..31).firstOrNull { i ->
            runCatching { names.invoke(null, i) as? String }.getOrNull() == FLOATING_CARD_PLUGIN
        } ?: error("affiliate plugin is not in the CTA registry")
        gate.hookMethod {
            after { param ->
                if (param.args.getOrNull(2) == index && param.result == true) param.result = false
            }
        }
    }
    // 588 asks per CTA instead of filtering a list, so answer that question for the shop kinds.
    layer("fb:affiliate-cta-filter") {
        ::affiliateCtaFilterFingerprint.hookMethod {
            after { param ->
                val kind = param.args.firstOrNull() as? Enum<*> ?: return@after
                if (kind.name in SHOP_CTAS && param.result == false) param.result = true
            }
        }
    }
}
