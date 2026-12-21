package io.github.nexalloy.community.ported.tools

import android.content.res.Resources
import android.graphics.Typeface
import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

private const val BITWARDEN_PACKAGE = "com.x8bit.bitwarden"
private const val BITWARDEN_UI_FONT_RESOURCE = "inter_variable"
private const val OP_INVOKE_DIRECT = 0x70

private val bitwardenTypefaceResourceLoaders = findMethodListDirect {
    val returnType = "android.graphics.Typeface"
    val legacy = findMethod {
        matcher {
            this.returnType = returnType
            paramTypes("android.content.res.Resources", "int", "java.lang.String", "int", "int")
        }
    }
    val modern = findMethod {
        matcher {
            this.returnType = returnType
            paramTypes("android.content.Context", "android.content.res.Resources", "int", "java.lang.String", "int")
        }
    }

    (legacy + modern).filter { method ->
        !Modifier.isAbstract(method.modifiers) && method.instructions.any { instruction ->
            val ref = instruction.methodRef
            instruction.opcode == OP_INVOKE_DIRECT &&
                ref != null &&
                ref.declaredClassName == "android.graphics.fonts.Font\$Builder" &&
                ref.name == "<init>" &&
                ref.paramTypeNames == listOf("android.content.res.Resources", "int")
        }
    }.distinctBy { it.descriptor }
}

private fun forceBitwardenSystemUiFont() = patch(
    name = "Force system UI font",
    description = "Uses the device's default typeface for Bitwarden's UI font while keeping its bundled monospace font.",
    use = false,
) {
    val targets = ::bitwardenTypefaceResourceLoaders.dexMethodList
    check(targets.isNotEmpty()) { "Bitwarden font resource loaders changed" }

    targets.forEach { target ->
        val method = target.toMethod()
        val resourcesIndex = if (method.parameterTypes.firstOrNull() == Resources::class.java) 0 else 1
        val resourceIdIndex = resourcesIndex + 1
        val styleIndex = method.parameterTypes.lastIndex

        target.hookMethod {
            before { param ->
                val resources = param.args.getOrNull(resourcesIndex) as? Resources ?: return@before
                val resourceId = param.args.getOrNull(resourceIdIndex) as? Int ?: return@before
                val style = param.args.getOrNull(styleIndex) as? Int ?: return@before
                val entryName = runCatching { resources.getResourceEntryName(resourceId) }.getOrNull()
                if (entryName == BITWARDEN_UI_FONT_RESOURCE) {
                    param.result = Typeface.create(Typeface.DEFAULT, style)
                }
            }
        }
    }
}

internal fun toolsPatches(packageName: String): Array<Patch> = when (packageName) {
    BITWARDEN_PACKAGE -> arrayOf(forceBitwardenSystemUiFont())
    // The other requested tools packages only had VIP or packaging changes in the inspected ports.
    else -> emptyArray()
}
