package io.github.nexalloy.revanced.zalo.download

import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

internal object ZaloModel {
    private val allFieldsCache = ConcurrentHashMap<Class<*>, List<Field>>()
    private val intFieldsCache = ConcurrentHashMap<Class<*>, List<Field>>()

    private fun fields(type: Class<*>): List<Field> = allFieldsCache.getOrPut(type) {
        val out = ArrayList<Field>()
        var c: Class<*>? = type
        while (c != null && c != Any::class.java) {
            for (f in c.declaredFields) {
                if (Modifier.isStatic(f.modifiers)) continue
                if (runCatching { f.isAccessible = true }.isSuccess) out += f
            }
            c = c.superclass
        }
        out
    }

    private fun intFields(type: Class<*>): List<Field> = intFieldsCache.getOrPut(type) {
        fields(type).filter { it.type == Int::class.javaPrimitiveType }
    }

    fun valueOfType(host: Any, type: Class<*>): Any? {
        for (f in fields(host.javaClass)) {
            if (!type.isAssignableFrom(f.type)) continue
            return runCatching { f.get(host) }.getOrNull()
        }
        return null
    }

    fun holdsInt(host: Any, value: Int): Boolean {
        for (f in intFields(host.javaClass)) {
            if (runCatching { f.getInt(host) == value }.getOrDefault(false)) return true
        }
        return false
    }

    fun reachable(host: Any, type: Class<*>): Any? {
        if (type.isInstance(host)) return host
        for (f in fields(host.javaClass)) {
            if (f.type.isPrimitive || f.type.name.startsWith("java.") || f.type.name.startsWith("android.")) continue
            val value = runCatching { f.get(host) }.getOrNull() ?: continue
            if (type.isInstance(value)) return value
            value.javaClass.methods.firstOrNull { it.parameterCount == 0 && it.returnType == type }
                ?.let { m -> runCatching { m.invoke(value) }.getOrNull()?.let { return it } }
        }
        return null
    }

    fun find(host: Any, type: Class<*>, depth: Int = 3): Any? {
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Any, Boolean>())
        fun go(node: Any, left: Int): Any? {
            if (type.isInstance(node)) return node
            if (left == 0 || !seen.add(node)) return null
            node.javaClass.declaredMethods.firstOrNull { !Modifier.isStatic(it.modifiers) && it.parameterCount == 0 && it.returnType == type }
                ?.let { m -> runCatching { m.isAccessible = true; m.invoke(node) }.getOrNull()?.let { return it } }
            for (f in fields(node.javaClass)) {
                val name = f.type.name
                if (f.type.isPrimitive || name.startsWith("java.") || name.startsWith("android.") || name.startsWith("kotlin.")) continue
                val value = runCatching { f.get(node) }.getOrNull() ?: continue
                go(value, left - 1)?.let { return it }
            }
            return null
        }
        return go(host, depth)
    }
}
