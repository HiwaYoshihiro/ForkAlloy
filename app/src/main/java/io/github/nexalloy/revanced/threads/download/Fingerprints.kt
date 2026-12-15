package io.github.nexalloy.revanced.threads.download

import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.resourceMappings
import io.github.nexalloy.revanced.shared.metaMediaClass
import io.github.nexalloy.revanced.shared.metaPojoFieldOrNull
import io.github.nexalloy.revanced.shared.metaSerializerField
import io.github.nexalloy.revanced.shared.pandoGetterOrNull
import io.github.nexalloy.revanced.shared.usesSerializedField
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.InstructionData
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

private const val PANDO_VIDEO_VERSION = "com.instagram.api.schemas.ImmutablePandoVideoVersion"

private const val OP_CHECK_CAST = 0x1f
private const val OP_INSTANCE_OF = 0x20
private const val OP_SGET_OBJECT = 0x62
private const val OP_INVOKE_VIRTUAL = 0x6e
private const val OP_INVOKE_STATIC = 0x71

private fun InstructionData.call(): MethodData? = methodRef

val copyLinkActionFingerprint = findClassDirect {
    findClass {
        matcher { addMethod { name = "toString"; usingEqStrings("CopyLinkAction") } }
    }.single()
}

val postMenuRowsFingerprint = findMethodDirect {
    val action = copyLinkActionFingerprint().name
    val media = metaMediaClass().name
    findMethod {
        matcher {
            name = "invoke"
            paramTypes("java.lang.Object", "java.lang.Object")
            declaredClass { addField { type = media } }
        }
    }.single { m ->
        m.instructions.any { it.opcode == OP_INSTANCE_OF && it.classRef?.name == action }
    }
}

private class CopyLinkRow(code: List<InstructionData>, action: String) {
    val clickConstructor: MethodData?
    val row: MethodData
    val click: MethodData
    val role: MethodData
    val base: InstructionData
    val icon: MethodData

    init {
        val start = code.indexOfFirst { it.opcode == OP_INSTANCE_OF && it.classRef?.name == action }
        check(start >= 0) { "CopyLinkAction branch not found in post menu" }
        val rest = code.drop(start + 1)
        row = rest.first {
            it.opcode == OP_INVOKE_STATIC && it.call()?.let { m ->
                m.returnTypeName == "void" && m.paramCount == 5 && m.paramTypeNames[4] == "java.lang.String"
            } == true
        }.call()!!
        val end = rest.indexOfFirst { it.call()?.descriptor == row.descriptor }
        val body = rest.take(end)
        click = body.first {
            it.opcode == OP_INVOKE_STATIC && it.call()?.let { m ->
                m.paramCount == 5 && m.paramTypeNames[2] == "java.lang.Object" && m.returnTypeName == row.paramTypeNames[1]
            } == true
        }.call()!!
        // In optimized builds the click lambda reads the analytics labels from a
        // string pool. Resolve the lambda constructed for this particular row.
        clickConstructor = body.takeWhile { it.call()?.descriptor != click.descriptor }
            .lastOrNull { it.call()?.isConstructor == true }?.call()
        role = body.first {
            it.opcode == OP_INVOKE_STATIC && it.call()?.let { m ->
                m.paramTypeNames == listOf("int") && m.returnTypeName == click.paramTypeNames[1]
            } == true
        }.call()!!
        base = body.first { it.opcode == OP_SGET_OBJECT && it.fieldRef != null }
        val iconCall = body.lastOrNull {
            it.opcode == OP_INVOKE_STATIC &&
                it.call()?.paramTypeNames == listOf(row.paramTypeNames[0], "int", "int", "boolean")
        }?.call()
        icon = iconCall ?: run {
            val wrapper = body.last {
                it.opcode == OP_INVOKE_STATIC && it.call()?.paramTypeNames == listOf(row.paramTypeNames[0], "int")
            }.call()!!
            wrapper.invokes.single {
                it.paramTypeNames == listOf(row.paramTypeNames[0], "int", "int", "boolean")
            }
        }
    }
}

private fun DexKitBridge.copyLinkRow() =
    CopyLinkRow(postMenuRowsFingerprint().instructions, copyLinkActionFingerprint().name)

val menuRowFingerprint = findMethodDirect { copyLinkRow().row }
val menuClickModifierFingerprint = findMethodDirect { copyLinkRow().click }
val menuRoleFingerprint = findMethodDirect { copyLinkRow().role }
val menuBaseModifierFingerprint = findFieldDirect { copyLinkRow().base.fieldRef!! }
val menuRowIconFingerprint = findMethodDirect { copyLinkRow().icon }

val mediaMenuRowsFingerprint = findMethodDirect {
    val row = copyLinkRow().row
    val postMenu = postMenuRowsFingerprint()
    val candidates = findMethod {
        matcher {
            name = "invoke"
            paramTypes("java.lang.Object", "java.lang.Object")
            addInvoke(row.descriptor)
        }
    }.filter { it.descriptor != postMenu.descriptor }
    val ownIconParamTypes = listOf(row.paramTypeNames[0], "int")
    candidates.singleOrNull { m ->
        m.invokes.any { c ->
            Modifier.isStatic(c.modifiers) &&
                c.declaredClassName == m.declaredClassName &&
                c.paramTypeNames == ownIconParamTypes
        }
    } ?: candidates.singleOrNull { m ->
        m.declaredClass?.fields?.any { it.typeName == "android.content.Context" } == true &&
            m.declaredClass?.fields?.any { it.typeName == "com.instagram.common.session.UserSession" } == true
    } ?: run {
        // R8 merged the media lambda with other menus and erased its capture types.
        val download = resourceMappings["drawable", "instagram_download_outline_24"]
        val share = resourceMappings["drawable", "instagram_share_outline_24"]
        check(download != 0 && share != 0)
        // Query constants directly: decoding the merged lambda's unrelated string
        // literals as UTF-8 fails on some builds.
        findMethod {
            matcher {
                name = "invoke"
                paramTypes("java.lang.Object", "java.lang.Object")
                addInvoke(row.descriptor)
                usingNumbers(download, share)
            }
        }.single { it.descriptor != postMenu.descriptor }
    }
}

val mediaMenuIconFingerprint = findMethodDirect {
    val row = copyLinkRow().row
    val menu = mediaMenuRowsFingerprint()
    val expected = listOf(row.paramTypeNames[0], "int")
    val iconType = menuRowIconFingerprint().returnTypeName
    val factory = menu.invokes.distinctBy { it.descriptor }.singleOrNull {
        Modifier.isStatic(it.modifiers) && it.returnTypeName == iconType &&
            it.paramTypeNames == expected + "int"
    }
    factory ?: runCatching {
        val code = menu.instructions
        code.indices.filter { code[it].call()?.descriptor == row.descriptor }.firstNotNullOfOrNull { at ->
            (at - 1 downTo maxOf(0, at - 4)).map { code[it] }.firstOrNull {
                it.opcode == OP_INVOKE_STATIC && it.call()?.paramTypeNames == expected
            }?.call()
        }
    }.getOrNull() ?: menu.invokes.first { c ->
        Modifier.isStatic(c.modifiers) && c.declaredClassName == menu.declaredClassName && c.paramTypeNames == expected
    }
}

val postMenuCloseFingerprint = findMethodDirect {
    val legacy = findMethod { matcher { name = "invoke"; usingEqStrings("copy_link", "feed_action_sheet") } }.singleOrNull()
    if (legacy == null) {
        val owner = checkNotNull(postMenuRowsFingerprint().declaredClass)
        val captured = owner.fields.filterNot { Modifier.isStatic(it.modifiers) }.map { it.typeName }.toSet()
        val handler = checkNotNull(copyLinkRow().clickConstructor?.declaredClass)
            .methods.single { it.name == "invoke" && it.paramCount == 0 }
        return@findMethodDirect handler.invokes.distinctBy { it.descriptor }.single { target ->
            target.declaredClassName in captured && target.isMethod && !Modifier.isStatic(target.modifiers) &&
                target.paramCount == 0 && target.returnTypeName == "void" &&
                target.invokes.any { it.name == "getValue" && it.paramCount == 0 } &&
                target.invokes.any { it.paramTypeNames == listOf("java.lang.Object", "java.lang.Object") && it.returnTypeName == "boolean" }
        }
    }
    val code = legacy.instructions
    val at = code.indexOfFirst { it.string == "copy_link" }
    val castTargets = code.take(at)
        .filter { it.opcode == OP_CHECK_CAST }
        .mapNotNull { it.classRef?.name }
        .toSet()
    val sheet = code.indexOfFirst { it.string == "feed_action_sheet" }
    code.drop(sheet).first {
        it.opcode == OP_INVOKE_VIRTUAL && it.call()?.let { m ->
            m.declaredClassName in castTargets && m.paramCount == 0 && m.returnTypeName == "void"
        } == true
    }.call()!!
}

private fun DexKitBridge.pandoGetter(owner: String, field: String, returns: String) =
    findMethod {
        matcher { declaredClass = owner; returnType = returns; paramCount = 0; usingNumbers(field.hashCode()) }
    }.single { !Modifier.isStatic(it.modifiers) }

val mediaVideoVersionsMethodFingerprint = findMethodDirect { pandoGetterOrNull(metaMediaClass().name, "video_versions", "java.util.List") ?: usesSerializedField(mediaVideoVersionsFieldFingerprint()) }
val mediaVideoVersionsFieldFingerprint = findFieldDirect { metaSerializerField(metaPojoFieldOrNull(metaMediaClass().name)!!.typeName, "video_versions", "java.util.List") }
val mediaDashManifestMethodFingerprint = findMethodDirect { pandoGetterOrNull(metaMediaClass().name, "video_dash_manifest", "java.lang.String") ?: usesSerializedField(mediaDashManifestFieldFingerprint()) }
val mediaDashManifestFieldFingerprint = findFieldDirect { metaSerializerField(metaPojoFieldOrNull(metaMediaClass().name)!!.typeName, "video_dash_manifest", "java.lang.String") }
val mediaCarouselMethodFingerprint = findMethodDirect { pandoGetterOrNull(metaMediaClass().name, "carousel_media", "java.util.List") ?: usesSerializedField(mediaCarouselFieldFingerprint()) }
val mediaCarouselFieldFingerprint = findFieldDirect { metaSerializerField(metaPojoFieldOrNull(metaMediaClass().name)!!.typeName, "carousel_media", "java.util.List") }
val versionUrlFingerprint = findMethodDirect { pandoGetter(PANDO_VIDEO_VERSION, "url", "java.lang.String") }
val versionWidthFingerprint = findMethodDirect { pandoGetter(PANDO_VIDEO_VERSION, "width", "java.lang.Integer") }
val versionHeightFingerprint = findMethodDirect { pandoGetter(PANDO_VIDEO_VERSION, "height", "java.lang.Integer") }
