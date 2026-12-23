package io.github.nexalloy.revanced.instagram.ghost

import app.morphe.extension.shared.Logger
import io.github.nexalloy.patch
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

val GhostPermanentView = patch(
    name = "Ghost permanent view",
    description = "Makes unexpired view-once and replayable media permanently accessible.",
) {
    ::permanentViewModeFingerprint.hookMethod {
        after { param ->
            val result = param.result ?: return@after
            makeEphemeralPermanent(result)
        }
    }

    ::ephemeralMediaJsonParserFingerprint.hookMethod {
        after { param ->
            param.result?.let { makeEphemeralPermanent(it) }
            param.args.forEach { arg -> if (arg != null) makeEphemeralPermanent(arg) }
        }
    }
}

private val EPHEMERAL_VIEW_MODES = setOf("once", "replayable", "allow_replay")
private const val PERMANENT = "permanent"

private class EphemeralFieldLayout(val longFields: List<Field>, val stringFields: List<Field>)

private val ephemeralLayouts = ConcurrentHashMap<Class<*>, EphemeralFieldLayout>()

internal fun makeEphemeralPermanent(obj: Any) {
    val cls = obj.javaClass
    val name = cls.name
    if (cls.isPrimitive || cls.isArray || cls.isEnum || name.startsWith("java.") || name.startsWith("android.")) return
    try {
        val layout = ephemeralLayouts.getOrPut(cls) {
            val instance = cls.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
            val longs = instance
                .filter { it.type == Long::class.javaPrimitiveType || it.type == Long::class.javaObjectType }
                .onEach { it.isAccessible = true }
            val strings = instance
                .filter { it.type == String::class.java }
                .onEach { it.isAccessible = true }
            EphemeralFieldLayout(longs, strings)
        }
        if (layout.longFields.isEmpty() || layout.stringFields.isEmpty()) return

        val nowSec = System.currentTimeMillis() / 1000L
        val year2100Sec = 4_102_444_800L
        var expireAt: Long? = null

        for (f in layout.longFields) {
            val v = if (f.type == Long::class.javaPrimitiveType) f.getLong(obj)
                else (f.get(obj) as? Long) ?: continue
            if (v in (nowSec + 1) until year2100Sec) {
                expireAt = v
                break
            }
        }

        if (expireAt == null) return

        for (f in layout.stringFields) {
            val v = f.get(obj) as? String ?: continue
            if (v in EPHEMERAL_VIEW_MODES) {
                f.set(obj, PERMANENT)
                Logger.printDebug { "[Ghost] view_mode '$v' → 'permanent' (expireAt=$expireAt)" }
            }
        }
    } catch (e: Throwable) {
        Logger.printException({ "GhostPermanentView failed" }, e)
    }
}
