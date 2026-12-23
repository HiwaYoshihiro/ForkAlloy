package io.github.nexalloy.morphe.tiktok.downloads

import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import java.lang.reflect.Modifier

private const val ACTIVITY = "android.app.Activity"
private const val STRING = "java.lang.String"
private const val CONTEXT = "android.content.Context"
private const val BASE_SHARE_PACKAGE = "com.ss.android.ugc.aweme.share.base.model.BaseSharePackage"
private const val OP_CHECK_CAST = 0x1f

val nativeSaveActionConstructorFingerprint = findMethodDirect {
    findMethod {
        matcher {
            name = "<init>"
            paramTypes(ACTIVITY, AWEME_CLASS, STRING, STRING, STRING, "int")
        }
    }.single()
}

val nativeSaveActionClickFingerprint = findMethodDirect {
    val owner = nativeSaveActionConstructorFingerprint().declaredClassName
    // NexAlloy: TikTok 48.1+ swapped click parameters from (Context, BaseSharePackage) to (BaseSharePackage, Context).
    findMethod {
        matcher { declaredClass(owner); returnType = "void"; paramCount = 2 }
    }.single {
        !Modifier.isStatic(it.modifiers) &&
            OP_CHECK_CAST in it.opCodes &&
            (it.paramTypeNames == listOf(CONTEXT, BASE_SHARE_PACKAGE) ||
                it.paramTypeNames == listOf(BASE_SHARE_PACKAGE, CONTEXT))
    }
}

val nativeSaveActionLabelFingerprint = findMethodDirect {
    val owner = nativeSaveActionConstructorFingerprint().declaredClassName
    val binder = findMethod {
        matcher { declaredClass(owner); returnType = "void"; paramTypes("android.widget.TextView") }
    }.single()
    val helper = binder.invokes.single { Modifier.isStatic(it.modifiers) && it.paramTypeNames.lastOrNull() == "android.widget.TextView" }
    val label = helper.invokes.first { it.returnTypeName == STRING && it.paramCount == 0 && !it.declaredClassName.startsWith("java.") }
    findMethod {
        matcher { declaredClass(owner); name = label.name; paramCount = 0; returnType = STRING }
    }.single()
}

val otherProfileAvatarLongPressFingerprint = findMethodDirect {
    findMethod {
        matcher { returnType = "void"; usingEqStrings("long_press", "long_hold_head") }
    }.singleOrNull { m ->
        m.paramTypeNames.lastOrNull() == "android.view.View" &&
            m.usingStrings.none { it.contains("photo") || it.contains("video") }
    } ?: findMethod {
        // NexAlloy: TikTok 48.3+ moved the long-press action into a Kotlin lambda referencing
        // OtherProfileAvatarAssem with "long_hold_head" (alongside MyProfileAvatarAssem).
        matcher { usingEqStrings("long_hold_head") }
    }.single { m ->
        m.instructions.any {
            it.opcode == OP_CHECK_CAST &&
                it.classRef?.descriptor == "Lcom/ss/android/ugc/profile/business/avatar/OtherProfileAvatarAssem;"
        } && m.invokes.any {
            it.declaredClassName == "com.ss.android.ugc.profile.business.avatar.ProfileAvatarAssem" &&
                it.paramTypeNames == listOf(STRING, "android.graphics.Rect")
        }
    }
}

val downloadAddressReadersFingerprint = findMethodListDirect {
    findMethod {
        matcher { addInvoke { declaredClass("com.ss.android.ugc.aweme.feed.model.Video"); name = "getDownloadNoWatermarkAddr" } }
    }.distinctBy { it.descriptor }
}

internal const val URL_MODEL = "com.ss.android.ugc.aweme.base.model.UrlModel"

val commentPhotoSaverFingerprint = findMethodDirect {
    findMethod {
        matcher { name = "run"; returnType = "void"; paramCount = 0; usingStrings("CommentPhotoSaver@") }
    }.single { m ->
        // NexAlloy: TikTok 48.1+ added a third trailing boolean flag to CommentPhotoSaver's runnable constructor.
        m.declaredClass!!.methods.any {
            it.isConstructor &&
                it.paramTypeNames.take(4) == listOf(ACTIVITY, URL_MODEL, STRING, "kotlin.jvm.functions.Function1") &&
                it.paramTypeNames.drop(4).let { flags -> flags.size in 2..3 && flags.all { t -> t == "boolean" } }
        }
    }
}
