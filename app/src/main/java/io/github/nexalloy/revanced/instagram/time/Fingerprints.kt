package io.github.nexalloy.revanced.instagram.time

import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.revanced.shared.metaMediaClass
import io.github.nexalloy.revanced.shared.metaPojoFieldOrNull
import io.github.nexalloy.revanced.shared.metaSerializerField
import io.github.nexalloy.revanced.shared.pandoGetterOrNull
import io.github.nexalloy.revanced.shared.usesSerializedField
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.enums.StringMatchType
import org.luckypray.dexkit.result.ClassData
import java.lang.reflect.Modifier

private const val REEL_ITEM = "com.instagram.model.reels.ReelItem"
private const val OP_SGET_WIDE = 0x61

val storyTimeLabelFingerprint = findMethodDirect {
    findMethod {
        matcher { declaredClass(REEL_ITEM); paramTypes("android.content.Context"); returnType = "java.lang.String" }
    }.single { !Modifier.isStatic(it.modifiers) }
}

val storyPostedSecondsGetterFingerprint = findMethodDirect {
    storyTimeLabelFingerprint().instructions.mapNotNull { it.methodRef }
        .first { it.declaredClassName == REEL_ITEM && it.returnTypeName == "long" && it.paramCount == 0 }
}

val storyClockOffsetFieldFingerprint = findFieldDirect {
    storyTimeLabelFingerprint().instructions.first { it.opcode == OP_SGET_WIDE }.fieldRef!!
}

val storyHeaderBuildersFingerprint = findMethodListDirect {
    val label = storyTimeLabelFingerprint()
    findMethod {
        matcher { addInvoke(label.descriptor) }
    }.filter { m -> m.declaredClassName != REEL_ITEM }
}

val storyHeaderTimeFormattersFingerprint = findMethodListDirect {
    val label = storyTimeLabelFingerprint()
    storyHeaderBuildersFingerprint().flatMap { it.instructions.mapNotNull { i -> i.methodRef } }.filter { m ->
        m.descriptor == label.descriptor || (m.returnTypeName == "java.lang.String" &&
            ("long" in m.paramTypeNames || "double" in m.paramTypeNames) &&
            !m.declaredClassName.startsWith("java.") && !m.declaredClassName.startsWith("android.") &&
            m.declaredClassName != REEL_ITEM)
    }.distinctBy { it.descriptor }
}

private const val CONTEXT = "android.content.Context"
private const val STRING = "java.lang.String"

private fun DexKitBridge.relativeTimeFormatter(): ClassData = findMethod {
    matcher {
        returnType = STRING
        paramCount = 10
        usingEqStrings("MMMM d")
    }
}.single { m ->
    // NexAlloy: Instagram 460+ shifted the receiver parameter from index 2 to index 3.
    Modifier.isStatic(m.modifiers) &&
        m.paramTypeNames.first() == "android.content.res.Resources" &&
        m.declaredClassName in m.paramTypeNames &&
        m.paramTypeNames.takeLast(6) == listOf("double", "double", "boolean", "boolean", "boolean", "boolean")
}.declaredClass!!

val relativeTimeFormatterMethodsFingerprint = findMethodListDirect {
    relativeTimeFormatter().methods.filter { m ->
        !Modifier.isStatic(m.modifiers) && m.returnTypeName == STRING &&
            (m.paramTypeNames == listOf(CONTEXT, "double") || m.paramTypeNames == listOf(CONTEXT, "long"))
    }
}

private fun DexKitBridge.askingFormatter(marker: String, type: StringMatchType) = findMethod {
    matcher {
        usingStrings(listOf(marker), type)
        addInvoke { declaredClass(relativeTimeFormatter().name); paramTypes(CONTEXT, null); returnType = STRING }
    }
}.single()

val feedFooterBuilderFingerprint = findMethodDirect { askingFormatter("CoalescedFooterUseCase#getUiState", StringMatchType.Equals) }

private fun DexKitBridge.composeCommentHeader() =
    findMethod {
        matcher { usingEqStrings("row_comment_textview_time_ago") }
    }.singleOrNull { m ->
        Modifier.isStatic(m.modifiers) &&
            "java.lang.Long" in m.paramTypeNames &&
            m.paramTypeNames.count { it == "kotlin.jvm.functions.Function1" } >= 2
    } ?: findMethod {
        // NexAlloy: Instagram 460+ moved "row_comment_textview_time_ago" into the string pool.
        // Match the Compose comment-author-header composable by its unique parameter signature.
        matcher {
            modifiers(Modifier.STATIC)
            returnType = "void"
            paramCount(20, 60)
        }
    }.single { m ->
        val p = m.paramTypeNames
        "com.instagram.common.typedurl.ImageUrl" in p &&
            "java.lang.Long" in p &&
            p.count { it == "java.lang.String" } >= 2 &&
            p.count { it == "kotlin.jvm.functions.Function0" } >= 2 &&
            p.count { it == "kotlin.jvm.functions.Function1" } >= 2 &&
            p.count { it == "kotlin.jvm.functions.Function3" } >= 2
    }

val commentHeaderFingerprint = findMethodDirect {
    findMethod {
        matcher { usingStrings(listOf("com.instagram.comments.mvvm.view.compose.CommentAuthorHeader ("), StringMatchType.StartsWith) }
    }.singleOrNull() ?: composeCommentHeader()
}

val commentRowTimeFieldFingerprint = findFieldDirect {
    val fields = findClass { matcher { addUsingString("row_comment_textview_time_ago", StringMatchType.Equals) } }.mapNotNull { c ->
        c.fields.filter { !Modifier.isStatic(it.modifiers) && it.typeName == "java.lang.Long" }.singleOrNull()
    }
    if (fields.isEmpty()) {
        val header = composeCommentHeader()
        throw io.github.nexalloy.FingerprintNotApplicableException("Compose comment timestamp in ${header.descriptor}")
    }
    fields.single()
}

val commentRowTimeReadersFingerprint = findMethodListDirect {
    val time = commentRowTimeFieldFingerprint()
    findMethod {
        matcher {
            addUsingField(time.descriptor)
            addInvoke { declaredClass(relativeTimeFormatter().name); paramTypes(CONTEXT, null); returnType = STRING }
        }
    }
}

private const val PURGE = "_"

val reelTitleRenderFingerprint = findMethodDirect {
    findMethod {
        matcher {
            paramCount = 1
            usingEqStrings("clips_author_info_title_component")
        }
    }.singleOrNull { !Modifier.isStatic(it.modifiers) }
        ?: findMethod {
            matcher { usingStrings(listOf(PURGE + "ClipsTitleAndSubtitleComponent_render"), StringMatchType.Contains) }
        }.single { !Modifier.isStatic(it.modifiers) }
}

val reelSubtitleTextClassFingerprint = findClassDirect {
    findMethod {
        matcher { usingEqStrings("Cyclic subtitle type cannot include cyclic type") }
    }.singleOrNull()?.instructions?.mapNotNull { it.methodRef }?.firstOrNull { m ->
        m.name == "<init>" && m.paramCount == 9 &&
            m.paramTypeNames[0] == "android.view.View\$OnClickListener" &&
            m.paramTypeNames[1] == "com.instagram.clips.intf.ClipsViewerConfig" &&
            m.paramTypeNames[2] == "com.instagram.common.session.UserSession" &&
            m.paramTypeNames[4] == "java.lang.CharSequence" &&
            m.paramTypeNames[7] == "int" &&
            m.paramTypeNames[8] == "boolean"
    }?.declaredClass
        ?: findMethod {
            matcher { usingStrings(listOf(PURGE + "CyclicSubtitleWithIconComponent_render"), StringMatchType.Contains) }
        }.single().declaredClass!!
}

val mediaPojoFieldFingerprint = findFieldDirect {
    metaPojoFieldOrNull(metaMediaClass().name) ?: error("Media POJO field not found")
}

val mediaTakenAtFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "taken_at", "java.lang.Long")
}

val mediaTakenAtGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaMediaClass().name, "taken_at", "java.lang.Long") ?: usesSerializedField(mediaTakenAtFieldFingerprint())
}
