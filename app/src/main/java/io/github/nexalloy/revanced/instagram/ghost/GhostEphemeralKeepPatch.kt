package io.github.nexalloy.revanced.instagram.ghost

import app.morphe.extension.shared.Logger
import io.github.nexalloy.patch
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

val GhostEphemeralKeep = patch(
    name = "Ghost ephemeral keep",
    description = "Prevents vanish/ephemeral (disappearing) messages from being deleted locally.",
) {
    ::ephemeralVanishLocalDeleteFingerprint.hookMethod {
        before { param ->
            Logger.printDebug { "Ghost: ephemeral vanish-local-delete blocked" }
            param.result = null
        }
    }

    ::ephemeralServerPingFingerprint.hookMethod {
        before { param ->
            Logger.printDebug { "Ghost: ephemeral server-ping blocked" }
            param.result = null
        }
    }

    ::ephemeralExpiryParserFingerprintList.dexMethodList.forEach { dexMethod ->
        dexMethod.hookMethod {
            after { param ->
                val self = param.thisObject
                val result = param.result
                clearExpiryTimestamp(self)
                if (result != null && result !== self) clearExpiryTimestamp(result)
                param.args.forEach { arg ->
                    if (arg != null && arg !== result && arg !== self) clearExpiryTimestamp(arg)
                }
            }
        }
    }
}

private val expiryLongFields = ConcurrentHashMap<Class<*>, List<Field>>()

private fun clearExpiryTimestamp(obj: Any?) {
    obj ?: return
    val cls = obj.javaClass
    val name = cls.name
    if (cls.isPrimitive || cls.isArray || cls.isEnum || name.startsWith("java.") || name.startsWith("android.")) return
    try {
        val fields = expiryLongFields.getOrPut(cls) {
            cls.declaredFields
                .filter { !Modifier.isStatic(it.modifiers) && it.type == Long::class.javaPrimitiveType }
                .onEach { it.isAccessible = true }
        }
        if (fields.isEmpty()) return
        val now = System.currentTimeMillis()
        val year2100 = 4_102_444_800_000L
        for (f in fields) {
            val value = f.getLong(obj)
            if (value in (now + 1) until year2100) {
                f.setLong(obj, 0L)
                Logger.printDebug { "Ghost: zeroed expiry field ${f.name} = $value" }
            }
        }
    } catch (_: Throwable) {}
}
