package io.github.nexalloy.revanced.shared

import io.github.nexalloy.FindFieldFunc
import io.github.nexalloy.FindMethodFunc
import io.github.nexalloy.FingerprintNotApplicableException
import io.github.nexalloy.PatchExecutor
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.ClassData
import org.luckypray.dexkit.result.FieldData
import org.luckypray.dexkit.result.InstructionData
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import kotlin.reflect.KProperty0

private const val LEGACY_MEDIA = "com.instagram.feed.media.Media"
private const val LEGACY_USER = "com.instagram.user.model.User"
private const val LIVE_TREE_JNI = "com.instagram.pando.livetree.LiveTreeJNI"

private const val OP_CONST_STRING = 0x1a
private const val OP_CONST_STRING_JUMBO = 0x1b
private const val OP_IGET_FIRST = 0x52
private const val OP_IGET_LAST = 0x58

internal fun DexKitBridge.metaMediaClass(): ClassData =
    getClassData(LEGACY_MEDIA)
        ?: findClass {
            matcher {
                addField { type = LIVE_TREE_JNI }
                addMethod { name = "getTypeName"; usingStrings("XDTMediaDict") }
            }
        }.single()

internal fun DexKitBridge.metaUserClass(): ClassData =
    getClassData(LEGACY_USER)
        ?: findClass {
            matcher {
                addField { type = LIVE_TREE_JNI }
                addMethod { name = "getTypeName"; usingStrings("XDTUserDict") }
            }
        }.single()

// Only classify a missing legacy getter as inapplicable after resolving the
// corresponding serializer field used by MetaFieldAccessor on POJO builds.
internal fun usesSerializedField(field: FieldData): Nothing =
    throw FingerprintNotApplicableException("Model uses serialized field ${field.descriptor}")

internal fun DexKitBridge.pandoGetterOrNull(
    owner: String,
    field: String,
    returns: String? = null,
): MethodData? =
    findMethod {
        matcher {
            declaredClass(owner)
            paramCount = 0
            if (returns != null) returnType = returns
            usingNumbers(field.hashCode())
        }
    }.singleOrNull { !Modifier.isStatic(it.modifiers) && (returns != null || '.' in it.returnTypeName) }

internal fun DexKitBridge.metaPojoFieldOrNull(wrapperClassName: String): FieldData? {
    val wrapper = getClassData(wrapperClassName) ?: return null
    if (wrapper.fields.none { it.typeName == LIVE_TREE_JNI }) return null
    return wrapper.fields.filter { f ->
        !Modifier.isStatic(f.modifiers) &&
            !f.typeName.startsWith("java.") &&
            !f.typeName.startsWith("android.") &&
            !f.typeName.startsWith("com.instagram.pando.")
    }.singleOrNull { f ->
        val instanceFields = getClassData(f.typeName)?.fields?.count { !Modifier.isStatic(it.modifiers) } ?: 0
        instanceFields >= 40
    }
}

private fun InstructionData.isMapPutInvoke(): Boolean {
    val m = methodRef ?: return false
    if (m.name == "put" && m.declaredClassName.endsWith("Map")) return true
    return Modifier.isStatic(m.modifiers) && m.paramTypeNames.lastOrNull() == "java.util.Map"
}

private fun InstructionData.readFieldOf(ownerClassName: String, expectedType: String?): FieldData? {
    if (opcode !in OP_IGET_FIRST..OP_IGET_LAST) return null
    val f = fieldRef ?: return null
    if (f.declaredClassName != ownerClassName) return null
    if (expectedType != null && f.typeName != expectedType) return null
    return f
}

internal fun DexKitBridge.metaSerializerFieldOrNull(
    pojoClassName: String,
    key: String,
    expectedType: String? = null,
): FieldData? {
    val direct = findMethod {
        matcher { declaredClass(pojoClassName); usingEqStrings(key) }
    }
    val candidates = direct.ifEmpty {
        findMethod {
            matcher { usingEqStrings(key) }
        }.filter { pojoClassName in it.paramTypeNames }
    }
    for (method in candidates) {
        val code = method.instructions
        for (at in code.indices) {
            val ins = code[at]
            if ((ins.opcode != OP_CONST_STRING && ins.opcode != OP_CONST_STRING_JUMBO) || ins.string != key) continue
            for (i in (at + 1)..minOf(code.lastIndex, at + 5)) {
                val cur = code[i]
                if (cur.opcode == OP_CONST_STRING || cur.opcode == OP_CONST_STRING_JUMBO) break
                cur.readFieldOf(pojoClassName, expectedType)?.let { return it }
                if (cur.isMapPutInvoke()) break
            }
            for (i in (at - 1) downTo maxOf(0, at - 30)) {
                val cur = code[i]
                if (cur.isMapPutInvoke()) break
                cur.readFieldOf(pojoClassName, expectedType)?.let { return it }
            }
        }
    }
    return null
}

internal fun DexKitBridge.metaSerializerField(
    pojoClassName: String,
    key: String,
    expectedType: String? = null,
): FieldData = metaSerializerFieldOrNull(pojoClassName, key, expectedType)
    ?: error("Serializer field '$key' (${expectedType ?: "*"}) not found on $pojoClassName")

internal fun DexKitBridge.metaUserUsernameGetter(userClassName: String): MethodData =
    pandoGetterOrNull(userClassName, "username", "java.lang.String")
        ?: findMethod {
            matcher {
                declaredClass(userClassName)
                name = "toString"
                paramCount = 0
            }
        }.single().instructions.mapNotNull { it.methodRef }.single { m ->
            m.declaredClassName == userClassName &&
                !Modifier.isStatic(m.modifiers) &&
                m.paramCount == 0 &&
                m.returnTypeName == "java.lang.String"
        }

internal class MetaFieldAccessor(
    pojoField: Field?,
    memberField: Field?,
    legacyGetter: Method?,
) {
    private val pojoField = pojoField?.apply { isAccessible = true }
    private val memberField = memberField?.apply { isAccessible = true }
    val legacyGetter: Method? = legacyGetter?.apply { isAccessible = true }

    val isAvailable: Boolean
        get() = legacyGetter != null || memberField != null

    fun get(instance: Any?): Any? {
        instance ?: return null
        legacyGetter?.let { g ->
            if (g.declaringClass.isInstance(instance)) {
                return runCatching { g.invoke(instance) }.getOrNull()
            }
        }
        val f = memberField ?: return null
        val pf = pojoField
        val holder = when {
            f.declaringClass.isInstance(instance) -> instance
            pf != null && pf.declaringClass.isInstance(instance) ->
                runCatching { pf.get(instance) }.getOrNull()
            else -> null
        } ?: return null
        return runCatching { f.get(holder) }.getOrNull()
    }
}

/**
 * Resolves the serialized POJO field first and skips the legacy getter lookup when present,
 * avoiding unnecessary fallback DexKit scans on modern Meta builds.
 */
internal fun PatchExecutor.metaFieldAccessor(
    pojoField: Field?,
    memberField: KProperty0<FindFieldFunc>,
    legacyGetter: KProperty0<FindMethodFunc>,
): MetaFieldAccessor {
    val field = memberField.fieldOrNull
    val getter = if (field == null) legacyGetter.methodOrNull else null
    return MetaFieldAccessor(pojoField, field, getter)
}
