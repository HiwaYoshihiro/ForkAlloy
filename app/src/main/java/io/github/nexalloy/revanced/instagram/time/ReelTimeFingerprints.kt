package io.github.nexalloy.revanced.instagram.time

import io.github.nexalloy.morphe.findMethodDirect
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.ClassData
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

private const val MEDIA = "com.instagram.feed.media.Media"
private const val LIST = "java.util.List"

/**
 * The method that assembles a reel's caption column.
 *
 * Instagram 457 deleted the Compose source-information strings the old anchors used, so neither
 * the title renderer nor the subtitle class can be found by name any more. This method survived,
 * and its shape is unique in the app: it takes the reel item, the `Media`, a viewer state, a list
 * and four booleans, and returns the list of components to render. That `Media` parameter is the
 * whole point - it is the only place in the caption path that still knows when the reel was posted.
 */
internal val reelCaptionColumnFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = LIST
            paramCount = 9
        }
    }.single { m ->
        val params = m.paramTypeNames
        params[1] == MEDIA && params.count { it == "boolean" } == 4
    }
}

/**
 * The text-provider interface. A caption is not a `String` here: it is an object that resolves to a
 * `CharSequence` given a `Resources`, and that indirection is what lets the patch swap the text
 * without touching any layout.
 */
private fun DexKitBridge.textProvider(): ClassData = findClass {
    matcher { addMethod { returnType = "java.lang.CharSequence"; paramTypes("android.content.res.Resources") } }
}.single { Modifier.isAbstract(it.modifiers) }

/** `(Context, provider) -> CharSequence`: how the column turns a provider into a string. */
internal val captionTextRendererFingerprint = findMethodDirect {
    val provider = textProvider().name
    findMethod {
        matcher {
            returnType = "java.lang.CharSequence"
            paramTypes("android.content.Context", provider)
        }
    }.single { Modifier.isStatic(it.modifiers) }
}

/**
 * The provider that just holds a literal. It is the concrete provider with a `CharSequence` field
 * and a constructor taking one - exactly what the patch needs to hand back a longer caption.
 */
internal val literalTextProviderFingerprint = findMethodDirect {
    val provider = textProvider()
    val concrete = findClass { matcher { superClass(provider.name) } }
        .single { c ->
            c.fields.size == 1 && c.fields[0].typeName == "java.lang.CharSequence" &&
                c.methods.any { it.isConstructor && it.paramTypeNames == listOf("java.lang.CharSequence") }
        }
    concrete.methods.single { it.isConstructor && it.paramTypeNames == listOf("java.lang.CharSequence") }
}

/** Where a caption column keeps the provider it renders. */
internal fun captionProviderField(column: Class<*>): java.lang.reflect.Field? {
    val provider = runCatching { captionTextRendererFingerprint.method }.getOrNull()
        ?.parameterTypes?.getOrNull(1) ?: return null
    var c: Class<*>? = column
    while (c != null && c != Any::class.java) {
        val found = c.declaredFields.filter { it.type == provider && !Modifier.isStatic(it.modifiers) }
        if (found.size == 1) return found[0].apply { isAccessible = true }
        c = c.superclass
    }
    return null
}

internal const val CAPTION_MEDIA_INDEX = 1
internal const val CAPTION_LIST_RETURN = "java.util.List"
internal fun MethodData.isCaptionColumn(): Boolean = returnTypeName == CAPTION_LIST_RETURN
