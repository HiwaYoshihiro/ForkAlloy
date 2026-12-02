package io.github.nexalloy.morphe.google.discover

import app.morphe.extension.shared.Logger
import io.github.nexalloy.isStatic
import io.github.nexalloy.patch
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.util.concurrent.ConcurrentHashMap

val FilterDiscoverAds = patch(
    name = "Filter Discover ads",
    description = "Filters promoted ad cards from the Google Discover feed.",
) {
    ::streamRenderableListFingerprint.hookMethod {
        after { param ->
            val items = param.result as? List<*> ?: return@after
            if (items.isEmpty()) return@after

            val fp = DiscoverAdFilter.fastFingerprint(items)
            val prev = DiscoverAdFilter.lastSnapshot
            if (prev != null && prev.fingerprint == fp) {
                val cached = prev.filteredRef?.get()
                if (cached != null) {
                    param.result = cached
                    return@after
                }
                if (prev.filteredRef == null) return@after
            }

            var removed = 0
            var filtered: ArrayList<Any?>? = null
            for (i in items.indices) {
                val item = items[i]
                val key = item?.let(DiscoverAdFilter::stableItemKey)
                if (key != null && DiscoverAdFilter.isAdItem(key)) {
                    if (filtered == null) {
                        filtered = ArrayList<Any?>(items.size).apply {
                            for (j in 0 until i) add(items[j])
                        }
                    }
                    removed++
                    Logger.printDebug { "Discover: blocked ad key=$key" }
                } else {
                    filtered?.add(item)
                }
            }

            if (removed == 0 || filtered == null) {
                DiscoverAdFilter.lastSnapshot = DiscoverAdFilter.Snapshot(fp, null)
            } else {
                Logger.printDebug { "Discover: removed $removed ad(s) from ${items.size} items" }
                DiscoverAdFilter.lastSnapshot = DiscoverAdFilter.Snapshot(fp, WeakReference(filtered))
                param.result = filtered
            }
        }
    }
}

internal object DiscoverAdFilter {
    class Snapshot(val fingerprint: Long, val filteredRef: WeakReference<List<Any?>>?)

    private val instanceFieldsCache = ConcurrentHashMap<Class<*>, List<Field>>()
    private val nonSliceClasses = ConcurrentHashMap.newKeySet<Class<*>>()

    @Volatile
    var lastSnapshot: Snapshot? = null

    fun isAdItem(key: String): Boolean = key.contains("feedads", ignoreCase = true)

    fun stableItemKey(item: Any): String? {
        val cls = item.javaClass
        if (cls in nonSliceClasses) return null

        val fields = instanceFieldsCache.getOrPut(cls) { stringFieldsOf(cls) }
        if (fields.isEmpty()) {
            nonSliceClasses.add(cls)
            return null
        }

        for (f in fields) {
            val value = runCatching { f.get(item) as? String }.getOrNull()
            if (!value.isNullOrBlank()) return "${cls.simpleName}#$value"
        }

        return null
    }

    fun fastFingerprint(items: List<*>): Long {
        var hash = items.size.toLong()
        val step = (items.size / 3).coerceAtLeast(1)
        var i = 0
        var n = 0
        while (i < items.size && n < 4) {
            hash = hash * 31L + System.identityHashCode(items[i]).toLong()
            i += step
            n++
        }
        return hash
    }

    private fun stringFieldsOf(cls: Class<*>): List<Field> =
        generateSequence(cls) { it.superclass }
            .takeWhile { it != Any::class.java }
            .flatMap { it.declaredFields.asSequence() }
            .filter { !it.isStatic && !it.isSynthetic && it.type == String::class.java }
            .filter { runCatching { it.isAccessible = true }.isSuccess }
            .toList()
}
