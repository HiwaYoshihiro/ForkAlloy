package io.github.nexalloy.revanced.instagram.story

import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.revanced.shared.metaMediaClass
import io.github.nexalloy.revanced.shared.metaPojoFieldOrNull
import io.github.nexalloy.revanced.shared.metaSerializerField
import io.github.nexalloy.revanced.shared.metaSerializerFieldOrNull
import io.github.nexalloy.revanced.shared.metaUserClass
import io.github.nexalloy.revanced.shared.pandoGetterOrNull
import io.github.nexalloy.revanced.shared.usesSerializedField
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.FieldUsingType
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

private const val REEL_ITEM = "com.instagram.model.reels.ReelItem"
private const val SHARE_TYPE = "com.instagram.pendingmedia.model.constants.ShareType"
private const val BIND_MEDIA = "ReelViewerItemBinder.bindMedia"

val storyBindMethodsFingerprint = findMethodListDirect {
    findMethod { matcher { usingEqStrings(BIND_MEDIA) } }
}

val storyPageItemFieldFingerprint = findFieldDirect {
    storyBindMethodsFingerprint().flatMap { m ->
        m.usingFields.filter { it.usingType == FieldUsingType.Write && it.field.typeName == REEL_ITEM }.map { it.field }
    }.distinctBy { it.descriptor }.single()
}

val storyUserClassFingerprint = findClassDirect { metaUserClass() }

val storyMediaPojoFieldFingerprint = findFieldDirect {
    metaPojoFieldOrNull(metaMediaClass().name) ?: error("Media POJO field not found")
}

val storyUserPojoFieldFingerprint = findFieldDirect {
    metaPojoFieldOrNull(metaUserClass().name) ?: error("User POJO field not found")
}

val mediaReelMentionsFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "reel_mentions", "java.util.List")
}

val userFullNameFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaUserClass().name)?.typeName ?: error("User POJO not found")
    metaSerializerField(pojo, "full_name", "java.lang.String")
}

val userProfilePicFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaUserClass().name)?.typeName ?: error("User POJO not found")
    metaSerializerFieldOrNull(pojo, "profile_pic_url", "com.instagram.common.typedurl.ImageUrl")
        ?: metaSerializerField(pojo, "profile_pic_url", null)
}

val mediaReelMentionsGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaMediaClass().name, "reel_mentions", "java.util.List") ?: usesSerializedField(mediaReelMentionsFieldFingerprint())
}

val userFullNameGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaUserClass().name, "full_name", "java.lang.String") ?: usesSerializedField(userFullNameFieldFingerprint())
}

val userProfilePicGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaUserClass().name, "profile_pic_url", null) ?: usesSerializedField(userProfilePicFieldFingerprint())
}

private fun DexKitBridge.highQualityPrefReaders(): List<MethodData> {
    val direct = findMethod {
        matcher {
            returnType = "boolean"
            paramCount = 1
            usingEqStrings("high_quality_media_upload")
            addInvoke { name = "getInt"; paramTypes("java.lang.String", "int") }
        }
    }.filter { Modifier.isStatic(it.modifiers) }
    if (direct.isNotEmpty()) return direct.distinctBy { it.descriptor }

    // Legacy builds keep the key inside an obfuscated string container referenced by the pref reader.
    val containers = findMethod { matcher { usingEqStrings("high_quality_media_upload") } }
    return containers.flatMap { container ->
        findMethod {
            matcher {
                returnType = "boolean"
                paramCount = 1
                addInvoke(container.descriptor)
                addInvoke { name = "getInt"; paramTypes("java.lang.String", "int") }
            }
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
