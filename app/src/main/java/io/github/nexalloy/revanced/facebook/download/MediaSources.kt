package io.github.nexalloy.revanced.facebook.download

import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import io.github.nexalloy.revanced.shared.media.Dash
import java.util.IdentityHashMap
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal object GraphModel {
    private val NO_METHOD = Any()
    private val intMethodCache = ConcurrentHashMap<String, Any>()
    private val zeroMethodCache = ConcurrentHashMap<String, Any>()

    private fun isTree(value: Any?): Boolean {
        var type: Class<*>? = value?.javaClass ?: return false
        while (type != null) {
            if (type.name == TREE_JNI) return true
            type = type.superclass
        }
        return false
    }

    private fun call(model: Any?, name: String, field: Int): Any? {
        model ?: return null
        val m = intMethodCache.getOrPut(model.javaClass.name + "#" + name) {
            runCatching { model.javaClass.getMethod(name, Int::class.javaPrimitiveType) }.getOrDefault(NO_METHOD)
        } as? Method ?: return null
        return runCatching { m.invoke(model, field) }.getOrNull()
    }

    private fun callZero(model: Any?, name: String): Any? {
        model ?: return null
        val m = zeroMethodCache.getOrPut(model.javaClass.name + "#" + name) {
            runCatching { model.javaClass.getMethod(name) }.getOrDefault(NO_METHOD)
        } as? Method ?: return null
        return runCatching { m.invoke(model) }.getOrNull()
    }

    fun isLive(model: Any?) = isTree(model) && callZero(model, "isValidGraphServicesJNIModel") == true

    fun string(model: Any?, field: String) = call(model, "getString", field.hashCode()) as? String
    fun cachedString(model: Any?, field: String) = call(model, "getCachedString", field.hashCode()) as? String
    fun int(model: Any?, field: String) = call(model, "getIntValue", field.hashCode()) as? Int ?: 0
    fun tree(model: Any?, field: String) = if (isLive(model)) call(model, "getTree", field.hashCode())?.takeIf { isTree(it) } else null

    fun typeName(model: Any?): String? = if (!isLive(model)) null else callZero(model, "getTypeName") as? String

    fun isA(value: Any?, className: String): Boolean {
        var type: Class<*>? = value?.javaClass ?: return false
        while (type != null) {
            if (type.name == className) return true
            type = type.superclass
        }
        return false
    }

    fun callGetter(host: Any?, name: String): Any? = callZero(host, name)
}

internal class VideoSource(val videoId: String?, val hd: String?, val manifest: String?)

internal object PlayerSources {
    private const val MAX = 48
    private val ID = Regex("\\d{8,20}")
    private val sources = object : LinkedHashMap<String, VideoSource>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, VideoSource>) = size > MAX
    }

    fun remember(params: Any, idField: Field, hdField: Field, manifestField: Field) {
        val id = idField.get(params) as? String ?: return
        val source = Reflect.fieldOfType(params, VIDEO_DATA_SOURCE) ?: return
        val hd = hdField.get(source)?.toString()
        val manifest = (manifestField.get(source) as? String)?.takeIf { Dash.withinLimits(it) }
        if (hd == null && manifest == null) return
        synchronized(sources) { sources[id] = VideoSource(id, hd, manifest) }
    }

    fun byId(id: String?): VideoSource? = id?.let { synchronized(sources) { sources[it] } }

    fun find(card: Any?): VideoSource? {
        val ids = mutableListOf<String>()
        Reflect.walk(card, 3) { text ->
            if (text.length <= 40) ID.findAll(text).forEach { if (it.value !in ids) ids += it.value }
            false
        }
        return synchronized(sources) { ids.firstNotNullOfOrNull { sources[it] } }
    }
}

internal object Reflect {
    private const val MAX_NODES = 512
    private val NO_FIELD = Any()
    private val typedFieldCache = ConcurrentHashMap<String, Any>()

    fun fieldOfType(host: Any, typeName: String): Any? {
        val field = typedFieldCache.getOrPut(host.javaClass.name + ":" + typeName) {
            var type: Class<*>? = host.javaClass
            var found: Field? = null
            while (type != null && type != Any::class.java && found == null) {
                found = type.declaredFields.firstOrNull { it.type.name == typeName }
                type = type.superclass
            }
            found?.apply { isAccessible = true } ?: NO_FIELD
        } as? Field ?: return null
        return runCatching { field.get(host) }.getOrNull()
    }

    fun walk(host: Any?, maxDepth: Int, keep: (String) -> Boolean): List<String> {
        val found = mutableListOf<String>()
        if (host == null) return found
        val seen = IdentityHashMap<Any, Boolean>().apply { put(host, true) }
        val queue = ArrayDeque<Pair<Any, Int>>().apply { add(host to 0) }
        var nodes = 0
        while (queue.isNotEmpty() && nodes++ < MAX_NODES) {
            val (node, depth) = queue.removeFirst()
            var type: Class<*>? = node.javaClass
            while (type != null && type != Any::class.java) {
                for (field in runCatching { type.declaredFields }.getOrDefault(emptyArray())) {
                    if (Modifier.isStatic(field.modifiers)) continue
                    val value = runCatching { field.isAccessible = true; field.get(node) }.getOrNull() ?: continue
                    if (isText(value)) {
                        val text = value.toString()
                        if (keep(text)) found += text
                        continue
                    }
                    if (value.javaClass.isArray && !value.javaClass.componentType!!.isPrimitive) {
                        val length = java.lang.reflect.Array.getLength(value)
                        for (i in 0 until minOf(length, MAX_ARRAY)) {
                            val item = java.lang.reflect.Array.get(value, i) ?: continue
                            if (isText(item)) item.toString().let { if (keep(it)) found += it }
                        }
                        continue
                    }
                    if (depth >= maxDepth) continue
                    if (value is Iterable<*>) {
                        value.take(16).forEach { item ->
                            if (item != null && isText(item)) item.toString().let { if (keep(it)) found += it }
                            else if (item != null && isFacebook(item) && seen.put(item, true) == null) queue.add(item to depth + 1)
                        }
                        continue
                    }
                    if (isFacebook(value) && seen.put(value, true) == null) queue.add(value to depth + 1)
                }
                type = type.superclass
            }
        }
        return found
    }

    private const val MAX_ARRAY = 256

    private fun isText(value: Any) = value is CharSequence || value.javaClass.name.startsWith("android.net.Uri")

    private fun isFacebook(value: Any) = value.javaClass.name.let { it.startsWith("com.facebook.") || it.startsWith("X.") }
}

internal object Urls {
    fun isHttp(text: String?) = text != null && text.length in 11..8192 &&
        (text.startsWith("https://", true) || text.startsWith("http://", true)) && text.none { it.isWhitespace() }

    private fun path(url: String) = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)

    fun isVideo(url: String): Boolean {
        val p = path(url)
        return p.endsWith(".mp4") || p.endsWith(".m4v") || p.endsWith(".mov") || url.contains("progressive", true)
    }

    fun isImage(url: String): Boolean {
        val p = path(url)
        return p.endsWith(".jpg") || p.endsWith(".jpeg") || p.endsWith(".png") || p.endsWith(".webp") || p.endsWith(".heic")
    }

    fun isFacebookCdn(url: String): Boolean {
        val host = url.substringAfter("://").substringBefore('/').substringBefore('?').lowercase(Locale.ROOT)
        return host.endsWith("fbcdn.net") || host.endsWith("facebook.com") || host.endsWith("cdninstagram.com")
    }
}
