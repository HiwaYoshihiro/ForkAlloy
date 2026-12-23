package io.github.nexalloy.revanced.instagram.dm

import io.github.nexalloy.AllowAbstract
import app.morphe.extension.shared.Logger
import io.github.nexalloy.PatchExecutor
import io.github.nexalloy.morphe.Opcode
import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findFieldListDirect
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.revanced.shared.MetaFieldAccessor
import io.github.nexalloy.revanced.shared.metaFieldAccessor
import io.github.nexalloy.revanced.shared.metaMediaClass
import io.github.nexalloy.revanced.shared.metaPojoFieldOrNull
import io.github.nexalloy.revanced.shared.metaSerializerField
import io.github.nexalloy.revanced.shared.pandoGetterOrNull
import io.github.nexalloy.revanced.shared.usesSerializedField
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.query.enums.StringMatchType
import org.luckypray.dexkit.query.matchers.MethodMatcher
import org.luckypray.dexkit.result.ClassData
import org.luckypray.dexkit.result.FieldData
import org.luckypray.dexkit.result.MethodData

private const val DIRECT_THREAD_KEY = "com.instagram.model.direct.DirectThreadKey"
private const val STRING = "java.lang.String"
private const val LIST = "java.util.List"

private val INSTANCE_FIELD_WRITES: Set<Int> = setOf(
    Opcode.IPUT,
    Opcode.IPUT_WIDE,
    Opcode.IPUT_OBJECT,
    Opcode.IPUT_BOOLEAN,
    Opcode.IPUT_BYTE,
    Opcode.IPUT_CHAR,
    Opcode.IPUT_SHORT,
).mapTo(mutableSetOf()) { it.opCode }

private object ResolveCache {
    private var owner: java.lang.ref.WeakReference<DexKitBridge>? = null
    private val entries = HashMap<String, Any>()

    @Synchronized
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> resolve(bridge: DexKitBridge, key: String, compute: DexKitBridge.() -> T): T {
        if (owner?.get() !== bridge) {
            owner = java.lang.ref.WeakReference(bridge)
            entries.clear()
        }
        entries[key]?.let { return it as T }
        return bridge.compute().also { entries[key] = it }
    }
}

private fun <T : Any> DexKitBridge.once(key: String, compute: DexKitBridge.() -> T): T =
    ResolveCache.resolve(this, key, compute)

private fun DexKitBridge.methodsUsingStrings(
    strings: List<String>,
    extra: MethodMatcher.() -> Unit = {},
): List<MethodData> {
    val exact = findMethod {
        matcher {
            usingStrings(strings, StringMatchType.Equals)
            extra()
        }
    }
    if (exact.isNotEmpty()) return exact

    return findMethod {
        matcher {
            usingStrings(strings, StringMatchType.Contains)
            extra()
        }
    }
}

private val MESSAGE_MARKER_STRINGS = listOf(
    "item_id", "user_id", "text", "timestamp", "hide_in_thread", "thread_key",
)

private fun DexKitBridge.messageParserClass(): ClassData = once("messageParserClass") {
    val candidates = methodsUsingStrings(MESSAGE_MARKER_STRINGS)
    if (candidates.isEmpty()) throw Exception("Direct message deserializer not found")

    val preferred = candidates.firstOrNull { it.declaredClass?.methods?.any(::isJsonEntryPoint) == true }
    (preferred ?: candidates.first()).declaredClass
        ?: throw Exception("Direct message deserializer has no declaring class")
}

private fun isJsonEntryPoint(method: MethodData) =
    method.name == "parseFromJson" || method.name == "unsafeParseFromJson"

private val MESSAGE_FIELD_KEYS = listOf(
    "item_id",
    "client_context",
    "user_id",
    "is_sent_by_viewer",
    "hide_in_thread",
    "timestamp",
    "media",
    "voice_media",
    "raven_media",
    "visual_media",
    "is_disappearing",
    "message_ephemeral_lifetime_ms",
    "message_expiration_timestamp_ms",
)

private fun DexKitBridge.messageFields(): Map<String, FieldData> = once("messageFields") {
    val parser = messageParserClass()
    val parserSuper = parser.superClass?.name
    val jsonMethods = parser.methods.filter(::isJsonEntryPoint)
    val helperClasses = jsonMethods
        .flatMap { it.invokes }
        .mapNotNull { it.declaredClass }
        .filter { cls ->
            cls.name != parser.name &&
                (parserSuper == null || cls.superClass?.name == parserSuper || !cls.name.startsWith("com.instagram."))
        }
        .distinctBy { it.name }
    val searchMethods = buildList {
        addAll(parser.methods)
        helperClasses.forEach { addAll(it.methods) }
        // Fallback if future builds split base field parsing into another DirectMessage helper class.
        if (helperClasses.isEmpty()) {
            methodsUsingStrings(MESSAGE_MARKER_STRINGS)
                .mapNotNull { it.declaredClass }
                .filter { it.name != parser.name && (parserSuper == null || it.superClass?.name == parserSuper) }
                .distinctBy { it.name }
                .forEach { addAll(it.methods) }
        }
    }
    val found = HashMap<String, FieldData>(MESSAGE_FIELD_KEYS.size)
    val cachedInstructions = HashMap<MethodData, List<org.luckypray.dexkit.result.InstructionData>>()

    for (method in searchMethods) {
        if (found.size == MESSAGE_FIELD_KEYS.size) break

        val used = runCatching { method.usingStrings.toHashSet() }.getOrNull()
        if (used != null && MESSAGE_FIELD_KEYS.none { !found.containsKey(it) && it in used }) continue

        val instructions = cachedInstructions.getOrPut(method) {
            runCatching { method.instructions }.getOrNull().orEmpty()
        }
        if (instructions.isEmpty()) continue

        for (key in MESSAGE_FIELD_KEYS) {
            if (found.containsKey(key)) continue
            val keyIndex = instructions.indexOfFirst { it.string == key }
            if (keyIndex < 0) continue

            instructions.asSequence()
                .drop(keyIndex + 1)
                .firstOrNull { it.opcode in INSTANCE_FIELD_WRITES }
                ?.fieldRef
                ?.let { found[key] = it }
        }
    }
    for (key in MESSAGE_FIELD_KEYS) {
        if (found.containsKey(key)) continue
        val pools = findMethod {
            matcher { usingEqStrings(key); paramTypes("int"); returnType = STRING }
        }.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.descriptor }.toSet()
        if (pools.isEmpty()) continue
        val sites = searchMethods.flatMap { method ->
            val code = cachedInstructions.getOrPut(method) {
                runCatching { method.instructions }.getOrNull().orEmpty()
            }
            if (code.isEmpty()) return@flatMap emptyList()
            code.indices.filter { at ->
                code[at].methodRef?.descriptor in pools && code.drop(at + 1).take(4)
                    .any { it.methodRef?.let { m -> m.name == "equals" && m.declaredClassName == STRING } == true }
            }.map { at -> code.drop(at + 1).firstOrNull { it.opcode in INSTANCE_FIELD_WRITES }?.fieldRef }
        }
        sites.singleOrNull()?.let { found[key] = it }
    }
    found
}

private fun DexKitBridge.messageField(key: String): FieldData =
    messageFields()[key] ?: throw Exception("No field stored for direct message JSON key '$key'")

internal val messageItemIdField = findFieldDirect { messageField("item_id") }

internal val messageClientContextField = findFieldDirect { messageField("client_context") }

internal val messageUserIdField = findFieldDirect { messageField("user_id") }

internal val messageSentByViewerField = findFieldDirect { messageField("is_sent_by_viewer") }

internal val messageHideInThreadField = findFieldDirect { messageField("hide_in_thread") }

internal val messageTimestampField = findFieldDirect { messageField("timestamp") }

internal val messageMediaField = findFieldDirect { messageField("media") }

internal val messageVoiceMediaField = findFieldDirect { messageField("voice_media") }

internal val messageRavenMediaField = findFieldDirect { messageField("raven_media") }

internal val messageVisualMediaField = findFieldDirect { messageField("visual_media") }

internal val messageIsDisappearingField = findFieldDirect { messageField("is_disappearing") }

internal val messageEphemeralLifetimeField = findFieldDirect { messageField("message_ephemeral_lifetime_ms") }

internal val messageExpirationTimestampField = findFieldDirect { messageField("message_expiration_timestamp_ms") }

private const val AUDIO_INFO = "com.instagram.api.schemas.AudioInfoIntf"

/**
 * Instagram 457 stopped handing out a ready-made "playable" for a voice message. The voice model
 * carries the audio as a plain Media field now, and the recording's address is the `audio_src`
 * entry of that media's audio info. Both hops are found by type and by the JSON key the serializer
 * writes, so neither depends on an obfuscated name.
 */
internal val voiceMediaField = findFieldDirect {
    val media = metaMediaClass().name
    val candidates = messageField("voice_media").type.fields.filter { it.typeName == media }
    candidates.singleOrNull() ?: candidates.first()
}

internal val voiceMediaPojoField = findFieldDirect {
    metaPojoFieldOrNull(metaMediaClass().name) ?: error("Media POJO field not found")
}

internal val voiceAudioInfoField = findFieldDirect {
    val pojo = metaPojoFieldOrNull(metaMediaClass().name)?.typeName ?: error("Media POJO not found")
    metaSerializerField(pojo, "audio", AUDIO_INFO)
}

internal val voiceAudioInfoMethod = findMethodDirect {
    val media = metaMediaClass().name
    pandoGetterOrNull(media, "audio", AUDIO_INFO)
        ?: findMethod {
            matcher {
                declaredClass(media)
                paramCount = 0
                returnType = AUDIO_INFO
            }
        }.filterNot { it.isStaticMethod() }.let { methods ->
            if (methods.isEmpty()) usesSerializedField(voiceAudioInfoField())
            methods.single()
        }
}

@get:AllowAbstract
internal val voiceAudioSrcMethod = findMethodDirect {
    // The JSON key is written by whichever method serialises the audio info, and several build
    // files mention "audio_src". The real getter is the one whose value is stored under it, so
    // read the string's position and take the invoke that produced the value just before it.
    val getters = findMethod { matcher { usingEqStrings("audio_src") } }
        .flatMap { method ->
            val code = runCatching { method.instructions }.getOrNull().orEmpty()
            code.indices.mapNotNull { at ->
                if (code[at].string != "audio_src") return@mapNotNull null
                code.take(at).lastOrNull { ins ->
                    val ref = ins.methodRef ?: return@lastOrNull false
                    ref.declaredClassName == AUDIO_INFO && ref.returnTypeName == STRING && ref.paramCount == 0
                }?.methodRef
            }
        }
        .distinctBy { it.descriptor }
    getters.singleOrNull() ?: getters.firstOrNull() ?: error("no audio_src getter")
}

/**
 * Holds the three reflection members [VoiceAudio.url] needs. A patch fills them from its own scope
 * (only a patch can turn a direct-find property into a java.lang.reflect member), then anything in
 * this package can ask for a voice message's address.
 */
internal object VoiceAudio {
    @Volatile var mediaField: java.lang.reflect.Field? = null
    @Volatile var infoAccessor: MetaFieldAccessor? = null
    @Volatile var srcMethod: java.lang.reflect.Method? = null

    fun bind(executor: PatchExecutor) = with(executor) {
        mediaField = ::voiceMediaField.field.apply { isAccessible = true }
        infoAccessor = metaFieldAccessor(
            ::voiceMediaPojoField.fieldOrNull,
            ::voiceAudioInfoField,
            ::voiceAudioInfoMethod,
        ).also { check(it.isAvailable) { "voice audio info accessor not found" } }
        srcMethod = ::voiceAudioSrcMethod.method.apply { isAccessible = true }
    }

    /** The address of a voice message's recording, or null when this build stores it elsewhere. */
    fun url(voice: Any?): String? {
        if (voice == null) return null
        val media = runCatching { mediaField?.get(voice) }.getOrNull() ?: return null
        val info = runCatching { infoAccessor?.get(media) }.getOrNull() ?: return null
        return runCatching { srcMethod?.invoke(info) as? String }.getOrNull()
    }
}

private fun MethodData.isStaticMethod() = java.lang.reflect.Modifier.isStatic(modifiers)

internal val messageParseMethod = findMethodDirect {
    messageParserClass().methods.first(::isJsonEntryPoint)
}

private fun DexKitBridge.messageDeleteJob(): ClassData = once("messageDeleteJob") {
    // 457 moved the local delete off the table and into a disk job. The job still carries the two
    // SQL fragments that identify it, and its constructor is handed (thread, item id, client id).
    findMethod { matcher { usingEqStrings("Both message ID and client context is null.") } }
        .single().declaredClass
        ?: error("Message delete job has no declaring class")
}

private fun DexKitBridge.messageRowDelete(): MethodData = once("messageRowDelete") {
    // The method that runs the job: it takes the thread and the two message ids, looks the message
    // up, and hands the job to the disk queue. That is the point the patch cancels on.
    val job = messageDeleteJob().name
    findMethod {
        matcher {
            returnType = "void"
            addInvoke { declaredClass(job); name = "<init>" }
        }
    }.single { m ->
        m.paramTypeNames.any { it == DIRECT_THREAD_KEY } && m.paramTypeNames.count { it == STRING } >= 2
    }
}

/**
 * The class that maps messages to SQLite rows. 457 no longer exposes a row delete on it, so it is
 * anchored on the one method that does the mapping: it takes the message and a ByteArrayOutputStream
 * and returns ContentValues.
 */
private fun DexKitBridge.messageTableClass(): ClassData = once("messageTableClass") {
    // NexAlloy: Instagram 460+ adds a second (row, ByteArrayOutputStream) -> ContentValues writer
    // on another SQLite table. Anchor on DirectMessageSQLiteTable.parseMessage first.
    findMethod {
        matcher {
            usingEqStrings("DirectMessageSQLiteTable.parseMessage")
            paramTypes("byte[]")
        }
    }.singleOrNull()?.declaredClass
        ?: findMethod {
            matcher {
                returnType = "android.content.ContentValues"
                paramCount = 2
                paramTypes(null, "java.io.ByteArrayOutputStream")
            }
        }.single { it.paramTypeNames[0] != "java.lang.Object" }.declaredClass
        ?: error("Message row writer has no declaring class")
}

internal val messageRowDeleteMethod = findMethodDirect { messageRowDelete() }

private fun DexKitBridge.threadRemoveMessage(): MethodData = once("threadRemoveMessage") {
    // The store method that runs the delete job is already the removal entry point: it is what
    // the thread calls, and it carries (thread, item id, client id) so the patch can cancel it.
    messageRowDelete()
}

internal val threadRemoveMessageMethod = findMethodDirect { threadRemoveMessage() }

internal val listRemoveMessageMethod = findMethodDirect {
    val removal = threadRemoveMessage()
    removal.invokes.firstOrNull {
        it.returnTypeName == "boolean" && it.paramTypeNames == listOf(STRING, LIST)
    } ?: findMethod {
        matcher {
            addCaller(removal.descriptor)
            paramTypes(STRING, LIST)
            returnType = "boolean"
        }
    }.first()
}

private fun DexKitBridge.messageClassName(): String = once("messageClassName") {
    val base = messageField("item_id").declaredClassName
    findClass { matcher { superClass(base) } }.firstOrNull()?.name ?: base
}

internal val threadStateLookupMethod = findMethodDirect {
    val removal = threadRemoveMessage()
    removal.invokes.firstOrNull {
        it.className == removal.className && it.paramTypeNames == listOf(DIRECT_THREAD_KEY)
    } ?: findMethod {
        matcher {
            addCaller(removal.descriptor)
            declaredClass(removal.className)
            paramTypes(DIRECT_THREAD_KEY)
        }
    }.first()
}

internal val threadFindMessageMethod = findMethodDirect {
    val removal = threadRemoveMessage()
    val messageClass = messageClassName()
    removal.invokes.firstOrNull {
        it.paramTypeNames == listOf(STRING) && it.returnTypeName == messageClass
    } ?: findMethod {
        matcher {
            addCaller(removal.descriptor)
            paramTypes(STRING)
            returnType = messageClass
        }
    }.first()
}

internal val threadMergeMethod = findMethodDirect {
    methodsUsingStrings(listOf("messageIsDirectlyCreatedFromEBResponse", " will replace cached message")) {
        returnType = "void"
        paramCount = 6
    }.single()
}

internal val messageToRowMethod = findMethodDirect {
    val table = messageTableClass().name
    findMethod {
        matcher {
            declaredClass(table)
            returnType = "android.content.ContentValues"
            paramCount = 2
        }
    }.single {
        it.paramTypeNames[1] == "java.io.ByteArrayOutputStream" &&
            it.paramTypeNames[0] != "java.lang.Object"
    }
}

internal val messageFromBlobMethod = findMethodDirect {
    val table = messageTableClass().name
    methodsUsingStrings(listOf("DirectMessageSQLiteTable.parseMessage")) {
        declaredClass(table)
    }.single { it.paramTypeNames == listOf("byte[]") }
}

internal val messageTableGetterMethod = findMethodDirect {
    val table = messageTableClass().name
    findMethod {
        matcher {
            declaredClass(table)
            paramTypes("com.instagram.common.session.UserSession")
            returnType = table
        }
    }.single { java.lang.reflect.Modifier.isStatic(it.modifiers) }
}

private const val OP_IGET_WIDE = 0x53
private const val OP_SGET_WIDE = 0x61

internal val presenceTextMethod = findMethodDirect {
    findMethod {
        matcher {
            paramTypes("android.content.res.Resources", "java.util.List")
            returnType = STRING
            usingNumbers(480, 10080)
        }
    }.single { !it.isStaticMethod() }
}

internal val presenceLastActiveField = findFieldDirect {
    presenceTextMethod().instructions.first { it.opcode == OP_IGET_WIDE }.fieldRef!!
}

/**
 * Instagram 457 inlined the "is this person active right now" test: instead of calling a static
 * helper it reads a boolean straight off the presence item, and the 8h/7d window constants are
 * gone from this method. The boolean is the one read alongside the last-active timestamp.
 */
internal val presenceActiveField = findFieldDirect {
    val text = presenceTextMethod()
    val item = presenceLastActiveField().declaredClassName
    text.instructions
        .firstOrNull { it.opcode == OP_IGET_BOOLEAN && it.fieldRef?.declaredClassName == item }
        ?.fieldRef
        ?: run {
            // NexAlloy: Instagram 460+ moved the active-now boolean read into a helper method
            // invoked by presenceTextMethod with (presenceItem, long) -> boolean.
            val helper = text.instructions.mapNotNull { it.methodRef }.firstOrNull { m ->
                m.returnTypeName == "boolean" &&
                    item in m.paramTypeNames &&
                    (m.declaredClassName == text.declaredClassName || m.paramTypeNames.size == 2)
            } ?: error("presence active helper not found from ${text.descriptor}")
            helper.instructions
                .first { it.opcode == OP_IGET_BOOLEAN && it.fieldRef?.declaredClassName == item }
                .fieldRef!!
        }
}

private const val OP_IGET_BOOLEAN = 0x55
private const val OP_SGET_OBJECT = 0x62
private val OP_IF_ZERO = setOf(0x38, 0x39)

private fun DexKitBridge.messageActionMenu(): MethodData = once("messageActionMenu") {
    findMethod { matcher { usingEqStrings("DirectThreadFragment.showMessageActionDialog") } }.single()
}

internal val messageMenuActionGuardsFingerprint = findFieldListDirect {
    val menu = messageActionMenu()
    val models = menu.paramTypeNames.toSet()
    val code = menu.instructions
    code.indices.filter { at ->
        val f = code[at].fieldRef
        code[at].opcode == OP_SGET_OBJECT && f != null && f.typeName == f.declaredClassName
    }.mapNotNull { at ->
        var back = at - 1
        while (back >= 0 && code[back].opcode in OP_IF_ZERO) back--
        val guard = code.getOrNull(back)?.takeIf { it.opcode == OP_IGET_BOOLEAN }?.fieldRef
            ?.takeIf { it.declaredClassName in models } ?: return@mapNotNull null
        guard to code[at].fieldRef!!
    }.distinctBy { (g, a) -> g.descriptor + a.descriptor }.flatMap { (g, a) -> listOf(g, a) }
}

internal val messageMenuModelBuildersFingerprint = findMethodListDirect {
    val model = messageMenuActionGuardsFingerprint().first().declaredClassName
    findMethod {
        matcher {
            name = "invoke"
            paramCount = 0
            addInvoke { declaredClass(model); name = "<init>" }
        }
    }
}

internal val directMediaSaverEntryFingerprint = findMethodDirect {
    val check = findMethod { matcher { usingEqStrings("Invalid message contentType: ") } }.single()
    findMethod {
        matcher { declaredClass(check.declaredClassName); paramTypes(check.paramTypeNames); addInvoke(check.descriptor) }
    }.single { it.isStaticMethod() }
}

internal val messageActionMenuFingerprint = findMethodDirect { messageActionMenu() }

internal val messageMenuLookupFingerprint = findMethodDirect {
    val code = messageActionMenu().instructions
    val at = code.indexOfFirst { it.string == "DirectThreadFragment.showMessageActionDialog" }
    code.drop(at + 1).firstNotNullOf { i -> i.methodRef?.takeIf { '.' in it.returnTypeName && it.returnTypeName != "java.lang.String" } }
}
