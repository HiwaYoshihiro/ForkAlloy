package io.github.nexalloy.revanced.instagram.time

import io.github.nexalloy.morphe.findMethodDirect

private const val MEDIA = "com.instagram.feed.media.Media"
private const val LIST = "java.util.List"
private const val CHAR_SEQUENCE = "java.lang.CharSequence"
private const val RESOURCES = "android.content.res.Resources"

/**
 * The method that assembles a reel's caption column.
 *
 * Instagram 457 deleted the Compose source-information strings the old anchors used, so neither the
 * title renderer nor the subtitle class can be found by name any more. This method survived, and its
 * shape is unique in the app: nine parameters, the second one the `Media`, four trailing booleans,
 * returning the list of components. That `Media` is the only thing left in the caption path that
 * knows when the reel was posted.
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
 * The provider that just holds a literal caption, and the interface it implements.
 *
 * A caption is not a String here: it is an object that resolves to a `CharSequence` given
 * `Resources`, which is what lets the patch swap the text without touching any layout. The
 * literal-holding implementation is the one with a single `CharSequence` field whose superclass
 * declares that resolution method - of the ten constructors taking a `CharSequence` in this app,
 * exactly one does.
 */
internal val literalTextProviderFingerprint = findMethodDirect {
    findMethod { matcher { name = "<init>"; paramTypes(CHAR_SEQUENCE) } }
        .filter { ctor ->
            val owner = ctor.declaredClass ?: return@filter false
            val instanceFields = owner.fields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }
            instanceFields.size == 1 &&
                instanceFields[0].typeName == CHAR_SEQUENCE &&
                owner.superClass?.methods?.any {
                    it.paramCount == 1 && it.paramTypeNames == listOf(RESOURCES) && it.returnTypeName == CHAR_SEQUENCE
                } == true
        }
        .single()
}

/** The `CharSequence (Resources)` method every provider implements. */
internal fun renderMethod(provider: Class<*>): java.lang.reflect.Method? {
    var c: Class<*>? = provider
    while (c != null && c != Any::class.java) {
        val found = c.declaredMethods.filter {
            it.parameterCount == 1 && it.parameterTypes[0] == android.content.res.Resources::class.java &&
                it.returnType == CharSequence::class.java
        }
        if (found.size == 1) return found[0].apply { isAccessible = true }
        c = c.superclass
    }
    return null
}
