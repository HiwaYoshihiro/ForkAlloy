package io.github.nexalloy.revanced.zalo.features

import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

/**
 * Zalo ships a floating-chat ("bubble chat") entry point that its own server config hides in most
 * regions. The gate is a single config read:
 *
 *   `if (getInt("features@bubble_chat@hide_entry_point") != 1) { ...show entry point... }`
 *
 * Answering `0` puts the entry back. Zalo still decides at runtime whether the floating window can
 * actually be shown — notification permission and the OS overlay rules apply exactly as they do
 * with the entry point Zalo itself exposes in supported regions. This restores an entry point; it
 * does not grant a permission.
 */
val EnableBubbleChat = patch(
    name = "Enable bubble chat",
    description = "Restores Zalo's floating-chat (bubble chat) entry point, which the server " +
        "config hides in most regions. The floating window still requires notification and " +
        "overlay permission, so the system may ask before it appears.",
) {
    ::zaloSingleArgIntConfigGetterFingerprint.hookMethod {
        before { param ->
            val key = param.args.getOrNull(0) as? String ?: return@before
            if (key == ZaloFeatureKeys.HIDE_BUBBLE_CHAT_ENTRY) {
                param.result = 0
            }
        }
    }
}

/**
 * `zalo_cloud@zcloud_basic@enable` gates Zalo Cloud, the paid storage tier, at
 *
 *   `if (getInt("zalo_cloud@zcloud_basic@enable", 0) == 1) { ...enable... }`
 *
 * Answering `1` makes the client treat the tier as enabled. What that buys is real but bounded: the
 * Cloud screens and quota UI become reachable instead of the upsell. Uploading beyond the free
 * quota is still the server's decision and will still be refused, so this is not a way to get paid
 * storage for free — it removes the client-side block in front of the feature.
 */
val EnableZCloud = patch(
    name = "Enable Zalo Cloud",
    description = "Makes Zalo treat the Zalo Cloud storage tier as enabled, so the Cloud screens " +
        "and quota UI are reachable instead of the upgrade prompt. Quota is still enforced by " +
        "Zalo's server, so this does not grant storage you have not paid for.",
) {
    ::zaloDefaultedIntConfigGetterFingerprint.hookMethod {
        before { param ->
            val key = param.args.getOrNull(0) as? String ?: return@before
            if (key == ZaloFeatureKeys.ZCLOUD_BASIC_ENABLE) {
                param.result = 1
            }
        }
    }
}
