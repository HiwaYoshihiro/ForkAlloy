package io.github.nexalloy.revanced.instagram.time

import io.github.nexalloy.patch
import io.github.nexalloy.revanced.instagram.download.MediaDownloadCore

/**
 * Not available on this Instagram build, and the patch says so instead of pretending.
 *
 * Two designs have now been tried against 457 and both were measured, not guessed:
 *
 * 1. The old one appended a component to the caption column. The Compose source-information
 *    strings it anchored on (`_ClipsTitleAndSubtitleComponent_render`,
 *    `_CyclicSubtitleWithIconComponent_render`) do not exist in this build.
 * 2. This one swapped the caption's text provider on the component builder that still takes the
 *    `Media` (`X.0Akr.A0R`). The patch applied, the provider lookup was correct - and the hook
 *    never fired once while scrolling Reels, which says that builder is not the path Compose
 *    draws the caption through any more.
 *
 * What is left is the Compose tree itself, and every string that used to identify it is gone. That
 * needs a different kind of hook (finding the live text node at draw time) rather than another
 * anchor, so it stays off until there is one. The feed and story versions of this patch work.
 */
val ShowReelTime = patch(
    name = "Show a reel's exact time",
    description = "Adds the date and time a reel was posted under the author's name. " +
        "Not available on this Instagram build - use \"Show a post's exact time\" for the feed.",
) {
    dependsOn(MediaDownloadCore)
    error(
        "Reel captions are drawn by Compose in this build and the component the patch used to " +
            "extend is no longer on that path. Use \"Show a post's exact time\" for the feed."
    )
}
