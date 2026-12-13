package io.github.nexalloy.revanced.instagram.tracking

import android.content.ClipData
import android.content.ClipboardManager
import app.morphe.extension.shared.Logger
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.tracking.UrlSanitizer

private val INSTAGRAM_TRACKING_PARAMS = setOf("igsh", "igshid", "igsi", "ig_rid", "utm_source", "story_media_id")

internal fun sanitizeInstagramText(text: String): String =
    UrlSanitizer.cleanText(text, hostContains = "instagram.com/", trackingKeys = INSTAGRAM_TRACKING_PARAMS)

val SanitizeTrackingLinks = patch(
    name = "Sanitize tracking links",
    description = "Removes tracking parameters from Instagram links when copying.",
) {
    ClipboardManager::class.java.getDeclaredMethod("setPrimaryClip", ClipData::class.java).hookMethod {
        before { param ->
            val clipData = param.args[0] as? ClipData ?: return@before
            if (clipData.itemCount == 0) return@before

            val text = clipData.getItemAt(0)?.text?.toString() ?: return@before
            if (!text.contains("instagram.com/", ignoreCase = true)) return@before

            val sanitized = sanitizeInstagramText(text)
            if (sanitized != text) {
                Logger.printDebug { "Sanitize tracking link: $sanitized" }
                param.args[0] = ClipData.newPlainText(clipData.description?.label ?: "URL", sanitized)
            }
        }
    }
}
