package io.github.nexalloy

import io.github.nexalloy.community.ported.a.groupAPatches
import io.github.nexalloy.community.ported.b.groupBPatches
import io.github.nexalloy.community.ported.c.groupCPatches
import io.github.nexalloy.community.ported.device.devicePatches
import io.github.nexalloy.community.ported.google.googlePatches
import io.github.nexalloy.community.ported.media.mediaPatches
import io.github.nexalloy.community.ported.social.socialPatches
import io.github.nexalloy.community.ported.tools.toolsPatches
import io.github.nexalloy.community.ported.xiaomi.xiaomiPatches

internal fun portedPatchesForPackage(packageName: String): Array<Patch> = buildList {
    addAll(groupAPatches(packageName))
    addAll(groupBPatches(packageName))
    addAll(groupCPatches(packageName))
    addAll(devicePatches(packageName))
    addAll(googlePatches(packageName))
    addAll(mediaPatches(packageName))
    addAll(socialPatches(packageName))
    addAll(toolsPatches(packageName))
    addAll(xiaomiPatches(packageName))
}.toTypedArray()
