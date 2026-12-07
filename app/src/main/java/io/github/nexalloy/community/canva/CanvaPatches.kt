package io.github.nexalloy.community.canva

import io.github.nexalloy.Patch
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import org.luckypray.dexkit.query.enums.StringMatchType
import java.lang.reflect.Modifier

const val CANVA_PACKAGE_NAME = "com.canva.editor"

internal val canvaWatermarkedGettersFingerprint = findMethodListDirect {
    findMethod {
        matcher {
            declaredClass { className("com.canva.", StringMatchType.StartsWith) }
            name = "getWatermarked"
            returnType = "boolean"
            paramCount = 0
        }
    }.filter { !Modifier.isAbstract(it.modifiers) && !Modifier.isStatic(it.modifiers) }
}

val RemoveWatermark = patch(
    name = "Remove watermark",
    description = "Forces Canva media and document proto DTO getWatermarked() getters to return false.",
) {
    val getters = ::canvaWatermarkedGettersFingerprint.dexMethodList
    check(getters.isNotEmpty()) { "No Canva getWatermarked()Z getters found" }
    getters.forEach { getter ->
        getter.hookMethod {
            before { it.result = false }
        }
    }
}

val CanvaPatches = arrayOf<Patch>(
    RemoveWatermark,
)
