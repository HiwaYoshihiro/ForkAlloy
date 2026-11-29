package io.github.nexalloy.revanced.instagram.comment

import io.github.nexalloy.morphe.findMethodDirect
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.ClassData
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

private const val INT = "int"
private const val INTEGER = "java.lang.Integer"
private const val STRING = "java.lang.String"
private const val GIPHY = "com.instagram.api.schemas.CommentGiphyMediaInfoIntf"
private const val MEDIA = "com.instagram.feed.media.Media"

/**
 * The comment action sheet's row object.
 *
 * Instagram 457 redrew that sheet, so none of the Compose names the old anchors used survive. The
 * row object itself did: it is the only constructor in the app that takes a state token, an icon
 * holder, a label holder and a `Function0` click. The two holders are single-`int` classes and the
 * state token is a single-`Integer` class, which makes the shape unambiguous.
 */
internal val commentMenuRowCtorFingerprint = findMethodDirect {
    findMethod {
        matcher { name = "<init>"; paramCount = 4 }
    }.single { m ->
        val params = m.paramTypes
        params[3].name.startsWith("kotlin.jvm.functions.") &&
            params[0].hasOnlyField(INTEGER) &&
            params[1].hasOnlyField(INT) &&
            params[2].hasOnlyField(INT)
    }
}

private fun ClassData.hasOnlyField(type: String): Boolean =
    fields.size == 1 && fields[0].typeName == type

/** The method that builds the sheet's rows: the only list-returning method that stamps those rows. */
internal val commentMenuRowsFingerprint = findMethodDirect {
    val ctor = commentMenuRowCtorFingerprint().descriptor
    findMethod {
        matcher {
            returnType = "java.util.ArrayList"
            addInvoke(ctor)
        }
    }.single()
}

private fun MethodData.isStaticMethod() = Modifier.isStatic(modifiers)

/**
 * The value the sheet describes, e.g. the comment as the list already holds it. The builder asks a
 * static helper for it on its first instruction, which is what makes both the helper and the value
 * type findable without a name.
 */
private fun DexKitBridge.commentModelClass(): String = onceOf("commentModelClass") {
    commentMenuRowsFingerprint().instructions
        .firstNotNullOf { ins ->
            ins.methodRef?.takeIf { it.isStaticMethod() && '.' in it.returnTypeName }?.returnTypeName
        }
}

/**
 * `(list state, id, id) -> model`. Runs immediately before the rows are assembled, so the two ids it
 * is given are the ids of the comment the sheet belongs to.
 */
internal val commentModelProviderFingerprint = findMethodDirect {
    val model = commentModelClass()
    findMethod {
        matcher {
            returnType = model
            paramCount = 3
            paramTypes(null, STRING, STRING)
        }
    }.single { it.isStaticMethod() }
}

private val bridgeCache = HashMap<String, Any>()

@Suppress("UNCHECKED_CAST")
private fun <T : Any> DexKitBridge.onceOf(key: String, compute: DexKitBridge.() -> T): T {
    val cached = bridgeCache[key]
    if (cached != null) return cached as T
    return compute().also { bridgeCache[key] = it }
}

/**
 * The raw comment interface: still the one that declares the GIF payload, and still the widest
 * interface that does, which is what separates it from the note-reply schemas that also declare one.
 */
private fun DexKitBridge.rawCommentInterface(): ClassData = onceOf("rawCommentInterface") {
    findMethod { matcher { returnType = GIPHY } }
        .mapNotNull { it.declaredClass }
        .distinctBy { it.name }
        .filter { Modifier.isInterface(it.modifiers) }
        .maxByOrNull { it.methods.size }
        ?: error("no interface declares the comment GIF payload")
}

/**
 * The `media_comment_info` accessor. The JSON key that names it is still written by the serializer,
 * and the serializer reads the payload through this exact getter, so anchoring on the key is steadier
 * than guessing which of the raw comment's many getters is the media one.
 */
internal val commentMediaInfoFingerprint = findMethodDirect {
    val raw = rawCommentInterface()
    val candidates = findMethod { matcher { usingEqStrings("media_comment_info") } }
        .flatMap { method -> runCatching { method.instructions }.getOrNull().orEmpty() }
        .mapNotNull { it.methodRef }
        .filter { it.declaredClassName == raw.name && it.paramCount == 0 && it.returnTypeName != "void" }
        .distinctBy { it.descriptor }
    check(candidates.isNotEmpty()) { "no raw-comment getter near media_comment_info" }
    // More than one getter sits next to that key. The media one is the one whose payload can hand
    // back a Media, so ask for that instead of trusting the order.
    val withMedia = candidates.filter { m ->
        m.returnType?.methods?.any { g -> g.paramCount == 0 && g.returnTypeName == MEDIA } == true
    }
    withMedia.singleOrNull() ?: withMedia.firstOrNull() ?: candidates.single()
}

/** The `Media` accessor on whatever interface [commentMediaInfoFingerprint] hands back. */
internal val commentMediaGetterFingerprint = findMethodDirect {
    val info = commentMediaInfoFingerprint().returnType ?: error("media_comment_info has no return type")
    info.methods.single { it.paramCount == 0 && it.returnTypeName == MEDIA }
}

/** The GIF accessor on the raw comment. */
internal val commentGifGetterFingerprint = findMethodDirect {
    rawCommentInterface().methods.single { it.paramCount == 0 && it.returnTypeName == GIPHY }
}
