package io.github.nexalloy.revanced.instagram.ghost

import io.github.nexalloy.patch
import io.github.nexalloy.revanced.shared.tigon.TigonRequestHook
import io.github.nexalloy.revanced.shared.tigon.addTigonRequestRule

val GhostInterceptor = patch(
    name = "Ghost interceptor",
    description = "Blocks ghost mode network requests via TigonServiceLayer (screenshot, view once, story seen).",
) {
    addTigonRequestRule("GhostInterceptor") { _, path ->
        val normalized = if (path.endsWith('/')) path else "$path/"
        normalized.endsWith("/screenshot/") ||
            normalized.endsWith("/ephemeral_screenshot/") ||
            normalized.endsWith("/item_replayed/") ||
            (normalized.contains("/direct") && normalized.endsWith("/item_seen/")) ||
            normalized.contains("/api/v2/media/seen/")
    }
    dependsOn(TigonRequestHook)
}
