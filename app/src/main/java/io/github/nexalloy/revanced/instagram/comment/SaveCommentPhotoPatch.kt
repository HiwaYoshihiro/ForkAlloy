package io.github.nexalloy.revanced.instagram.comment

import app.morphe.extension.shared.Logger
import io.github.nexalloy.R
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.instagram.download.I18n
import io.github.nexalloy.revanced.instagram.download.MediaDownloadCore
import io.github.nexalloy.revanced.instagram.download.MediaItem
import io.github.nexalloy.revanced.instagram.download.MediaResolver
import io.github.nexalloy.revanced.instagram.download.MediaSaver
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "[Comment save]"
private const val WALK_DEPTH = 6
private const val WALK_NODES = 4000

private val SAVE_ICONS = listOf(
    "instagram_download_outline_24",
    "instagram_download_24",
    "download_outline_24",
    "instagram_save_outline_24",
)

private object SaveContext {
    @Volatile
    var ctx: android.content.Context? = null
}

private val SAVE_LABELS = listOf(
    "save",
    "action_save",
    "save_media",
    "save_photo",
    "download",
)

val SaveCommentPhoto = patch(
    name = "Save comment photo",
    description = "Adds Save to the menu you get when you hold a comment that has its own photo or GIF. " +
        "It saves the largest size Instagram sent; a GIF keeps its own format.",
) {
    dependsOn(MediaDownloadCore)
    SaveContext.ctx = appContext
    val function0 = classLoader.loadClass("kotlin.jvm.functions.Function0")
    val gifGetter = ::commentGifGetterFingerprint.method.apply { isAccessible = true }
    val commentInterface = gifGetter.declaringClass
    val mediaInfo = ::commentMediaInfoFingerprint.method.apply { isAccessible = true }
    val mediaGetter = ::commentMediaGetterFingerprint.method.apply { isAccessible = true }
    val rowMaker = RowMaker.of(::commentMenuRowCtorFingerprint.constructor.apply { isAccessible = true })
        ?: error("comment menu row shape changed")

    val res = appContext.resources
    val pkg = appContext.packageName
    val icon = SAVE_ICONS.firstNotNullOfOrNull { name -> res.getIdentifier(name, "drawable", pkg).takeIf { it != 0 } }
        ?: error("no download drawable to label the row with")
    val label = SAVE_LABELS.firstNotNullOfOrNull { name -> res.getIdentifier(name, "string", pkg).takeIf { it != 0 } }
        ?: res.getIdentifier("ok", "string", "android").takeIf { it != 0 }
        ?: error("no string to label the row with")

    ::commentMenuRowsFingerprint.hookMethod {
        after { param ->
            @Suppress("UNCHECKED_CAST")
            val rows = param.result as? ArrayList<Any?> ?: return@after
            val sample = rows.firstOrNull { it != null } ?: return@after
            runCatching {
                // The builder is handed the comment's ids, and the list it is about hangs off the
                // view model it belongs to. Both are enough to pick the comment out without asking
                // any other patch to keep state for us.
                val wants = param.args.filterIsInstance<String>().filter { it.isNotEmpty() }.toSet()
                val comment = findRawComment(arrayOf(param.thisObject), commentInterface, wants)
                    ?: return@runCatching
                val target = targetOf(comment, mediaInfo, mediaGetter, gifGetter) ?: return@runCatching
                rows.add(rowMaker.make(sample, icon, label, clickOf(function0, target)))
                Logger.printDebug { "$TAG added a Save row (${if (target.gif) "gif" else "media"})" }
            }.onFailure { Logger.printException({ "$TAG couldn't add the row" }, it) }
        }
    }
}

private class Target(
    val url: String,
    val gif: Boolean,
    val item: MediaItem? = null,
)

private fun targetOf(comment: Any, mediaInfo: Method, mediaGetter: Method, gifGetter: Method): Target? {
    runCatching { gifGetter.invoke(comment) }.getOrNull()?.let { gif ->
        gifUrl(gif)?.let { return Target(it, true) }
    }
    val info = runCatching { mediaInfo.invoke(comment) }.getOrNull() ?: return null
    val media = runCatching { mediaGetter.invoke(info) }.getOrNull() ?: return null
    val ctx = SaveContext.ctx ?: return null
    val item = MediaResolver.single(ctx, media) ?: return null
    return Target(item.url, false, item)
}

private fun clickOf(function0: Class<*>, target: Target): Any =
    Proxy.newProxyInstance(function0.classLoader, arrayOf(function0)) { proxy, method, args ->
        when (method.name) {
            "invoke" -> {
                runCatching { save(target) }
                    .onFailure { Logger.printException({ "$TAG save failed" }, it) }
                null
            }
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "ForkAlloySaveComment"
            else -> null
        }
    }

private fun save(target: Target) {
    val ctx = SaveContext.ctx ?: return
    val item = target.item
    if (!target.gif && item != null) {
        MediaSaver.saveAll(
            ctx,
            listOf(MediaSaver.Job(item, null, "comment", null)),
            I18n.t(ctx, if (item.isVideo) R.string.ig_toast_downloading_video else R.string.ig_toast_downloading_photo),
            I18n.t(ctx, if (item.isVideo) R.string.ig_toast_video_saved else R.string.ig_toast_photo_saved),
        )
        return
    }
    val name = "comment_${System.currentTimeMillis()}"
    MediaSaver.toast(ctx, I18n.t(ctx, R.string.ig_toast_downloading_photo))
    MediaSaver.executor.submit {
        runCatching { MediaSaver.saveAnimated(ctx, target.url, name, null) }
            .onSuccess { MediaSaver.toast(ctx, I18n.t(ctx, R.string.ig_toast_photo_saved)) }
            .onFailure {
                MediaSaver.toast(
                    ctx,
                    I18n.t(ctx, R.string.ig_toast_download_failed, it.message ?: it.javaClass.simpleName),
                )
            }
    }
}

private val idGetterCache = ConcurrentHashMap<Class<*>, List<Method>>()
private val commentWalkFieldCache = ConcurrentHashMap<Class<*>, List<Field>>()

private fun commentWalkFields(cls: Class<*>): List<Field> = commentWalkFieldCache.getOrPut(cls) {
    val out = ArrayList<Field>()
    var c: Class<*>? = cls
    while (c != null && c != Any::class.java && !c.name.startsWith("java.")) {
        for (f in c.declaredFields) {
            if (Modifier.isStatic(f.modifiers) || f.type.isPrimitive) continue
            if (runCatching { f.isAccessible = true }.isSuccess) out += f
        }
        c = c.superclass
    }
    out
}

/**
 * Finds the comment the sheet belongs to. Walking is bounded and cheaper than guessing which field
 * of which holder kept it — Instagram moves that around between builds.
 */
private fun findRawComment(roots: Array<Any?>, iface: Class<*>, ids: Set<String>): Any? {
    if (ids.isEmpty()) return null
    val idGetters = idGetterCache.getOrPut(iface) {
        iface.methods
            .filter { it.parameterCount == 0 && it.returnType == String::class.java && !Modifier.isStatic(it.modifiers) }
            .onEach { it.isAccessible = true }
    }
    if (idGetters.isEmpty()) return null

    val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
    val queue = ArrayDeque<Pair<Any, Int>>()
    for (root in roots) if (root != null) queue.add(root to 0)

    var visited = 0
    while (queue.isNotEmpty() && visited++ < WALK_NODES) {
        val (node, depth) = queue.removeFirst()
        if (!seen.add(node)) continue
        if (node is String || node is Number || node is Boolean || node is Char || node is Enum<*>) continue

        if (iface.isInstance(node)) {
            val hit = idGetters.any { getter ->
                val value = runCatching { getter.invoke(node) as? String }.getOrNull()
                value != null && value.isNotEmpty() && value in ids
            }
            if (hit) return node
        }
        if (depth >= WALK_DEPTH) continue

        when (node) {
            is Collection<*> -> for (child in node) if (child != null) queue.add(child to depth + 1)
            is Map<*, *> -> for (child in node.values) if (child != null) queue.add(child to depth + 1)
            is Array<*> -> for (child in node) if (child != null) queue.add(child to depth + 1)
            else -> {
                for (f in commentWalkFields(node.javaClass)) {
                    runCatching {
                        val child = f.get(node)
                        if (child != null) queue.add(child to depth + 1)
                    }
                }
            }
        }
    }
    return null
}

private fun gifUrl(root: Any): String? {
    val urls = LinkedHashSet<String>()
    val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
    val queue = ArrayDeque<Pair<Any, Int>>().apply { add(root to 0) }
    var visited = 0
    while (queue.isNotEmpty() && visited++ < 400) {
        val (obj, depth) = queue.removeFirst()
        if (obj is String) continue
        if (!seen.add(obj)) continue
        for (getter in modelGetters(obj.javaClass)) {
            val value = runCatching { getter.invoke(obj) }.getOrNull() ?: continue
            when {
                value is String -> if (MediaSaver.isCdnMediaUrl(value)) urls.add(value)
                depth < 3 && value !is Number && value !is Boolean && !value.javaClass.isPrimitiveLike() ->
                    queue.add(value to depth + 1)
            }
        }
    }
    fun pick(ext: String) = urls.firstOrNull { it.substringBefore('?').lowercase().endsWith(ext) }
    return pick(".gif") ?: pick(".webp") ?: pick(".mp4") ?: urls.firstOrNull()
}

private val getterCache = HashMap<Class<*>, List<Method>>()

private fun modelGetters(cls: Class<*>): List<Method> = synchronized(getterCache) {
    getterCache.getOrPut(cls) {
        cls.interfaces.flatMap { it.methods.asList() }.filter { m ->
            m.parameterCount == 0 && !Modifier.isStatic(m.modifiers) && m.returnType != Void.TYPE &&
                (m.returnType == String::class.java ||
                    (m.returnType.isInterface && m.returnType.name.startsWith("com.instagram.")))
        }.distinctBy { it.name + it.returnType.name }
    }
}

private fun Class<*>.isPrimitiveLike() = isPrimitive || name.startsWith("java.") || name.startsWith("kotlin.")

/**
 * Builds one more row of the class the sheet already uses, reusing its state token and click
 * plumbing. Constructors are out of reach by reflection here — the concrete row subclasses inherit
 * a superclass constructor — so the instance is allocated and filled in.
 */
private class RowMaker private constructor(
    private val iconCtor: Constructor<*>,
    private val labelCtor: Constructor<*>,
    private val fields: List<Field>,
) {
    fun make(sample: Any, icon: Int, label: Int, click: Any): Any {
        val row = allocate(sample.javaClass)
        fields[0].set(row, fields[0].get(sample))
        fields[1].set(row, iconCtor.newInstance(icon))
        fields[2].set(row, labelCtor.newInstance(label))
        fields[3].set(row, click)
        return row
    }

    companion object {
        private val cache = HashMap<Class<*>, RowMaker?>()
        private val noArgCtorCache = ConcurrentHashMap<Class<*>, Any>()
        private val NO_CTOR = Any()

        private fun Class<*>.intCtor() =
            getDeclaredConstructor(Int::class.javaPrimitiveType).apply { isAccessible = true }

        private val unsafe: Any by lazy {
            Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)!!
        }

        private val allocateInstanceMethod: Method by lazy {
            unsafe.javaClass.getMethod("allocateInstance", Class::class.java)
        }

        private fun allocate(type: Class<*>): Any {
            val ctor = noArgCtorCache.getOrPut(type) {
                runCatching { type.getDeclaredConstructor().apply { isAccessible = true } }.getOrDefault(NO_CTOR)
            } as? Constructor<*>
            if (ctor != null) {
                runCatching { ctor.newInstance() }.getOrNull()?.let { return it }
            }
            return allocateInstanceMethod.invoke(unsafe, type)!!
        }

        fun of(ctor: Constructor<*>): RowMaker? = synchronized(cache) {
            cache.getOrPut(ctor.declaringClass) {
                val types = ctor.parameterTypes
                val picked = generateSequence(ctor.declaringClass) { it.superclass }
                    .firstNotNullOfOrNull { c ->
                        val own = c.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
                        val found = types.map { t -> own.singleOrNull { it.type == t } ?: return@firstNotNullOfOrNull null }
                        found.forEach { it.isAccessible = true }
                        found
                    } ?: return@getOrPut null
                val iconCtor = runCatching { types[1].intCtor() }.getOrNull() ?: return@getOrPut null
                val labelCtor = runCatching { types[2].intCtor() }.getOrNull() ?: return@getOrPut null
                RowMaker(iconCtor, labelCtor, picked)
            }
        }
    }
}
