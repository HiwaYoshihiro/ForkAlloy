package io.github.nexalloy.revanced.threads.download

import android.content.Context
import app.morphe.extension.shared.Logger
import io.github.nexalloy.R
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.instagram.download.DownloadUi
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.IdentityHashMap

private const val TAG = "[Threads save]"
private const val MEDIA = "com.instagram.feed.media.Media"
private const val FUNCTION0 = "kotlin.jvm.functions.Function0"
private const val WALK_NODES = 600
private const val WALK_DEPTH = 3

private val SAVE_ICONS = listOf(
    "threads_icons_cotton_arrow_download_outline_24",
    "instagram_download_outline_24",
    "download_outline_24",
)

/**
 * Save video in a Threads post's action sheet.
 *
 * The old patch took the sheet apart: it hooked the menu builder, mapped icon ids to rows and
 * injected a row of its own. 457 redrew the sheet as one `when` over the tapped action, drawing
 * each row through a single shared composable - there is no builder to hook and no row list to
 * append to.
 *
 * So the row is drawn from inside that shared composable instead. The sheet sets a marker before
 * its body runs and clears it after; the first row drawn under that marker gets a sibling emitted
 * just before it, built from the same composer with the sheet's own colours and icon helper. That
 * is the same call the app makes for every other row, so it lands in the same column with the same
 * styling rather than being a foreign view.
 *
 * The video itself is found by walking the `Media` for CDN urls - Threads keeps them behind
 * obfuscated getters that change between builds, and walking is what survived the last rewrite.
 */
val SaveVideos = patch(
    name = "Save videos",
    description = "Adds Save video to a post's menu when the post has a video. Videos go to " +
        "Movies/Threads at the best quality sent.",
) {
    val function0 = classLoader.loadClass(FUNCTION0)
    val mediaClass = runCatching { classLoader.loadClass(MEDIA) }.getOrNull()
        ?: error("Media class missing from this build")

    val row = ::menuRowFingerprint.method
    val icon = ::menuIconFingerprint.method
    val clickable = ::clickableModifierFingerprint.method
    val colours = ::menuColoursFingerprint.method
    val sheet = ::sheetInvokeFingerprint.method

    val res = appContext.resources
    val pkg = appContext.packageName
    val iconRes = SAVE_ICONS.firstNotNullOfOrNull { name -> res.getIdentifier(name, "drawable", pkg).takeIf { it != 0 } }
        ?: error("no download drawable for the Threads row")
    val label = ThreadsSaver.t(appContext, R.string.th_save_video)

    val mediaField = sheet.declaringClass.declaredFields
        .firstOrNull { it.type.name == MEDIA && !Modifier.isStatic(it.modifiers) }
        ?.apply { isAccessible = true }
        ?: error("the sheet no longer holds the post's Media")

    val emitted = ThreadLocal<Boolean>()

    sheet.hookMethod {
        before { param ->
            // The sheet draws its rows deeper in this same call, so the host is pushed here and
            // popped when the body returns - the row hook then only has to look at the top.
            sheetStack.add(param.thisObject)
            emitted.set(false)
        }
        after {
            if (sheetStack.isNotEmpty()) sheetStack.pollLast()
            emitted.remove()
        }
    }

    row.hookMethod {
        before { param ->
            if (emitted.get() == true) return@before
            val composer = param.args.getOrNull(0) ?: return@before
            val modifier = param.args.getOrNull(1) ?: return@before
            val host = sheetHost(mediaField) ?: return@before
            emitted.set(true)
            runCatching {
                val media = mediaField.get(host) ?: return@runCatching
                val videos = videoUrls(media, mediaClass)
                if (videos.isEmpty()) return@runCatching

                val click = clickOf(function0) { saveVideo(appContext, media, videos) }
                val clickModifier = clickable.invoke(null, modifier, click) ?: return@runCatching
                val rowIcon = icon.invoke(null, composer, iconRes, 2, false) ?: return@runCatching
                val palette = colours.invoke(null, composer) ?: return@runCatching
                row.invoke(null, composer, clickModifier, palette, rowIcon, label)
                Logger.printInfo { "$TAG added Save video to the post menu" }
            }.onFailure { Logger.printException({ "$TAG couldn't draw the row" }, it) }
        }
    }
}

/**
 * The object whose `invoke` drew this sheet. The row hook runs deeper in the same call stack, so the
 * nearest enclosing depth is the sheet being drawn - kept in a one-slot stack rather than by type,
 * because the type differs per sheet.
 */
private val sheetStack = java.util.ArrayDeque<Any?>()

private fun sheetHost(field: Field): Any? {
    val host = sheetStack.peekLast() ?: return null
    return if (runCatching { field.get(host) }.getOrNull() != null) host else null
}

private fun clickOf(function0: Class<*>, action: () -> Unit): Any =
    Proxy.newProxyInstance(function0.classLoader, arrayOf(function0)) { proxy, method, args ->
        when (method.name) {
            "invoke" -> {
                runCatching(action).onFailure { Logger.printException({ "$TAG save failed" }, it) }
                null
            }
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "ForkAlloyThreadsSave"
            else -> null
        }
    }

private fun saveVideo(ctx: Context, media: Any, urls: List<ThreadsSaver.Rendition>) {
    val name = ThreadsSaver.fileName(null, null, null)
    val videos = listOf(ThreadsSaver.Video(urls, null, name))
    if (urls.size <= 1) {
        ThreadsSaver.save(ctx, videos)
        return
    }
    DownloadUi.showSheet(
        ctx,
        ThreadsSaver.t(ctx, R.string.th_save_video),
        ThreadsSaver.t(ctx, R.string.th_sheet_subtitle, 1),
        listOf(
            DownloadUi.Row(ThreadsSaver.t(ctx, R.string.th_save_video), primary = true) {
                ThreadsSaver.save(ctx, videos)
            },
        ),
        cancel = true,
    )
}

/** Every CDN video address reachable from the post, best first. */
private fun videoUrls(root: Any, mediaClass: Class<*>): List<ThreadsSaver.Rendition> {
    val found = LinkedHashMap<String, Int>()
    val seen = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
    val queue = ArrayDeque<Pair<Any, Int>>().apply { add(root to 0) }
    var visited = 0
    while (queue.isNotEmpty() && visited++ < WALK_NODES) {
        val (node, depth) = queue.removeFirst()
        if (!seen.add(node)) continue
        if (node is String) continue
        for (getter in getters(node.javaClass)) {
            val value = runCatching { getter.invoke(node) }.getOrNull() ?: continue
            when {
                value is String && looksLikeVideo(value) -> found[value] = widthOf(node)
                value is Number || value is Boolean -> Unit
                depth < WALK_DEPTH && value.javaClass.name.startsWith("com.instagram.") ->
                    queue.add(value to depth + 1)
            }
        }
    }
    return found.entries
        .sortedByDescending { it.value }
        .map { ThreadsSaver.Rendition(it.key, it.value, 0) }
}

private fun looksLikeVideo(url: String): Boolean {
    if (!url.startsWith("http")) return false
    val path = url.substringBefore('?').lowercase()
    return path.endsWith(".mp4") || "(mp4" in url.lowercase() || "video" in path
}

private val widthGetters = HashMap<Class<*>, java.lang.reflect.Method?>()

private fun widthOf(node: Any): Int {
    val getter = synchronized(widthGetters) {
        widthGetters.getOrPut(node.javaClass) {
            node.javaClass.methods.firstOrNull { it.parameterCount == 0 && it.returnType == Int::class.javaPrimitiveType }
        }
    } ?: return 0
    return runCatching { getter.invoke(node) as? Int ?: 0 }.getOrDefault(0)
}

private val getterCache = HashMap<Class<*>, List<java.lang.reflect.Method>>()

private fun getters(cls: Class<*>): List<java.lang.reflect.Method> = synchronized(getterCache) {
    getterCache.getOrPut(cls) {
        generateSequence(cls) { it.superclass }
            .takeWhile { it != Any::class.java }
            .flatMap { it.declaredMethods.asSequence() }
            .filter { m ->
                m.parameterCount == 0 && !Modifier.isStatic(m.modifiers) &&
                    (m.returnType == String::class.java || m.returnType == Int::class.javaPrimitiveType ||
                        m.returnType.name.startsWith("com.instagram.") ||
                        Collection::class.java.isAssignableFrom(m.returnType))
            }
            .onEach { it.isAccessible = true }
            .distinctBy { it.name }
            .toList()
    }
}
