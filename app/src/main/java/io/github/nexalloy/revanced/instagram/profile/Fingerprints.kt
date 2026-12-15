package io.github.nexalloy.revanced.instagram.profile

import io.github.nexalloy.AllowAbstract
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.findClassDirect
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.revanced.shared.metaPojoFieldOrNull
import io.github.nexalloy.revanced.shared.metaSerializerField
import io.github.nexalloy.revanced.shared.metaSerializerFieldOrNull
import io.github.nexalloy.revanced.shared.metaUserClass
import io.github.nexalloy.revanced.shared.pandoGetterOrNull
import io.github.nexalloy.revanced.shared.usesSerializedField
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.InstructionData
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier

private const val PANDO_RELATIONSHIP = "com.instagram.api.schemas.ImmutablePandoRelationshipInfoDict"
private const val RELATIONSHIP_DICT = "com.instagram.api.schemas.RelationshipInfoDict"
private const val PROFILE_PIC_URL_INFO = "com.instagram.api.schemas.ProfilePicUrlInfo"
private const val USER_SESSION = "com.instagram.common.session.UserSession"
private const val CONCURRENT_MAP = "java.util.concurrent.ConcurrentMap"
private const val BOOLEAN = "java.lang.Boolean"
private const val STRING = "java.lang.String"
private const val ID_HASH = 3355 // "id".hashCode()

private fun DexKitBridge.relationshipFlagGetter(key: String): MethodData {
    pandoGetterOrNull(PANDO_RELATIONSHIP, key, BOOLEAN)?.let { pando ->
        return findMethod {
            matcher {
                declaredClass(RELATIONSHIP_DICT)
                name = pando.name
                paramCount = 0
            }
        }.singleOrNull() ?: pando
    }
    val serializers = findMethod {
        matcher {
            usingEqStrings(key)
            addInvoke {
                declaredClass(RELATIONSHIP_DICT)
                paramCount = 0
                returnType = BOOLEAN
            }
        }
    }
    val matches = serializers.flatMap { method ->
        val code = runCatching { method.instructions }.getOrNull().orEmpty()
        code.indices.mapNotNull { at ->
            val ins = code[at]
            val isStr = ins.opcode == Opcode.CONST_STRING.opCode || ins.opcode == Opcode.CONST_STRING_JUMBO.opCode
            if (!isStr || ins.string != key) return@mapNotNull null
            val window = ((at + 1)..minOf(code.lastIndex, at + 4)) + ((at - 1) downTo maxOf(0, at - 4))
            window.firstNotNullOfOrNull { idx ->
                val ref = code[idx].methodRef ?: return@firstNotNullOfOrNull null
                if (ref.declaredClassName == RELATIONSHIP_DICT && ref.paramCount == 0 && ref.returnTypeName == BOOLEAN) ref else null
            }
        }
    }.distinctBy { it.descriptor }
    return matches.singleOrNull() ?: matches.firstOrNull()
        ?: error("Relationship flag '$key' not found")
}

val profileUserClassFingerprint = findClassDirect { metaUserClass() }

val profileUserPojoFieldFingerprint = findFieldDirect {
    metaPojoFieldOrNull(metaUserClass().name) ?: error("User POJO field not found")
}

val userIdFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaUserClass().name)?.typeName ?: error("User POJO not found")
    metaSerializerField(pojo, "id", STRING)
}

val userBiographyFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaUserClass().name)?.typeName ?: error("User POJO not found")
    metaSerializerField(pojo, "biography", STRING)
}

val userHdProfilePicFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaUserClass().name)?.typeName ?: error("User POJO not found")
    metaSerializerField(pojo, "hd_profile_pic_url_info", PROFILE_PIC_URL_INFO)
}

val userFriendshipStatusFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaUserClass().name)?.typeName ?: error("User POJO not found")
    metaSerializerField(pojo, "friendship_status", RELATIONSHIP_DICT)
}

val userFollowedByFieldFingerprint = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaUserClass().name)?.typeName ?: error("User POJO not found")
    metaSerializerField(pojo, "followed_by", BOOLEAN)
}

val profileHeaderBinderFingerprint = findMethodDirect {
    findMethod { matcher { usingEqStrings("bindFullName") } }.singleOrNull()
        ?: findMethod { matcher { name = "bindView"; usingEqStrings("ProfileHeaderBinderGroup.bindView") } }.single()
}

val userUpdatedCallbackFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass(PROFILE_FRAGMENT)
            usingEqStrings("UserDetailFragment.onUserUpdatedFromNetworkCallback")
        }
    }.single()
}

@get:AllowAbstract
val userTreeIdMethodFingerprint = findMethodDirect {
    val binder = profileHeaderBinderFingerprint()
    val candidates = buildList {
        add(binder)
        binder.declaredClass?.methods?.filter { it.descriptor != binder.descriptor }?.let(::addAll)
    }
    candidates.firstNotNullOf { method ->
        val code = runCatching { method.instructions }.getOrNull() ?: return@firstNotNullOf null
        code.indices.firstNotNullOfOrNull { at ->
            if (code[at].literal != ID_HASH.toLong()) return@firstNotNullOfOrNull null
            ((at + 1)..minOf(code.lastIndex, at + 4)).firstNotNullOfOrNull { idx ->
                code[idx].methodRef?.takeIf { ref ->
                    ref.returnTypeName == STRING && ref.paramTypeNames == listOf("int")
                }
            }
        }
    }
}

val userCacheClassFingerprint = findClassDirect {
    val user = metaUserClass().name
    findClass {
        matcher {
            addField { type = USER_SESSION }
            addField { type = CONCURRENT_MAP }
        }
    }.single { cls ->
        cls.methods.any { Modifier.isStatic(it.modifiers) && it.paramTypeNames == listOf(USER_SESSION) && it.returnTypeName == cls.name } &&
            cls.methods.any { !Modifier.isStatic(it.modifiers) && it.paramTypeNames == listOf(STRING) && it.returnTypeName == user }
    }
}

val userBiographyGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaUserClass().name, "biography", STRING) ?: usesSerializedField(userBiographyFieldFingerprint())
}

val userHdProfilePicGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaUserClass().name, "hd_profile_pic_url_info", PROFILE_PIC_URL_INFO) ?: usesSerializedField(userHdProfilePicFieldFingerprint())
}

val userFriendshipStatusGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaUserClass().name, "friendship_status", null) ?: usesSerializedField(userFriendshipStatusFieldFingerprint())
}

@get:AllowAbstract
val relationshipFollowedByGetterFingerprint = findMethodDirect { relationshipFlagGetter("followed_by") }

val userFollowedByGetterFingerprint = findMethodDirect {
    pandoGetterOrNull(metaUserClass().name, "followed_by", BOOLEAN) ?: usesSerializedField(userFollowedByFieldFingerprint())
}

@get:AllowAbstract
val relationshipFollowingGetterFingerprint = findMethodDirect { relationshipFlagGetter("following") }

private const val PROFILE_FRAGMENT = "com.instagram.profile.fragment.UserDetailFragment"
private const val VIEW_MODEL = "com.instagram.profile.fragment.UserDetailViewModel"
private const val OP_CONST_STRING = 0x1a
private const val OP_CONST_STRING_JUMBO = 0x1b
private const val OP_IGET_OBJECT = 0x54
private const val OP_MOVE_OBJECT = 0x07
private const val OP_MOVE_OBJECT_FROM16 = 0x08
private const val OP_MOVE_OBJECT_16 = 0x09
private const val OP_MOVE_RESULT_OBJECT = 0x0c
private val READS_FIRST = listOf(0x0f..0x11, 0x1d..0x1f, 0x27..0x27, 0x32..0x3d, 0x4b..0x51, 0x59..0x5f, 0x67..0x6d, 0x6e..0x78)
private const val OP_INVOKE_INTERFACE = 0x72

private fun List<InstructionData>.keyed(key: Int, tree: String, returns: String): MethodData? =
    indices.mapNotNull { at ->
        if (this[at].literal != key.toLong()) return@mapNotNull null
        this.getOrNull(at + 1)?.methodRef?.takeIf {
            this[at + 1].opcode == OP_INVOKE_INTERFACE && it.declaredClassName == tree && it.returnTypeName == returns &&
                it.paramTypeNames == listOf("int")
        }
    }.distinctBy { it.descriptor }.singleOrNull()

private fun List<InstructionData>.treeCall(from: Int, until: Int, tree: String, vararg params: String): Int? =
    (from..minOf(until, size - 1)).firstOrNull {
        this[it].opcode == OP_INVOKE_INTERFACE && this[it].methodRef?.let { m ->
            m.declaredClassName == tree && m.returnTypeName == tree && m.paramTypeNames == params.toList()
        } == true
    }

private fun List<InstructionData>.stringIn(before: Int, register: Int): String? {
    var reg = register
    for (i in before - 1 downTo 0) {
        val ins = this[i]
        if (ins.registerCount == 0 || ins.register(0) != reg) continue
        when (ins.opcode) {
            OP_CONST_STRING, OP_CONST_STRING_JUMBO -> return ins.string
            OP_MOVE_OBJECT, OP_MOVE_OBJECT_FROM16, OP_MOVE_OBJECT_16 -> reg = ins.register(1)
            OP_MOVE_RESULT_OBJECT -> return null
            else -> if (READS_FIRST.none { ins.opcode in it }) return null
        }
    }
    return null
}

val screenAnswerValue: DexKitBridge.() -> String = {
    val getters = findMethod {
        matcher { declaredClass(PROFILE_FRAGMENT); paramCount = 0; addInvoke { name = "getValue"; paramCount = 0 } }
    }.filter { !Modifier.isStatic(it.modifiers) && '.' in it.returnTypeName }
    val readers = findMethod {
        matcher {
            usingNumbers("friendship_status".hashCode(), "followed_by".hashCode())
            addInvoke { declaredClass(PROFILE_FRAGMENT); paramCount = 0 }
        }
    }
    if (readers.isEmpty()) {
        // On field-backed profiles FollowsYou reads the bound user directly.
        userFriendshipStatusFieldFingerprint()
        usesSerializedField(userFollowedByFieldFingerprint())
    }
    val found = readers.flatMap { reader ->
        val code = reader.instructions
        code.indices.mapNotNull { at ->
            val getter = getters.firstOrNull { it.descriptor == code[at].methodRef?.descriptor } ?: return@mapNotNull null
            val read = (at + 1..minOf(at + 12, code.size - 1)).firstOrNull { code[it].opcode == OP_IGET_OBJECT } ?: return@mapNotNull null
            val tree = code[read].fieldRef ?: return@mapNotNull null
            val t = tree.typeName
            val reinterpretAt = code.treeCall(read + 1, read + 3, t, "int") ?: return@mapNotNull null
            val type = code.subList(read + 1, reinterpretAt).lastOrNull { it.literal != null }?.literal ?: return@mapNotNull null
            val retypeAt = code.treeCall(reinterpretAt + 1, reinterpretAt + 3, t, "java.lang.String", "int") ?: return@mapNotNull null
            val retype = code[retypeAt].methodRef!!
            val client = code.stringIn(retypeAt, code[retypeAt].register(1)) ?: return@mapNotNull null
            val subtree = code.keyed("friendship_status".hashCode(), t, t) ?: return@mapNotNull null
            val flag = code.keyed("followed_by".hashCode(), t, "java.lang.Boolean") ?: return@mapNotNull null
            val answer = getter.instructions.firstOrNull {
                it.opcode == OP_IGET_OBJECT && it.fieldRef?.declaredClassName == VIEW_MODEL
            }?.fieldRef ?: return@mapNotNull null
            listOf(
                answer.name, tree.declaredClassName, tree.name, code[reinterpretAt].methodRef!!.name, retype.name,
                subtree.name, flag.name, type.toString(), client,
            ).joinToString(";")
        }
    }
    found.distinct().single()
}
