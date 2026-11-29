package io.github.nexalloy.revanced.threads.download

import io.github.nexalloy.patch

/**
 * Not available on this Threads build, and the patch says so instead of pretending.
 *
 * Three designs have been measured against 457, not guessed:
 *
 * 1. The old one hooked the menu builder, mapped icon ids to rows and injected a row of its own.
 *    The three Compose source-information strings it anchored on are gone from this build.
 * 2. Taking the sheet apart by shape - the row renderer, its icon helper, its palette - found the
 *    row, then hit two classes that build the same icon spec, then found nothing once the helper
 *    was pinned to the row's own class. The obfuscated names shift between builds faster than a
 *    shape query can be trusted.
 * 3. Drawing the row from inside the shared row composable needs the sheet's own `Composer`, and
 *    nothing reliable identifies that object from the outside.
 *
 * What is left is the Compose tree, and Threads deletes the strings that used to identify it. That
 * needs a different kind of hook - finding the live text node at draw time - rather than another
 * anchor. Until there is one, this stays off rather than shipping a row that may not draw.
 */
val SaveVideos = patch(
    name = "Save videos",
    description = "Adds Save video to a post's menu when the post has a video. " +
        "Not available on this Threads build - the sheet is drawn by Compose and its anchors were " +
        "removed.",
) {
    error(
        "Threads draws this sheet with Compose and no anchor in this build identifies it. " +
            "Disable this patch until the text node itself can be hooked."
    )
}
