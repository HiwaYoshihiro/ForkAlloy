package io.github.nexalloy.community.ported.device

import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

private const val XIAOMI_CAMERA = "com.android.camera"
private const val XIAOMI_NOTES = "com.miui.notes"
private const val XIAOMI_RECORDER = "com.android.soundrecorder"
private const val SCREEN_RECORDER = "com.miui.screenrecorder"
private const val CONTACTS = "com.android.contacts"
private const val SCANNER = "com.xiaomi.scanner"

private const val ONETRACK = "com.xiaomi.onetrack.OneTrack"
private val onetrackEntryPoints = setOf(
    "track",
    "trackException",
    "trackPluginEvent",
    "trackServiceQualityEvent",
)

private fun disableOneTrack(packageName: String, appName: String) = patch(
    name = "Disable analytics",
    description = "Stops $appName from submitting events through Xiaomi OneTrack.",
    use = false,
) {
    check(lpparam.packageName == packageName)
    val oneTrack = classLoader.loadClass(ONETRACK)
    val disabled = oneTrack.declaredMethods.singleOrNull {
        it.name == "isDisable" && it.parameterCount == 0 && it.returnType == Boolean::class.javaPrimitiveType
    } ?: error("OneTrack.isDisable() changed")
    val eventMethods = oneTrack.declaredMethods.filter {
        it.name in onetrackEntryPoints && it.returnType == Void.TYPE
    }
    check(eventMethods.isNotEmpty()) { "OneTrack event methods were not found" }

    disabled.hookMethod { before { it.result = true } }
    eventMethods.forEach { method -> method.hookMethod { before { it.result = null } } }
}

// The source patch uses this exact NoteTracker log as its fingerprint before returning from initialization.
private val miuiNotesOneTrackInit = findMethodListDirect {
    findMethod {
        matcher {
            usingEqStrings("OneTrack init skipped on international ROM (compliance)")
            returnType = "void"
        }
    }.filter { !Modifier.isAbstract(it.modifiers) }
}

private fun disableMiuiNotesStatistics() = patch(
    name = "Disable analytics",
    description = "Prevents Xiaomi Notes from starting its OneTrack usage statistics client.",
    use = false,
) {
    check(lpparam.packageName == XIAOMI_NOTES)
    val targets = ::miuiNotesOneTrackInit.dexMethodList
    check(targets.size == 1) { "Xiaomi Notes OneTrack initialization changed" }
    targets.single().hookMethod { before { it.result = null } }
}

private val screenRecorderFrameRateSetup = findMethodListDirect {
    findMethod {
        matcher {
            usingEqStrings("Error when set frame value, maxValue = ")
            returnType = "void"
            paramTypes("int", "int")
        }
    }.filter { Modifier.isStatic(it.modifiers) && !Modifier.isAbstract(it.modifiers) }
}

private val stockScreenRecorderFrameRates = listOf(15, 24, 30, 48, 60, 90)
private val additionalScreenRecorderFrameRates = listOf(120, 144, 165, 185)

private fun unlockScreenRecorderHighFrameRates() = patch(
    name = "Add high frame rate choices",
    description = "Adds 120, 144, 165 and 185 fps choices to settings. This runtime hook does not modify the EGL render loop, so captured output above stock rates is unverified.",
    use = false,
) {
    check(lpparam.packageName == SCREEN_RECORDER)
    val targets = ::screenRecorderFrameRateSetup.dexMethodList
    check(targets.size == 1) { "Screen Recorder frame-rate setup changed" }
    val setup = targets.single().toMethod()
    check(Modifier.isStatic(setup.modifiers) && setup.parameterTypes.toList() == listOf(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)) {
        "Screen Recorder frame-rate setup signature changed"
    }
    val owner = setup.declaringClass

    val listFields = owner.declaredFields.filter {
        Modifier.isStatic(it.modifiers) && ArrayList::class.java.isAssignableFrom(it.type)
    }.onEach { it.isAccessible = true }
    val rates = stockScreenRecorderFrameRates.map(Int::toString)
    val extras = additionalScreenRecorderFrameRates.map(Int::toString)
    setup.hookMethod {
        after {
            // Keep the two parallel preference arrays aligned. Skip unrecognized formats.
            val lists = listFields.mapNotNull { field -> field.get(null) as? ArrayList<*> }
            val values = lists.singleOrNull { it == rates } ?: return@after
            val labels = lists.singleOrNull { list ->
                list.size == rates.size && list.indices.all { index ->
                    val text = list[index] as? String ?: return@all false
                    text.startsWith(rates[index]) && text.length > rates[index].length
                }
            } ?: return@after
            val suffix = (labels.first() as String).removePrefix(rates.first())
            if (labels != rates.map { it + suffix }) return@after
            @Suppress("UNCHECKED_CAST")
            (values as ArrayList<String>).addAll(extras)
            @Suppress("UNCHECKED_CAST")
            (labels as ArrayList<String>).addAll(extras.map { it + suffix })
        }
    }
}

internal fun devicePatches(packageName: String): Array<Patch> = when (packageName) {
    XIAOMI_CAMERA -> arrayOf(disableOneTrack(XIAOMI_CAMERA, "Xiaomi Camera"))
    XIAOMI_NOTES -> arrayOf(disableMiuiNotesStatistics())
    SCREEN_RECORDER -> arrayOf(unlockScreenRecorderHighFrameRates())
    CONTACTS -> arrayOf(disableOneTrack(CONTACTS, "Contacts"))
    XIAOMI_RECORDER -> arrayOf(disableOneTrack(XIAOMI_RECORDER, "Recorder"))
    SCANNER -> arrayOf(disableOneTrack(SCANNER, "Scanner"))
    else -> emptyArray()
}
