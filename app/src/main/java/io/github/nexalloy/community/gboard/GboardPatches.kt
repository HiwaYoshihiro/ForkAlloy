package io.github.nexalloy.community.gboard

import android.view.inputmethod.EditorInfo
import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

const val GBOARD_PACKAGE_NAME = "com.google.android.inputmethod.latin"

private const val EDITOR_INFO = "android.view.inputmethod.EditorInfo"
private const val EDITOR_INFO_DESCRIPTOR = "Landroid/view/inputmethod/EditorInfo;"
private const val IME_FLAG_NO_PERSONALIZED_LEARNING = 0x1000000L

private fun hasIncognitoFlagSequence(insns: List<org.luckypray.dexkit.result.InstructionData>): Boolean {
    for (i in 0..insns.size - 6) {
        if (insns[i].opcode != Opcode.IF_EQZ.opCode) continue
        val iget = insns[i + 1]
        if (iget.opcode != Opcode.IGET.opCode ||
            iget.fieldRef?.let { it.declaredClassName == EDITOR_INFO && it.name == "imeOptions" } != true
        ) continue
        val lit = insns[i + 2].literal
        if (lit != IME_FLAG_NO_PERSONALIZED_LEARNING) continue
        if (insns[i + 3].opcode != Opcode.AND_INT_2ADDR.opCode) continue
        if (insns[i + 4].opcode != Opcode.IF_EQZ.opCode) continue
        if (insns[i + 5].opcode != Opcode.CONST_4.opCode) continue
        return true
    }
    return false
}

internal val gboardIsIncognitoModeFingerprint = findMethodDirect {
    findMethod {
        matcher {
            modifiers(Modifier.PUBLIC)
            returnType = "boolean"
            addUsingField("$EDITOR_INFO_DESCRIPTOR->imeOptions:I")
        }
    }.singleOrNull { m ->
        !Modifier.isStatic(m.modifiers) &&
            m.paramTypeNames.isEmpty() &&
            hasIncognitoFlagSequence(m.instructions)
    } ?: findMethod {
        matcher {
            modifiers(Modifier.PUBLIC or Modifier.STATIC)
            returnType = "boolean"
            paramTypes(EDITOR_INFO)
            addUsingField("$EDITOR_INFO_DESCRIPTOR->imeOptions:I")
        }
    }.single { m ->
        hasIncognitoFlagSequence(m.instructions)
    }
}

internal val gboardOnStartInputFingerprint = findMethodDirect {
    findMethod {
        matcher {
            modifiers(Modifier.PUBLIC)
            name = "onStartInput"
            returnType = "void"
            paramTypes(EDITOR_INFO, "boolean")
            addUsingField("$EDITOR_INFO_DESCRIPTOR->imeOptions:I")
        }
    }.firstOrNull { !Modifier.isStatic(it.modifiers) }
        ?: findMethod {
            matcher {
                modifiers(Modifier.PUBLIC)
                name = "onStartInput"
                returnType = "void"
                paramTypes(EDITOR_INFO, "boolean")
            }
        }.first { !Modifier.isStatic(it.modifiers) }
}

val AlwaysIncognitoMode = patch(
    name = "Always-incognito mode",
    description = "Always runs Gboard in incognito mode to disable typing history collection and personalization.",
) {
    var landed = 0

    if (layer("gboard:is-incognito-getter") {
            ::gboardIsIncognitoModeFingerprint.method.hookMethod {
                before { it.result = true }
            }
        }
    ) landed++

    layer("gboard:on-start-input-flag") {
        ::gboardOnStartInputFingerprint.method.hookMethod {
            before { param ->
                val info = param.args.getOrNull(0) as? EditorInfo ?: return@before
                info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            }
        }
    }.also { if (it) landed++ }

    check(landed > 0) { "No Gboard incognito hook resolved" }
}

val GboardPatches = arrayOf<Patch>(
    AlwaysIncognitoMode,
)
