package io.github.nexalloy.revanced.instagram.story

import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.FieldUsingType
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

private const val REEL_ITEM = "com.instagram.model.reels.ReelItem"
private const val MEDIA = "com.instagram.feed.media.Media"
private const val USER = "com.instagram.user.model.User"
private const val SHARE_TYPE = "com.instagram.pendingmedia.model.constants.ShareType"
private const val BIND_MEDIA = "ReelViewerItemBinder.bindMedia"

private fun DexKitBridge.pandoGetter(type: String, field: String, returns: String?): MethodData = findMethod {
    matcher {
        declaredClass(type)
        paramCount = 0
        if (returns != null) returnType = returns
        usingNumbers(field.hashCode())
    }
}.single { !Modifier.isStatic(it.modifiers) && '.' in it.returnTypeName }

val storyBindMethodsFingerprint = findMethodListDirect {
    findMethod { matcher { usingEqStrings(BIND_MEDIA) } }
}

val storyPageItemFieldFingerprint = findFieldDirect {
    storyBindMethodsFingerprint().flatMap { m ->
        m.usingFields.filter { it.usingType == FieldUsingType.Write && it.field.typeName == REEL_ITEM }.map { it.field }
    }.distinctBy { it.descriptor }.single()
}

val mediaReelMentionsGetterFingerprint = findMethodDirect { pandoGetter(MEDIA, "reel_mentions", "java.util.List") }

val userFullNameGetterFingerprint = findMethodDirect { pandoGetter(USER, "full_name", "java.lang.String") }

val userProfilePicGetterFingerprint = findMethodDirect { pandoGetter(USER, "profile_pic_url", null) }

private fun DexKitBridge.highQualityPrefReaders(): List<MethodData> {
    // The literal now lives in the obfuscated string container, so the pref reader is the method
    // that calls into that container and reads an int back, not the method that owns the text.
    val container = findMethod { matcher { usingEqStrings("high_quality_media_upload") } }.single()
    return findMethod {
        matcher {
            returnType = "boolean"
            paramCount = 1
            addInvoke(container.descriptor)
            addInvoke { name = "getInt"; paramTypes("java.lang.String", "int") }
        }
    }.filter { Modifier.isStatic(it.modifiers) }.distinctBy { it.descriptor }
}

/**
 * The gate that decides "upload this one at full quality". It is the method that reads the
 * high-quality pref *and* maps the share type, so it cannot be confused with the six other
 * booleans on the same class that only re-check each other.
 */
val uploadHighQualityCheckFingerprint = findMethodDirect {
    val readers = highQualityPrefReaders().map { it.descriptor }.toSet()
    check(readers.isNotEmpty()) { "no high_quality_media_upload pref reader" }

    val shareTypeOwners = findClass {
        matcher { addField { type = SHARE_TYPE } }
    }.map { it.name }.toSet()

    val shareTypeOrdinal = findMethod {
        matcher {
            returnType = "int"
            paramCount = 1
            addUsingField { type = SHARE_TYPE }
        }
    }.filter { Modifier.isStatic(it.modifiers) }.map { it.descriptor }.toSet()

    val candidates = findMethod {
        matcher {
            returnType = "boolean"
            paramCount = 0
        }
    }.filter { m ->
        val owner = m.declaredClass ?: return@filter false
        !Modifier.isStatic(m.modifiers) &&
            owner.name in shareTypeOwners &&
            owner.fields.count { !Modifier.isStatic(it.modifiers) && it.typeName == SHARE_TYPE } == 1 &&
            runCatching { m.instructions }.getOrNull().orEmpty().mapNotNull { it.methodRef }.let { refs ->
                refs.any { it.descriptor in readers } && refs.any { it.descriptor in shareTypeOrdinal }
            }
    }

    candidates.singleOrNull() ?: error("expected one full-quality upload check, found ${candidates.size}")
}
