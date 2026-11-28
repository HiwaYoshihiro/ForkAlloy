package io.github.nexalloy.revanced.zalo.download

import io.github.nexalloy.morphe.findMethodDirect
import java.lang.reflect.Modifier

private const val MENU_VIEW = "com.zing.zalo.social.features.menu_feed.BottomSheetMenuView"

/**
 * The menu-item factory, found by shape instead of by caller.
 *
 * Zalo builds bottom-sheet rows through one static helper that takes ten arguments and a
 * Drawable. Nothing about that shape is obfuscated, so it survives renaming: an app-wide
 * scan finds exactly one method matching it.
 */
val menuItemFactoryFingerprint = findMethodDirect {
    findMethod {
        matcher {
            modifiers(Modifier.STATIC)
            paramCount = 10
        }
    }.single { m ->
        "android.graphics.drawable.Drawable" in m.paramTypeNames && m.returnTypeName != "void"
    }
}

/**
 * The story/feed menu builder: the only single-argument method in the factory's caller
 * class that returns a List.
 *
 * This used to be anchored on the string `dataStoryViewFull`, which Zalo removed in 26.11
 * along with `BottomSheetMenuBundleDataStoryViewFull`. Deriving it from the factory keeps
 * the fingerprint working as long as the factory exists.
 *
 * The single argument is a context holder — the patch reaches the story payload through it
 * with `ZaloModel.valueOfType(...)` and `ZaloModel.reachable(...)`.
 */
val storyMenuBuilderFingerprint = findMethodDirect {
    val factory = menuItemFactoryFingerprint().descriptor
    findMethod {
        matcher {
            returnType = "java.util.List"
            paramCount = 1
        }
    }.single { m -> m.invokes.any { it.descriptor == factory } }
}

val menuItemClickFingerprint = findMethodDirect {
    val item = menuItemFactoryFingerprint().returnTypeName
    findMethod { matcher { declaredClass(MENU_VIEW); paramTypes(item); returnType = "void" } }.single()
}

val storyJsonFingerprint = findMethodDirect {
    findMethod {
        matcher { usingStrings("urlHls", "serverFileId", "delayTime"); returnType = "org.json.JSONObject"; paramCount = 0 }
    }.single { !Modifier.isStatic(it.modifiers) }
}

const val PHOTO_DOWNLOAD_ID = 0x17
const val VIDEO_DOWNLOAD_ID = 0x1c

val viewfullMenuFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass(MENU_VIEW)
            paramTypes("android.os.Bundle")
            returnType = "void"
            usingStrings("EXTRA_BUNDLE_DATA", "hiddenAreaHeight")
            usingNumbers(PHOTO_DOWNLOAD_ID, VIDEO_DOWNLOAD_ID)
        }
    }.single()
}

val feedJsonFingerprint = findMethodDirect {
    findMethod {
        matcher { usingStrings("fid", "ftype", "feed_title", "content"); returnType = "org.json.JSONObject"; paramCount = 0 }
    }.single { !Modifier.isStatic(it.modifiers) }
}

