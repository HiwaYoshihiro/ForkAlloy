package io.github.nexalloy.revanced.instagram.time

import android.content.Context
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

val ShowPostTime = patch(
    name = "Show a post's exact time",
    description = "Shows the date and time a post went up, like Oct 2, 3:45 PM, instead of how long ago. It does the same for comments.",
) {
    val formatters = ::relativeTimeFormatterMethodsFingerprint.dexMethodList.map { it.toMethod() }
    check(formatters.isNotEmpty()) { "no relative time formatter" }
    val inside = ThreadLocal.withInitial { 0 }

    fun scope(method: java.lang.reflect.Method, applies: (Any?) -> Boolean = { true }) = method.hookMethod {
        before { param -> if (applies(param.thisObject)) inside.set((inside.get() ?: 0) + 1) else param.setObjectExtra("na_out", true) }
        after { param ->
            if (param.getObjectExtra("na_out") == true) return@after
            val now = (inside.get() ?: 0) - 1
            if (now <= 0) inside.remove() else inside.set(now)
        }
    }

    scope(::feedFooterBuilderFingerprint.method)
    // Comment timestamps go through Compose in newer builds or the legacy XML view holder in
    // older builds. Keep both inside best-effort layers so losing one never breaks feed times.
    layer("time:comment-header") {
        val method = ::commentHeaderFingerprint.methodOrNull ?: ::commentComposeHeaderFingerprint.method
        scope(method)
    }
    layer("time:comment-row-xml") {
        val rowTime = ::commentRowTimeFieldFingerprint.fieldOrNull ?: return@layer
        val rowClass = rowTime.declaringClass
        ::commentRowTimeReadersFingerprint.dexMethodList.map { it.toMethod() }.forEach { reader ->
            scope(reader) { self -> self == null || holds(self, rowClass) }
        }
    }

    formatters.forEach { f ->
        f.hookMethod {
            after { param ->
                if ((inside.get() ?: 0) <= 0 || param.result !is String) return@after
                val ctx = param.args[0] as? Context ?: return@after
                val seconds = (param.args[1] as? Number)?.toDouble() ?: return@after
                if (seconds.isNaN() || seconds <= 0 || seconds > Long.MAX_VALUE / 1000.0) return@after
                param.result = TimeFormat.exact(ctx, seconds.toLong() * 1000)
            }
        }
    }
}

private val holdsFieldsCache = ConcurrentHashMap<String, List<Field>>()

private fun holds(self: Any, type: Class<*>): Boolean {
    val cls = self.javaClass
    val fields = holdsFieldsCache.getOrPut(cls.name + ":" + type.name) {
        val out = ArrayList<Field>()
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            for (f in c.declaredFields) {
                if (Modifier.isStatic(f.modifiers) || f.type.isPrimitive) continue
                if (!type.isAssignableFrom(f.type) && !f.type.isAssignableFrom(type)) continue
                if (runCatching { f.isAccessible = true }.isSuccess) out += f
            }
            c = c.superclass
        }
        out
    }
    for (f in fields) {
        if (runCatching { type.isInstance(f.get(self)) }.getOrDefault(false)) return true
    }
    return false
}
