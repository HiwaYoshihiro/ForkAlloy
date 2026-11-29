package io.github.nexalloy.revanced.threads.download

import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import java.lang.reflect.Modifier

/**
 * The row renderer of a post's action sheet.
 *
 * Threads 457 deleted every Compose source-information string the old patch anchored on, and the
 * Compose types are obfuscated too - there is no `androidx.compose.runtime.Composer` to match by
 * name. So the row is found by a two-way shape instead: a static `void` taking five arguments and
 * ending in a String, whose fourth argument is an interface that some other method in the same app
 * builds from `(?, int, int, boolean)` - that is, the icon helper feeding the row.
 */
internal val menuRowFingerprint = findMethodDirect {
    // findMethodListDirect hands back a block to run against the bridge, not a list.
    val candidates = findMethodListDirect {
        findMethod {
            matcher {
                returnType = "void"
                paramCount = 5
                paramTypes(null, null, null, null, "java.lang.String")
            }
        }.filter { Modifier.isStatic(it.modifiers) }
    }.invoke(this)
    val match = candidates.firstOrNull { row ->
        val spec = row.paramTypeNames[3]
        findMethod {
            matcher {
                returnType = spec
                paramCount = 4
                paramTypes(null, "int", "int", "boolean")
            }
        }.any()
    } ?: error("no menu row renderer matches the sheet's shape")
    match
}

/**
 * The icon helper the row above is fed by: `(?, int, int, boolean) -> <spec>`, declared next to the
 * row so it cannot be confused with the other class that builds the same spec for a different menu.
 */
internal val menuIconFingerprint = findMethodDirect {
    val row = menuRowFingerprint()
    findMethod {
        matcher {
            declaredClass(row.declaredClassName!!)
            returnType = row.paramTypeNames[3]
            paramCount = 4
            paramTypes(null, "int", "int", "boolean")
        }
    }.single()
}

/** `(modifier, onClick) -> modifier`: the wrapper that makes a row respond to taps. */
internal val clickableModifierFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = "LX/4uC;"
            paramCount = 2
            paramTypes("LX/4uC;", "java.lang.Object")
        }
    }.single { m ->
        runCatching { m.instructions }.getOrNull().orEmpty()
            .any { it.classRef?.name == "kotlin.jvm.functions.Function0" }
    }
}

/** `(composer) -> colours`: the palette every row in the sheet is drawn with. */
internal val menuColoursFingerprint = findMethodDirect {
    val rowParams = menuRowFingerprint().paramTypeNames
    val composer = rowParams[0]
    findMethod {
        matcher {
            returnType = rowParams[2]
            paramCount = 1
            paramTypes(composer)
        }
    }.firstOrNull() ?: error("no palette lookup for the sheet's row colours")
}

/** The sheet entry point: draws rows, and holds the post's `Media`. */
internal val sheetInvokeFingerprint = findMethodDirect {
    val rowClass = menuRowFingerprint().declaredClassName
        ?: error("menu row has no declaring class")
    findMethod {
        matcher {
            name = "invoke"
            paramCount = 2
            paramTypes("java.lang.Object", "java.lang.Object")
        }
    }.single { m ->
        runCatching { m.instructions }.getOrNull().orEmpty()
            .any { it.methodRef?.declaredClassName == rowClass }
    }
}
