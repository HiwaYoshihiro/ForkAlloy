package io.github.nexalloy.community.ported.xiaomi

import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

// The CN build uses a frame callback for push registration instead of Firebase.
private val mediaEditorPushSetup = findMethodListDirect {
    findMethod {
        matcher {
            name = "doFrame"
            paramTypes("long")
            returnType = "void"
            usingEqStrings("CNPushAgent", "Not main process, skip register push", "PushClient.register failed")
        }
    }.filter { !Modifier.isAbstract(it.modifiers) }
}

private fun disableEditorPush() = patch(
    name = "Disable push registration",
    description = "Skip the Chinese Media Editor's push registration callback.",
    use = false,
) {
    ::mediaEditorPushSetup.dexMethodList.single().hookMethod { before { it.result = null } }
}

private val calendarOneTrackSetup = findMethodListDirect {
    findMethod {
        matcher {
            returnType = "void"
            paramTypes("android.content.Context")
            usingEqStrings("Cal:D:OneTrackHelper", "initialize()")
        }
    }.filter { !Modifier.isAbstract(it.modifiers) }
}

private fun disableCalendarUsageStatistics() = patch(
    name = "Disable usage statistics",
    description = "Stops Calendar from initializing Xiaomi OneTrack usage statistics.",
    use = false,
) {
    val setup = ::calendarOneTrackSetup.dexMethodList.singleOrNull()
        ?: error("Calendar OneTrack setup method changed")
    setup.hookMethod { before { it.result = null } }
}

internal fun xiaomiPatches(packageName: String): Array<Patch> = when (packageName) {
    "com.miui.mediaeditor" -> arrayOf(disableEditorPush())
    "com.android.calendar" -> arrayOf(disableCalendarUsageStatistics())
    else -> emptyArray()
}
