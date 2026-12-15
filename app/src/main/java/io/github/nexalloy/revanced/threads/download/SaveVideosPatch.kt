package io.github.nexalloy.revanced.threads.download

import android.app.Activity
import android.content.Context
import app.morphe.extension.shared.Logger
import io.github.nexalloy.R
import io.github.nexalloy.patch
import io.github.nexalloy.revanced.instagram.download.DownloadUi
import io.github.nexalloy.revanced.shared.MetaFieldAccessor
import io.github.nexalloy.revanced.threads.tracking.mediaClassFingerprint
import io.github.nexalloy.revanced.threads.tracking.mediaCodeFieldFingerprint
import io.github.nexalloy.revanced.threads.tracking.mediaCodeMethodFingerprint
import io.github.nexalloy.revanced.threads.tracking.mediaPojoFieldFingerprint
import io.github.nexalloy.revanced.threads.tracking.mediaUserFieldFingerprint
import io.github.nexalloy.revanced.threads.tracking.mediaUserMethodFingerprint
import io.github.nexalloy.revanced.threads.tracking.userNameFingerprint
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.WeakHashMap

val SaveVideos = patch(
    name = "Save videos",
    description = "Adds Save video to a post's menu when the post has a video, and to the menu of a video you open. " +
        "A post with several videos lets you pick one or save them all. Videos go to Movies/Threads at the best quality.",
) {
    val mediaClass = ::mediaClassFingerprint.clazz
    val row = ::menuRowFingerprint.method.apply { isAccessible = true }
    val click = ::menuClickModifierFingerprint.method.apply { isAccessible = true }
    val role = ::menuRoleFingerprint.method.apply { isAccessible = true }
    val base = ::menuBaseModifierFingerprint.field.apply { isAccessible = true }
    val postIcon = ::menuRowIconFingerprint.method.apply { isAccessible = true }
    val mediaIcon = runCatching { ::mediaMenuIconFingerprint.method.apply { isAccessible = true } }.getOrNull()
    val close = runCatching { ::postMenuCloseFingerprint.method.apply { isAccessible = true } }.getOrNull()
    val function0 = classLoader.loadClass("kotlin.jvm.functions.Function0")

    val pojo = ::mediaPojoFieldFingerprint.fieldOrNull
    val reader = ThreadsMedia(
        videoVersions = MetaFieldAccessor(pojo, ::mediaVideoVersionsFieldFingerprint.fieldOrNull, ::mediaVideoVersionsMethodFingerprint.methodOrNull),
        manifest = MetaFieldAccessor(pojo, ::mediaDashManifestFieldFingerprint.fieldOrNull, ::mediaDashManifestMethodFingerprint.methodOrNull),
        carousel = MetaFieldAccessor(pojo, ::mediaCarouselFieldFingerprint.fieldOrNull, ::mediaCarouselMethodFingerprint.methodOrNull),
        url = ::versionUrlFingerprint.method,
        width = ::versionWidthFingerprint.method,
        height = ::versionHeightFingerprint.method,
        code = MetaFieldAccessor(pojo, ::mediaCodeFieldFingerprint.fieldOrNull, ::mediaCodeMethodFingerprint.methodOrNull),
        user = MetaFieldAccessor(pojo, ::mediaUserFieldFingerprint.fieldOrNull, ::mediaUserMethodFingerprint.methodOrNull),
        username = ::userNameFingerprint.methodOrNull,
    )

    val res = appContext.resources
    val pkg = appContext.packageName
    val linkIcon = res.getIdentifier("threads_icons_cotton_link_outline_24", "drawable", pkg)
    val postSaveIcon = res.getIdentifier("threads_icons_cotton_arrow_download_outline_24", "drawable", pkg)
    val mediaSaveIcon = res.getIdentifier("instagram_download_outline_24", "drawable", pkg)
    check(linkIcon != 0 && postSaveIcon != 0 && mediaSaveIcon != 0) { "Threads menu icons not found" }

    class Scope(val owner: Any, val post: Boolean) {
        var done = false
    }

    val scope = ThreadLocal<Scope?>()
    val icons = Collections.synchronizedMap(WeakHashMap<Any, Int>())

    ::postMenuRowsFingerprint.hookMethod {
        before { scope.set(Scope(it.thisObject, true)) }
        after { scope.remove() }
    }
    layer("threads:media-menu") {
        checkNotNull(mediaIcon) { "Media menu icon factory unavailable" }
        ::mediaMenuIconFingerprint.hookMethod {
            after { param ->
                if (scope.get() == null) return@after
                val result = param.result ?: return@after
                (param.args[1] as? Int)?.let { icons[result] = it }
            }
        }
        ::mediaMenuRowsFingerprint.hookMethod {
            before { scope.set(Scope(it.thisObject, false)) }
            after { scope.remove() }
        }
    }
    ::menuRowIconFingerprint.hookMethod {
        after { param ->
            if (scope.get() == null) return@after
            val result = param.result ?: return@after
            (param.args[1] as? Int)?.let { icons[result] = it }
        }
    }

    fun clickOf(action: () -> Unit): Any = Proxy.newProxyInstance(classLoader, arrayOf(function0)) { proxy, method, args ->
        when (method.name) {
            "invoke" -> {
                runCatching(action).onFailure { Logger.printException({ "Threads: save click failed" }, it) }
                null
            }
            "equals" -> proxy === args?.getOrNull(0)
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "NexAlloySaveVideo"
            else -> null
        }
    }

    fun drawRow(composer: Any, style: Any?, icon: Any?, label: String, action: () -> Unit) {
        val modifier = click.invoke(null, base.get(null), role.invoke(null, 0), clickOf(action), null, true)
        row.invoke(null, composer, modifier, style, icon, label)
    }

    ::menuRowFingerprint.hookMethod {
        after { param ->
            val current = scope.get() ?: return@after
            if (current.done) return@after
            val composer = param.args[0] ?: return@after
            val iconId = param.args[3]?.let { icons[it] }
            runCatching {
                if (current.post) {
                    if (iconId != linkIcon) return@runCatching
                    current.done = true
                    val media = fieldOfType(current.owner, mediaClass) ?: return@runCatching
                    if (reader.videoPages(media).isEmpty()) return@runCatching
                    val activity = fieldOfType(current.owner, Activity::class.java) as? Activity
                    val label = ThreadsSaver.t(appContext, R.string.th_save_video)
                    val icon = postIcon.invoke(null, composer, postSaveIcon, 2, false)
                    drawRow(composer, param.args[2], icon, label) {
                        close?.let { m -> fieldOfType(current.owner, m.declaringClass)?.let { m.invoke(it) } }
                        offer(activity ?: appContext, reader, media)
                    }
                } else {
                    val mediaIconMethod = mediaIcon ?: return@runCatching
                    current.done = true
                    val media = deepMedia(current.owner, mediaClass) ?: return@runCatching
                    if (reader.videoPages(media).isEmpty()) return@runCatching
                    val context = fieldOfType(current.owner, Context::class.java) as? Context ?: appContext
                    val label = ThreadsSaver.t(appContext, R.string.th_save_video)
                    val icon = if (mediaIconMethod.parameterCount == 3) {
                        mediaIconMethod.invoke(null, composer, mediaSaveIcon, 0)
                    } else {
                        mediaIconMethod.invoke(null, composer, mediaSaveIcon)
                    }
                    drawRow(composer, param.args[2], icon, label) { offer(context, reader, media) }
                }
            }.onFailure { Logger.printException({ "Threads: couldn't add Save video" }, it) }
        }
    }
}

private fun offer(ctx: Context, reader: ThreadsMedia, media: Any) {
    val pages = reader.pages(media)
    val videos = reader.videoPages(media)
    if (videos.isEmpty()) return ThreadsSaver.toast(ctx, ThreadsSaver.t(ctx, R.string.th_no_video))
    val single = pages.size == 1
    fun video(page: IndexedValue<Any>) = reader.video(page.value, media, if (single) null else page.index + 1)
    if (videos.size == 1) return ThreadsSaver.save(ctx, listOf(video(videos[0])))
    val rows = listOf(
        DownloadUi.Row(ThreadsSaver.t(ctx, R.string.th_sheet_all, videos.size), primary = true) {
            ThreadsSaver.save(ctx, videos.map(::video))
        },
    ) + videos.map { page ->
        DownloadUi.Row(ThreadsSaver.t(ctx, R.string.th_sheet_page, page.index + 1, pages.size)) {
            ThreadsSaver.save(ctx, listOf(video(page)))
        }
    }
    DownloadUi.showSheet(
        ctx,
        ThreadsSaver.t(ctx, R.string.th_save_video),
        ThreadsSaver.t(ctx, R.string.th_sheet_subtitle, videos.size),
        rows,
        cancel = true,
        scrollable = true,
    )
}

internal class ThreadsMedia(
    private val videoVersions: MetaFieldAccessor,
    private val manifest: MetaFieldAccessor,
    private val carousel: MetaFieldAccessor,
    private val url: Method,
    private val width: Method,
    private val height: Method,
    private val code: MetaFieldAccessor,
    private val user: MetaFieldAccessor,
    private val username: Method?,
) {
    private val versionMethods = java.util.concurrent.ConcurrentHashMap<Class<*>, java.util.Optional<Triple<Method, Method, Method>>>()

    private fun call(m: Method?, target: Any?): Any? = if (m == null || target == null) null else runCatching {
        m.isAccessible = true
        m.invoke(target)
    }.getOrNull()

    fun pages(media: Any): List<Any> =
        (carousel.get(media) as? List<*>)?.filterNotNull()?.takeIf { it.isNotEmpty() } ?: listOf(media)

    private fun versions(page: Any): List<ThreadsSaver.Rendition> {
        val list = videoVersions.get(page) as? List<*> ?: return emptyList()
        return list.filterNotNull().mapNotNull { v ->
            val (u, w, h) = getters(v.javaClass) ?: return@mapNotNull null
            val address = call(u, v) as? String ?: return@mapNotNull null
            ThreadsSaver.Rendition(address, (call(w, v) as? Number)?.toInt() ?: 0, (call(h, v) as? Number)?.toInt() ?: 0)
        }
    }

    private fun getters(type: Class<*>): Triple<Method, Method, Method>? = versionMethods.getOrPut(type) {
        java.util.Optional.ofNullable(runCatching {
            fun find(m: Method) = if (m.declaringClass.isAssignableFrom(type)) m
            else type.methods.first { it.name == m.name && it.parameterCount == 0 && it.returnType == m.returnType }
            Triple(find(url), find(width), find(height))
        }.getOrNull())
    }.orElse(null)

    private fun hasVideo(page: Any) = versions(page).isNotEmpty() || !(manifest.get(page) as? String).isNullOrEmpty()

    fun videoPages(media: Any): List<IndexedValue<Any>> = pages(media).withIndex().filter { hasVideo(it.value) }

    fun video(page: Any, post: Any, number: Int?): ThreadsSaver.Video {
        val owner = user.get(post) ?: user.get(page)
        val name = ThreadsSaver.fileName(call(username, owner) as? String, code.get(post) as? String, number)
        return ThreadsSaver.Video(versions(page), manifest.get(page) as? String, name)
    }
}

private val fieldCache = java.util.concurrent.ConcurrentHashMap<Pair<Class<*>, Class<*>>, java.util.Optional<Field>>()

internal fun fieldOfType(owner: Any, type: Class<*>): Any? {
    val field = fieldCache.getOrPut(owner.javaClass to type) {
        java.util.Optional.ofNullable(
            generateSequence(owner.javaClass) { it.superclass }.flatMap { it.declaredFields.asSequence() }
                .firstOrNull { !Modifier.isStatic(it.modifiers) && type.isAssignableFrom(it.type) }
                ?.apply { isAccessible = true },
        )
    }.orElse(null) ?: return null
    return field.get(owner)
}

private fun deepMedia(owner: Any, mediaClass: Class<*>): Any? {
    fieldOfType(owner, mediaClass)?.let { return it }
    owner.javaClass.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.type.isPrimitive }.forEach { f ->
        f.isAccessible = true
        val value = runCatching { f.get(owner) }.getOrNull() ?: return@forEach
        if (mediaClass.isInstance(value)) return value
        if (value is String || value is Context) return@forEach
        fieldOfType(value, mediaClass)?.let { return it }
    }
    return null
}
