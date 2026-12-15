package io.github.nexalloy.revanced.instagram.download

import io.github.nexalloy.AllowAbstract
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.revanced.shared.metaMediaClass
import io.github.nexalloy.revanced.shared.metaPojoFieldOrNull
import io.github.nexalloy.revanced.shared.metaSerializerField
import io.github.nexalloy.revanced.shared.metaUserClass
import io.github.nexalloy.revanced.shared.metaUserUsernameGetter
import io.github.nexalloy.revanced.shared.pandoGetterOrNull
import io.github.nexalloy.revanced.shared.usesSerializedField
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.enums.StringMatchType
import org.luckypray.dexkit.result.ClassData
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

internal const val MEDIA_CLASS = "com.instagram.feed.media.Media"
internal const val MEDIA_EXT_CLASS = "com.instagram.feed.media.MediaExtKt"
internal const val USER_CLASS = "com.instagram.user.model.User"
internal const val REEL_ITEM_CLASS = "com.instagram.model.reels.ReelItem"
internal const val VIDEO_URL_CLASS = "com.instagram.model.mediasize.VideoUrlImpl"
internal const val IMAGE_INFO_CLASS = "com.instagram.model.mediasize.ImageInfo"
internal const val EXTENDED_IMAGE_URL_CLASS = "com.instagram.model.mediasize.ExtendedImageUrl"
internal const val IMAGE_URL_CLASS = "com.instagram.common.typedurl.ImageUrl"
internal const val MEDIA_OPTION_CLASS = "com.instagram.feed.media.mediaoption.MediaOption\$Option"
internal const val QUICKSNAP_VM_CLASS = "com.instagram.quicksnap.camera.domain.QuickSnapCameraViewModel"
private const val QUICKSNAP_VIEWER_PACKAGE = "com.instagram.quicksnap.viewer.compose"

private const val CONTEXT = "android.content.Context"
private const val STRING = "java.lang.String"
private const val CHAR_SEQUENCE = "java.lang.CharSequence"
private const val DISMISS_LISTENER = "android.content.DialogInterface\$OnDismissListener"
private const val BITMAP = "android.graphics.Bitmap"
private const val FUNCTION1 = "kotlin.jvm.functions.Function1"

private fun DexKitBridge.alwaysMatches(): List<MethodData> =
    findMethod {
        matcher {
            declaredClass(metaMediaClass().name)
            name = "<init>"
        }
    }

internal fun isAnchor(declaringClassName: String, isConstructor: Boolean, mediaClassName: String = MEDIA_CLASS): Boolean =
    isConstructor && (declaringClassName == mediaClassName || declaringClassName == MEDIA_CLASS)

private fun DexKitBridge.classNamed(name: String): ClassData? =
    findClass { matcher { className(name) } }.firstOrNull()

private fun DexKitBridge.userClassName(): String = metaUserClass().name

val mediaClassFingerprint = findClassDirect { metaMediaClass() }

val userClassFingerprint = findClassDirect { metaUserClass() }

val mediaPojoFieldFingerprint = findFieldDirect {
    metaPojoFieldOrNull(metaMediaClass().name) ?: error("Media POJO field not found")
}

val mediaVideoVersionsFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "video_versions", "java.util.List")
}

val mediaCarouselFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "carousel_media", "java.util.List")
}

val mediaImageInfoFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "image_versions2", IMAGE_INFO_CLASS)
}

val mediaAuthorFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "user", metaUserClass().name)
}

val mediaDashManifestFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "video_dash_manifest", STRING)
}

val mediaMusicMetadataFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "music_metadata", null)
}

val mediaClipsMetadataFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "clips_metadata", null)
}

val videoUrlConstructorFingerprint = findMethodDirect {
    // The constructor now fetches its error message from a string pool.
    val model = findMethod {
        matcher {
            declaredClass = VIDEO_URL_CLASS
            name = "<init>"
            paramTypes(STRING, "int", "int", "int", STRING)
        }
    }.singleOrNull()
    if (model != null) return@findMethodDirect model
    findMethod {
        matcher {
            name = "<init>"
            usingStrings(listOf("VideoUrl object with null url"), StringMatchType.Contains)
        }
    }.single()
}

val videoVersionsGetterMethods = findMethodListDirect {
    alwaysMatches() + findMethod {
        matcher {
            paramCount = 0
            returnType = "java.util.List"
            usingEqStrings("video_versions")
        }
    }
}

val carouselMediaGetterMethods = findMethodListDirect {
    alwaysMatches() + findMethod {
        matcher {
            paramCount = 0
            returnType = "java.util.List"
            usingEqStrings("carousel_media")
        }
    }
}

val isVideoMethods = findMethodListDirect {
    val mediaClassName = metaMediaClass().name
    alwaysMatches() + findMethod {
        matcher {
            returnType = "void"
            usingStrings("asl_session_id", "is_video", "is_carousel")
        }
    }.mapNotNull { wrapper ->
        var lastMediaFlag: MethodData? = null
        var picked: MethodData? = null
        for (insn in wrapper.instructions) {
            val invoked = insn.methodRef
            if (invoked != null && invoked.paramCount == 0 && invoked.returnTypeName == "boolean" &&
                invoked.declaredClassName == mediaClassName
            ) {
                lastMediaFlag = invoked
            } else if (insn.string == "is_video") {
                picked = lastMediaFlag
                break
            }
        }
        picked
    }.distinctBy { it.descriptor }
}

val mediaImageInfoGetterMethods = findMethodListDirect {
    val mediaClassName = metaMediaClass().name
    val static = findMethod {
        matcher {
            paramTypes(mediaClassName)
            returnType = IMAGE_INFO_CLASS
        }
    }
    val instance = findMethod {
        matcher {
            declaredClass(mediaClassName)
            paramCount = 0
            returnType = IMAGE_INFO_CLASS
        }
    }
    alwaysMatches() + (static + instance).distinctBy { it.descriptor }
}

val mediaScreenImageMethods = findMethodListDirect {
    val mediaClassName = metaMediaClass().name
    alwaysMatches() + listOf(EXTENDED_IMAGE_URL_CLASS, STRING).flatMap { ret ->
        findMethod {
            matcher {
                declaredClass(MEDIA_EXT_CLASS)
                paramTypes(CONTEXT, mediaClassName)
                returnType = ret
            }
        }
    }
}

val userClassAnchorMethods = findMethodListDirect {
    alwaysMatches() + findMethod {
        matcher { usingStrings("username_missing_during_update") }
    }
}

val userUsernameGetterMethods = findMethodListDirect {
    val userClassName = userClassName()
    val readsFullName = findMethod {
        matcher {
            declaredClass(userClassName)
            returnType = STRING
            paramCount = 0
            usingNumbers(-265713450, "full_name".hashCode())
        }
    }.map { it.descriptor }.toSet()

    val pando = findMethod {
        matcher {
            declaredClass(userClassName)
            returnType = STRING
            paramCount = 0
            usingNumbers(-265713450)
        }
    }.sortedBy { it.descriptor in readsFullName }
    alwaysMatches() + pando.ifEmpty { listOf(metaUserUsernameGetter(userClassName)) }
}

val mediaAuthorGetterMethods = findMethodListDirect {
    val mediaClassName = metaMediaClass().name
    val userClassName = userClassName()
    alwaysMatches() + findMethod {
        matcher {
            declaredClass(mediaClassName)
            paramCount = 0
            returnType = userClassName
            usingNumbers(3599307)
        }
    }
}

val postMenuCreatorVoidMethods = findMethodListDirect {
    val anchor = alwaysMatches()
    val creator = findClass {
        matcher { usingStrings("MediaOptionsOverflowMenuCreator") }
    }.firstOrNull()?.name ?: return@findMethodListDirect anchor

    anchor + findMethod {
        matcher {
            declaredClass(creator)
            returnType = "void"
        }
    }
}

val postOptionClickMethods = findMethodListDirect {
    alwaysMatches() + findMethod {
        matcher {
            returnType = "void"
            paramTypes(MEDIA_OPTION_CLASS)
        }
    }
}

val postMenuAllowlistMethods = findMethodListDirect {
    val option = "L${MEDIA_OPTION_CLASS.replace('.', '/')};"
    alwaysMatches() + findMethod {
        matcher {
            paramTypes("boolean")
            returnType = "java.util.List"
            addUsingField("$option->REPORT:$option")
            addUsingField("$option->HIDE_OPTIONS:$option")
            addUsingField("$option->GEN_AI_INFO:$option")
        }
    }
}

val reelOptionsListBuilderMethods = findMethodListDirect {
    val option = "L${MEDIA_OPTION_CLASS.replace('.', '/')};"
    alwaysMatches() + findMethod {
        matcher {
            returnType = "java.util.ArrayList"
            addUsingField("$option->PLAYBACK_CONTROLS:$option")
            addUsingField("$option->UNSAVE:$option")
        }
    }
}

private const val STORY_OPTIONS_ANCHOR = "[INTERNAL] Pause Playback"

private fun DexKitBridge.storyOptionsOwners(): List<ClassData> =
    findMethod { matcher { usingStrings(STORY_OPTIONS_ANCHOR) } }
        .mapNotNull { it.declaredClass }
        .distinctBy { it.name }

val storyOptionBuilderMethods = findMethodListDirect {
    alwaysMatches() + storyOptionsOwners().flatMap { owner ->
        owner.methods.filter { m ->
            if (m.isConstructor || m.isStaticInitializer) return@filter false
            when (m.returnTypeName) {
                "$CHAR_SEQUENCE[]" -> true
                "java.util.ArrayList" ->
                    Modifier.isStatic(m.modifiers) && m.paramTypeNames.firstOrNull() == owner.name
                else -> false
            }
        }
    }.distinctBy { it.descriptor }
}

val storyOptionClickMethods = findMethodListDirect {
    val byShape = storyOptionsOwners().flatMap { owner ->
        owner.methods.filter { m ->
            val p = m.paramTypeNames
            m.returnTypeName == "void" && Modifier.isStatic(m.modifiers) && p.size >= 2 &&
                p.first() == DISMISS_LISTENER && p.last() == CHAR_SEQUENCE
        }
    }
    val legacy = findMethod {
        matcher {
            returnType = "void"
            usingStrings(STORY_OPTIONS_ANCHOR)
        }
    }.filter { m -> m.paramTypeNames.any { it == CHAR_SEQUENCE } }
    alwaysMatches() + (byShape + legacy).distinctBy { it.descriptor }
}

val storyOptionIconMethods = findMethodListDirect {
    alwaysMatches() + storyOptionsOwners().flatMap { owner ->
        owner.methods.filter { m ->
            Modifier.isStatic(m.modifiers) && m.returnTypeName == "int" &&
                m.paramTypeNames == listOf(owner.name, CHAR_SEQUENCE)
        }
    }
}

val instantViewerConstructors = findMethodListDirect {
    val mediaClassName = metaMediaClass().name
    val holdsMedia = HashMap<String, Boolean>()
    fun DexKitBridge.typeHoldsMedia(type: String): Boolean = holdsMedia.getOrPut(type) {
        if (type == mediaClassName) return@getOrPut true
        if (type.startsWith("java.") || type.startsWith("android") || type.startsWith("kotlin")) {
            return@getOrPut false
        }
        classNamed(type)?.fields?.any { it.typeName == mediaClassName } == true
    }

    alwaysMatches() + findClass { searchPackages(QUICKSNAP_VIEWER_PACKAGE) }
        .filter { it.name.contains("QuickSnapMediaViewerScreen\$") }
        .flatMap { lambda ->
            lambda.methods.filter { ctor ->
                ctor.isConstructor && ctor.paramTypeNames.any { typeHoldsMedia(it) }
            }
        }
}

val instantLongPressConstructors = findMethodListDirect {
    alwaysMatches() + findClass { searchPackages(QUICKSNAP_VIEWER_PACKAGE) }
        .filter { it.name.contains("handleTapAndLongPress") }
        .filter { c -> c.fields.any { it.typeName == FUNCTION1 } }
        .flatMap { c -> c.methods.filter { it.isConstructor } }
}

val instantCaptureMethods = findMethodListDirect {
    val vm = classNamed(QUICKSNAP_VM_CLASS) ?: return@findMethodListDirect alwaysMatches()
    alwaysMatches() + vm.methods.filter { m ->
        val p = m.paramTypeNames
        Modifier.isStatic(m.modifiers) && p.size >= 3 &&
            p[0] == CONTEXT && p[1] == BITMAP && m.returnTypeName == "java.lang.Object"
    }
}

private const val MUSIC_INFO = "com.instagram.api.schemas.MusicInfo"
private const val PANDO_MUSIC_INFO = "com.instagram.api.schemas.ImmutablePandoMusicInfo"
private const val TRACK_DATA = "com.instagram.api.schemas.TrackData"
private const val PANDO_TRACK_DATA = "com.instagram.api.schemas.ImmutablePandoTrackData"
private const val MUSIC_CONSUMPTION_LEGACY = "com.instagram.music.common.model.MusicConsumptionModel"
private const val PANDO_MUSIC_CONSUMPTION = "com.instagram.music.common.model.ImmutablePandoMusicConsumptionModel"
private const val MUSIC_CONSUMPTION_DICT = "com.instagram.api.schemas.MusicConsumptionInfoDict"

private fun DexKitBridge.schemaInterfaceGetter(
    pandoClass: String,
    interfaceClass: String,
    jsonKey: String,
    returnTypes: List<String>,
): MethodData {
    for (ret in returnTypes.ifEmpty { listOf<String?>(null) }) {
        pandoGetterOrNull(pandoClass, jsonKey, ret)?.let { pando ->
            return findMethod {
                matcher {
                    declaredClass(interfaceClass)
                    name = pando.name
                    paramCount = 0
                }
            }.singleOrNull() ?: pando
        }
    }
    val serializers = findMethod {
        matcher {
            usingEqStrings(jsonKey)
            addInvoke {
                declaredClass(interfaceClass)
                paramCount = 0
            }
        }
    }
    val matches = serializers.flatMap { method ->
        val code = runCatching { method.instructions }.getOrNull().orEmpty()
        code.indices.mapNotNull { at ->
            val ins = code[at]
            val isStr = ins.opcode == Opcode.CONST_STRING.opCode || ins.opcode == Opcode.CONST_STRING_JUMBO.opCode
            if (!isStr || ins.string != jsonKey) return@mapNotNull null

            fun isBoundary(ref: MethodData?, op: Int): Boolean {
                if (op == Opcode.CONST_STRING.opCode || op == Opcode.CONST_STRING_JUMBO.opCode) return true
                ref ?: return false
                if (ref.name == "put" && ref.declaredClassName.endsWith("Map")) return true
                if (ref.declaredClassName != interfaceClass && ref.paramTypeNames.firstOrNull() == STRING) return true
                return false
            }

            var pick: MethodData? = null
            for (i in (at + 1)..minOf(code.lastIndex, at + 5)) {
                val cur = code[i]
                val ref = cur.methodRef
                if (isBoundary(ref, cur.opcode)) break
                if (ref != null && ref.declaredClassName == interfaceClass && ref.paramCount == 0 &&
                    (returnTypes.isEmpty() || ref.returnTypeName in returnTypes)
                ) {
                    pick = ref
                    break
                }
            }
            if (pick != null) return@mapNotNull pick

            for (i in (at - 1) downTo maxOf(0, at - 6)) {
                val cur = code[i]
                val ref = cur.methodRef
                if (isBoundary(ref, cur.opcode)) break
                if (ref != null && ref.declaredClassName == interfaceClass && ref.paramCount == 0 &&
                    (returnTypes.isEmpty() || ref.returnTypeName in returnTypes)
                ) {
                    pick = ref
                    break
                }
            }
            pick
        }
    }.distinctBy { it.descriptor }
    return matches.singleOrNull() ?: matches.firstOrNull()
        ?: error("Schema getter '$jsonKey' not found on $interfaceClass")
}

val mediaDashManifestGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaMediaClass().name, "video_dash_manifest", STRING) ?: usesSerializedField(mediaDashManifestFieldFingerprint())
}

val mediaMusicMetadataGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaMediaClass().name, "music_metadata", null) ?: usesSerializedField(mediaMusicMetadataFieldFingerprint())
}

val mediaClipsMetadataGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaMediaClass().name, "clips_metadata", null) ?: usesSerializedField(mediaClipsMetadataFieldFingerprint())
}

@get:AllowAbstract
val musicTrackGetterFingerprint = findMethodDirect {
    schemaInterfaceGetter(PANDO_MUSIC_INFO, MUSIC_INFO, "music_asset_info", listOf(TRACK_DATA))
}

@get:AllowAbstract
val musicConsumptionGetterFingerprint = findMethodDirect {
    schemaInterfaceGetter(
        PANDO_MUSIC_INFO,
        MUSIC_INFO,
        "music_consumption_info",
        listOf(MUSIC_CONSUMPTION_DICT, MUSIC_CONSUMPTION_LEGACY),
    )
}

@get:AllowAbstract
val trackUrlGetterFingerprint = findMethodDirect {
    schemaInterfaceGetter(PANDO_TRACK_DATA, TRACK_DATA, "progressive_download_url", listOf(STRING))
}

@get:AllowAbstract
val musicStartGetterFingerprint = findMethodDirect {
    runCatching {
        schemaInterfaceGetter(PANDO_MUSIC_CONSUMPTION, MUSIC_CONSUMPTION_DICT, "audio_asset_start_time_in_ms", listOf("java.lang.Integer"))
    }.getOrElse {
        schemaInterfaceGetter(PANDO_MUSIC_CONSUMPTION, MUSIC_CONSUMPTION_LEGACY, "audio_asset_start_time_in_ms", listOf("java.lang.Integer"))
    }
}

@get:AllowAbstract
val musicLengthGetterFingerprint = findMethodDirect {
    runCatching {
        schemaInterfaceGetter(PANDO_MUSIC_CONSUMPTION, MUSIC_CONSUMPTION_DICT, "overlap_duration_in_ms", listOf("java.lang.Integer"))
    }.getOrElse {
        schemaInterfaceGetter(PANDO_MUSIC_CONSUMPTION, MUSIC_CONSUMPTION_LEGACY, "overlap_duration_in_ms", listOf("java.lang.Integer"))
    }
}

val reelMenuRowAdderFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = "void"
            declaredClass { usingStrings("ClipsOrganicMoreOptionsHelper") }
            paramTypes(CONTEXT, MEDIA_OPTION_CLASS, null, null, "java.lang.Integer", STRING)
        }
    }.singleOrNull { m ->
        !Modifier.isStatic(m.modifiers)
    } ?: run {
        // 458 extracts Clips row assembly into a static 4-arg helper on ClipsOrganicMoreOptionsHelper:
        // (model, MediaOption$Option, menuBuilder, helper).
        val iconGetter = findMethod {
            matcher { declaredClass = MEDIA_OPTION_CLASS; name = "getIconDrawable"; paramCount = 0 }
        }.single().descriptor
        findMethod {
            matcher {
                returnType = "void"
                paramCount = 4
                addInvoke(iconGetter)
            }
        }.single { m ->
            val p = m.paramTypeNames
            Modifier.isStatic(m.modifiers) &&
                p[1] == MEDIA_OPTION_CLASS &&
                p[3] == m.className &&
                m.declaredClass?.methods?.any { clsMethod ->
                    clsMethod.usingStrings.any { s -> "ClipsOrganicMoreOptionsHelper" in s }
                } == true
        }
    }
}

