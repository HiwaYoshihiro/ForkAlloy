package io.github.nexalloy.revanced.messenger.media

import io.github.nexalloy.morphe.findFieldDirect
import io.github.nexalloy.morphe.findMethodDirect
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.FieldData
import org.luckypray.dexkit.result.InstructionData
import org.luckypray.dexkit.result.MethodData
import java.lang.reflect.Modifier
import java.util.IdentityHashMap

private const val OP_CONST = 0x14
private const val OP_INSTANCE_OF = 0x20
private const val OP_IGET_BOOLEAN = 0x55
private const val OP_SGET_OBJECT = 0x62
private const val OP_INVOKE_VIRTUAL = 0x6e
private const val OP_INVOKE_STATIC = 0x71
private const val OP_CONST_WIDE_16 = 0x16
private const val OP_CMP_LONG = 0x31
private const val OP_IGET_WIDE = 0x53

private const val STORY_MENU_TAG = "toolbar_click_menu_button"

/**
 * The method that builds the story toolbar's menu, found by the tag it logs.
 *
 * 588 had this inline in `onClick(View)` on the fragment. 589 moved the body into a static
 * `A02(fragment, View, int)` and left `onClick` with nothing but a `packed-switch` that dispatches
 * to it, so matching on the name and signature stopped working while the body was still there.
 *
 * The tag is a literal in the code rather than a resource name, and it occurs exactly once in the
 * whole APK, so the string alone identifies the method on both layouts.
 */
val storyMenuBuilderFingerprint = findMethodDirect {
    findMethod {
        matcher { usingEqStrings(STORY_MENU_TAG) }
    }.single()
}

private class StorySave(bridge: DexKitBridge, code: List<InstructionData>) {
    val isOwn: MethodData
    val ownFlag: InstructionData
    val menuFactory: MethodData
    val controller: MethodData
    val saveable: List<String>
    val id: Long
    val label: Long
    val labelOf: MethodData
    val icon: InstructionData
    val addItem: MethodData

    init {
        val tag = code.indexOfFirst { it.string == STORY_MENU_TAG }
        check(tag >= 0)
        val ownAt = (tag + 1 until code.size).first { i ->
            code[i].opcode == OP_INVOKE_VIRTUAL && code[i].methodRef?.let { it.returnTypeName == "boolean" && it.paramCount == 0 } == true
        }
        isOwn = code[ownAt].methodRef!!
        val fragment = isOwn.declaredClassName
        menuFactory = (ownAt downTo tag).map { code[it] }.first {
            it.opcode == OP_INVOKE_STATIC && it.methodRef?.paramTypeNames == listOf("android.content.Context")
        }.methodRef!!
        ownFlag = (ownAt until code.size).map { code[it] }.first { it.opcode == OP_IGET_BOOLEAN }
        check(ownFlag.fieldRef!!.declaredClassName == fragment)

        // Builds a menu row: static, five parameters, the fragment second and an int last.
        // Locate it after [ownAt] so unrelated branches earlier in `onClick` cannot be picked.
        val addItemAt = (ownAt + 1 until code.size).first { index ->
            val method = code[index].methodRef ?: return@first false
            code[index].opcode == OP_INVOKE_STATIC &&
                method.paramCount == 5 &&
                method.paramTypeNames.getOrNull(1) == fragment &&
                method.paramTypeNames.getOrNull(4) == "int"
        }
        addItem = code[addItemAt].methodRef!!

        val leadingStart = maxOf(0, addItemAt - 16)
        val leading = (leadingStart until addItemAt).map { code[it] }
        val labelOfAt = (addItemAt - 1 downTo leadingStart).first {
            code[it].opcode == OP_INVOKE_STATIC && code[it].methodRef?.returnTypeName == "java.lang.String"
        }
        labelOf = code[labelOfAt].methodRef!!
        icon = leading.last { it.opcode == OP_SGET_OBJECT }

        // <=589 checked `instance-of` inline between [ownAt] and [addItemAt]; 590 extracted those
        // `instance-of` checks into a zero-arg boolean helper on the card controller's base class.
        val inlineTests = (ownAt until addItemAt).firstOrNull { code[it].opcode == OP_INSTANCE_OF }
        if (inlineTests != null) {
            controller = (inlineTests downTo ownAt).map { code[it] }.first {
                it.opcode == OP_INVOKE_STATIC && it.methodRef?.paramTypeNames == listOf(fragment)
            }.methodRef!!
            var i = inlineTests
            val types = mutableListOf<String>()
            while (i < addItemAt && code[i].opcode == OP_INSTANCE_OF) {
                types += code[i].classRef!!.name
                i += 2
            }
            saveable = types
        } else {
            controller = (addItemAt - 1 downTo maxOf(ownAt, addItemAt - 24)).map { code[it] }.first {
                it.opcode == OP_INVOKE_STATIC &&
                    it.methodRef?.paramTypeNames == listOf(fragment) &&
                    it.methodRef?.returnTypeName != "void"
            }.methodRef!!
            val predicateCall = leading.last {
                it.opcode == OP_INVOKE_VIRTUAL &&
                    it.methodRef?.declaredClassName == controller.returnTypeName &&
                    it.methodRef?.paramCount == 0 &&
                    it.methodRef?.returnTypeName == "boolean"
            }.methodRef!!
            // Messenger now overrides this predicate per card. Dispatch on the actual card
            // so both the old type checks and the new overrides retain their conditions.
            saveable = listOf("@${predicateCall.declaredClassName}#${predicateCall.name}")
        }

        // The label resource is the second operand of the String lookup; the item id is the last
        // operand of the row call. Search back from each consumer across [leadingStart] so both
        // 589 (`label` then `id`) and 590 (`id` then `label`) resolve cleanly.
        fun literalIn(register: Int?, from: Int, until: Int): Long? = (until - 1 downTo from).firstOrNull {
            code[it].opcode == OP_CONST && register != null && code[it].registerOrNull(0) == register
        }?.let { code[it].literal }

        label = literalIn(code[labelOfAt].registerOrNull(1), leadingStart, labelOfAt)
            ?: error("no constant feeds the menu row's label lookup")
        id = literalIn(code[addItemAt].registerOrNull(4), leadingStart, addItemAt)
            ?: error("no constant feeds the menu row's id")
    }
}

private val storySaveBridgeCache = IdentityHashMap<DexKitBridge, StorySave>()
private val videoTranscodeBridgeCache = IdentityHashMap<DexKitBridge, MethodData>()
private val videoSizeFieldBridgeCache = IdentityHashMap<DexKitBridge, FieldData>()

private fun <T> cachedPerBridge(cache: IdentityHashMap<DexKitBridge, T>, bridge: DexKitBridge, compute: () -> T): T {
    synchronized(cache) {
        cache.keys.removeAll { !it.isValid }
        cache[bridge]?.let { return it }
    }
    val value = compute()
    synchronized(cache) {
        if (bridge.isValid) cache[bridge] = value
    }
    return value
}

private fun DexKitBridge.storySave(): StorySave = cachedPerBridge(storySaveBridgeCache, this) {
    StorySave(this, storyMenuBuilderFingerprint().instructions)
}

val storyOwnCheckFingerprint = findMethodDirect { storySave().isOwn }
val storyOwnFlagFingerprint = findFieldDirect { storySave().ownFlag.fieldRef!! }
val storyMenuFactoryFingerprint = findMethodDirect { storySave().menuFactory }
val storyCardControllerFingerprint = findMethodDirect { storySave().controller }
val storySaveLabelOfFingerprint = findMethodDirect { storySave().labelOf }
val storySaveIconFingerprint = findFieldDirect { storySave().icon.fieldRef!! }
val storyMenuAddItemFingerprint = findMethodDirect { storySave().addItem }

val storySaveNumbersValue: DexKitBridge.() -> String = {
    val save = storySave()
    "${save.id};${save.label};${save.saveable.joinToString(",")}"
}

val storyMenuHandlerInitFingerprint = findMethodDirect {
    val fragment = storySave().isOwn.declaredClassName
    val handler = findMethod { matcher { usingEqStrings("menu_item_download") } }.single().declaredClassName
    findMethod {
        matcher { declaredClass(handler); name = "<init>"; paramTypes(fragment) }
    }.single()
}

private const val MEDIA_TRANSCODER = "com.facebook.msys.mci.transcoder.DefaultMediaTranscoder"

val videoTranscodeFingerprint = findMethodDirect {
    cachedPerBridge(videoTranscodeBridgeCache, this) {
        findMethod {
            matcher {
                declaredClass(MEDIA_TRANSCODER)
                returnType = "void"
                paramTypes(
                    "com.facebook.msys.mci.TranscodeVideoCompletionCallback", "com.facebook.msys.mci.VideoEdits",
                    "java.lang.String", "java.lang.String", "java.util.Map",
                )
                usingEqStrings("mci_video_passthrough")
            }
        }.single { !Modifier.isStatic(it.modifiers) }
    }
}

val videoSizeFieldFingerprint = findFieldDirect {
    cachedPerBridge(videoSizeFieldBridgeCache, this) {
        val code = videoTranscodeFingerprint().instructions
        // Multiple bitrate calculations use 8000. The passthrough comparison uses
        // the duration and original file size from the Uri metadata reader.
        val meta = videoMetadataReaderFingerprint().returnTypeName
        val margin = code.indices.single { i ->
            code[i].opcode == OP_CONST_WIDE_16 && code[i].literal == 8000L &&
                (i + 1..minOf(i + 8, code.lastIndex)).any { code[it].opcode == OP_CMP_LONG } &&
                (maxOf(0, i - 4) until i).any {
                    code[it].opcode == OP_IGET_WIDE && code[it].fieldRef?.declaredClassName == meta
                }
        }
        val comparison = code.drop(margin).first { it.opcode == OP_CMP_LONG }
        val lhs = comparison.registerOrNull(1)
        // Messenger 591 hoists size to a wide register before the bitrate calculation.
        val hoisted = (1 until margin).singleOrNull { i ->
            code[i].opcode in 0x04..0x06 && code[i].registerOrNull(0) == lhs &&
                code[i - 1].opcode == OP_IGET_WIDE && code[i - 1].registerOrNull(0) == code[i].registerOrNull(1) &&
                code[i - 1].fieldRef?.declaredClassName == meta
        }
        if (hoisted != null) return@cachedPerBridge code[hoisted - 1].fieldRef!!
        val reads = (margin downTo 0).map { code[it] }.filter { it.opcode == OP_IGET_WIDE }.take(2)
        val size = reads[1].fieldRef!!
        check(size.declaredClassName == reads[0].fieldRef!!.declaredClassName && size.typeName == "long")
        size
    }
}

val videoMetadataReaderFingerprint = findMethodDirect {
    videoTranscodeFingerprint().invokes.single {
        Modifier.isStatic(it.modifiers) && it.returnTypeName != "void" &&
            it.paramTypeNames == listOf("android.content.Context", "android.net.Uri", "boolean")
    }
}
