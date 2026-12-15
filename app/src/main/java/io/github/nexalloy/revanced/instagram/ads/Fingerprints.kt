package io.github.nexalloy.revanced.instagram.ads

import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.revanced.shared.metaMediaClass
import io.github.nexalloy.revanced.shared.metaPojoFieldOrNull
import io.github.nexalloy.revanced.shared.metaSerializerField
import io.github.nexalloy.revanced.shared.pandoGetterOrNull
import io.github.nexalloy.revanced.shared.usesSerializedField
import org.luckypray.dexkit.query.enums.StringMatchType
import java.lang.reflect.Modifier

val adInsertGateFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = "boolean"
            usingStrings("injection_orchestrator_position_passed_with_insertion_but_not_impression_")
        }
    }.single()
}

private const val USER_SESSION = "com.instagram.common.session.UserSession"
private const val LIST = "java.util.List"

val reelsPageCallbackFingerprint = findMethodDirect {
    findMethod {
        matcher {
            returnType = "void"
            paramCount = 1
            usingEqStrings("clips_delivery_network", "clips_delivery_item_count")
        }
    }.singleOrNull { !Modifier.isStatic(it.modifiers) }
        ?: findMethod {
            matcher {
                returnType = "void"
                paramCount = 1
                usingStrings(listOf("ClipsItemsNetworkCallback_onSuccess"), StringMatchType.Contains)
            }
        }.single { !Modifier.isStatic(it.modifiers) }
}

val reelsPageSourceMethodsFingerprint = findMethodListDirect {
    val callback = reelsPageCallbackFingerprint()
    val pageInterface = callback.paramTypeNames.single()
    val names = callback.instructions.mapNotNull { it.methodRef }
        .filter { it.declaredClassName == pageInterface && it.paramTypeNames == listOf(USER_SESSION) && it.returnTypeName == LIST }
        .map { it.name }.toSet()
    check(names.isNotEmpty()) { "callback asks $pageInterface for no page" }
    findClass { matcher { addInterface(pageInterface) } }.flatMap { cls ->
        cls.methods.filter { it.name in names && it.paramTypeNames == listOf(USER_SESSION) && it.returnTypeName == LIST }
    }.filter { !Modifier.isAbstract(it.modifiers) }
}

val reelsMediaClassFingerprint = findClassDirect { metaMediaClass() }

val reelsMediaPojoFieldFingerprint = findFieldDirect {
    metaPojoFieldOrNull(metaMediaClass().name) ?: error("Media POJO field not found")
}

val mediaPaidPartnershipFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "is_paid_partnership", "java.lang.Boolean")
}

val mediaBoostedStatusFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "boosted_status", "java.lang.String")
}

val mediaPaidPartnershipGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaMediaClass().name, "is_paid_partnership", "java.lang.Boolean") ?: usesSerializedField(mediaPaidPartnershipFieldFingerprint())
}

val mediaBoostedStatusGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaMediaClass().name, "boosted_status", "java.lang.String") ?: usesSerializedField(mediaBoostedStatusFieldFingerprint())
}
