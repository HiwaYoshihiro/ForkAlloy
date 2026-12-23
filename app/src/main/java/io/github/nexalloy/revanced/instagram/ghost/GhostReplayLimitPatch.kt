package io.github.nexalloy.revanced.instagram.ghost

import app.morphe.extension.shared.Logger
import io.github.nexalloy.patch
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

val GhostReplayLimit = patch(
    name = "Ghost replay limit",
    description = "Allows unlimited replays of replayable (view-twice) DM media.",
) {
    ::replayUpdateFingerprint.hookMethod {
        before { param ->
            Logger.printDebug { "Ghost: replay-update blocked" }
            param.result = null
        }
    }

    ::replayParseFromJsonFingerprintList.dexMethodList.forEach { dexMethod ->
        dexMethod.hookMethod {
            after { param ->
                zeroReplayCountFields(param.thisObject)
                val result = param.result
                if (result != null && result !== param.thisObject) zeroReplayCountFields(result)
            }
        }
    }

    ::replaySyncFingerprint.hookMethod {
        before { param ->
            Logger.printDebug { "Ghost: replay-sync blocked" }
            param.result = null
        }
    }
}

private val replayIntFields = ConcurrentHashMap<Class<*>, List<Field>>()

private fun zeroReplayCountFields(obj: Any?) {
    obj ?: return
    val cls = obj.javaClass
    val name = cls.name
    if (cls.isPrimitive || cls.isArray || cls.isEnum || name.startsWith("java.") || name.startsWith("android.")) return
    try {
        val fields = replayIntFields.getOrPut(cls) {
            cls.declaredFields
                .filter { !Modifier.isStatic(it.modifiers) && it.type == Int::class.javaPrimitiveType }
                .onEach { it.isAccessible = true }
        }
        if (fields.isEmpty()) return
        for (f in fields) {
            val value = f.getInt(obj)
            if (value in 1..10) {
                f.setInt(obj, 0)
                Logger.printDebug { "Ghost: zeroed replay-count field ${f.name} = $value" }
            }
        }
    } catch (_: Throwable) {}
}
