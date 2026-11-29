package io.github.nexalloy.revanced.threads.download

import io.github.nexalloy.morphe.findMethodDirect

internal const val COMPOSER = "androidx.compose.runtime.Composer"
private const val ICON_SPEC = "LX/obr;"

/**
 * The action sheet that opens when a post's "more" button is tapped.
 *
 * Threads 457 deleted every Compose source-information string the old anchors used, so the sheet
 * cannot be found by name. It can be found by behaviour instead: it is the only method in the app
 * that branches on `instance-of` dozens of times and, in each branch, draws one row through the
 * shared row composable. That combination - many type tests, one row renderer - is the sheet.
 */
/** `(composer, modifier, colours, iconSpec, label) -> Unit`: one menu row. */
internal val menuRowFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = "void"
            paramCount = 5
            paramTypes(COMPOSER, null, null, ICON_SPEC, "java.lang.String")
        }
    }.single()
}

/** `(composer, iconRes, ?, boolean) -> iconSpec`: how the sheet turns a drawable into a row icon. */
internal val menuIconFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = ICON_SPEC
            paramCount = 4
            paramTypes(COMPOSER, "int", "int", "boolean")
        }
    }.single()
}

/** `(modifier, onClick) -> modifier`: wraps a modifier so a row responds to taps. */
internal val clickableModifierFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = "LX/4uC;"
            paramCount = 2
            paramTypes("LX/4uC;", "java.lang.Object")
        }
    }.single { m ->
        // Only the clickable wrapper casts its second argument to Function0.
        runCatching { m.instructions }.getOrNull().orEmpty().any {
            it.methodRef?.name == "A0I" || it.methodRef?.returnTypeName == "LX/4uC;"
        }
    }
}

/** `(composer) -> colours`: the palette every row in the sheet is drawn with. */
internal val menuColoursFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = "LX/0VJ;"
            paramCount = 1
            paramTypes(COMPOSER)
        }
    }.single()
}

/**
 * The sheet's own entry point, and the only place the `Media` is reachable: it is a field on the
 * object whose `invoke` draws the sheet.
 */
internal val sheetInvokeFingerprint = findMethodDirect {
    val row = menuRowFingerprint().declaredClassName ?: error("menu row has no class")
    findMethod {
        matcher {
            name = "invoke"
            paramCount = 2
            paramTypes("java.lang.Object", "java.lang.Object")
        }
    }.single { m ->
        runCatching { m.instructions }.getOrNull().orEmpty().any { it.methodRef?.declaredClassName == row }
    }
}
