package io.github.nexalloy.morphe.tiktok.ghostmode

import app.morphe.extension.shared.Logger
import de.robv.android.xposed.XC_MethodReplacement
import io.github.nexalloy.findClassOrNull
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.tiktok.shared.realMatches
import io.github.nexalloy.patch
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.net.URLDecoder
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "[TikTok ghost mode]"
private const val BLOCKED_MESSAGE = "Canceled"

private val RELATIVE_PATH = Regex("^[A-Za-z0-9_.\\-]+(/[A-Za-z0-9_.\\-]+)+/?$")

val GhostMode = patch(
    name = "Ghost mode",
    description = "Stops TikTok from reporting what you look at: story views, profile visits, " +
        "the typing indicator and which videos of people you follow you watched (their view " +
        "history). Your online status is unchanged.",
) {
    val reporters = REPORTERS.flatMap { (api, names) ->
        val apiClass = api.findClassOrNull(classLoader)
        names.mapNotNull { name ->
            val declared = apiClass?.declaredMethods?.firstOrNull { it.name == name }
            val path = declared?.let(::retrofitPath) ?: KNOWN_REPORT_PATHS[name] ?: return@mapNotNull null
            // Some builds dropped reportStoryReveal entirely. Keep its path in the
            // network fallback unless a coroutine reporter actually exists.
            val suspend = declared?.returnType == Any::class.java ||
                (declared == null && name == "reportStoryReveal" && REPORTER_WRAPPERS.any { owner ->
                    owner.findClassOrNull(classLoader)?.declaredMethods?.any {
                        it.name == name && it.returnType == Any::class.java
                    } == true
                })
            Reporter(name, ReportRequestBlocker.normalize(path), suspend)
        }
    }
    Logger.printDebug { "$TAG reporters=$reporters" }

    // 47.9.3 renamed or dropped several of the surfaces this patch knows by name. Each one now
    // lands on its own, so a build that only keeps some of them still gets those.
    val installed = ArrayList<String>()

    if (layer("tiktok-ghost:report-paths") {
            val paths = reporters.filterNot { it.suspend }.map { it.path }.toSet()
            check(paths.isNotEmpty()) { "no report path resolved" }
            ReportRequestBlocker.install(classLoader, paths)
        }) installed += "watch reports"

    if (reporters.any { it.suspend } && layer("tiktok-ghost:suspend-reporters") {
            val names = reporters.filter { it.suspend }.map { it.name }.toSet()
            val methods = REPORTER_WRAPPERS.mapNotNull { it.findClassOrNull(classLoader) }
                .flatMap { wrapper -> wrapper.declaredMethods.filter { it.name in names && it.returnType == Any::class.java } }
            check(methods.isNotEmpty()) { "no wrapper declares ${names.joinToString()}" }
            methods.forEach { method ->
                method.hookMethod {
                    before { param -> param.throwable = CancellationException(BLOCKED_MESSAGE) }
                }
            }
        }) installed += "story views"

    if (layer("tiktok-ghost:typing") {
            val sender = TYPING_STATUS_SENDER_CLASS.findClassOrNull(classLoader)
                ?: error("$TYPING_STATUS_SENDER_CLASS not found")
            val methods = sender.declaredMethods.filter {
                !Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE &&
                    it.parameterTypes.contentEquals(arrayOf<Class<*>>(String::class.java))
            }
            check(methods.isNotEmpty()) { "TypingStatusSenderTimer has no (String)V method" }
            methods.forEach { it.hookMethod(XC_MethodReplacement.DO_NOTHING) }
        }) installed += "typing indicator"

    layer("tiktok-ghost:story-plays") {
        val aweme = AWEME_CLASS.findClassOrNull(classLoader) ?: error("$AWEME_CLASS not found")
        val getIsStory = runCatching { aweme.getMethod("getIsTikTokStory") }.getOrNull()
        val getAwemeType = runCatching { aweme.getMethod("getAwemeType") }.getOrNull()
        val senders = ::awemeStatsSenderFingerprints.dexMethodList.realMatches()
        check(senders.size == 1) { "expected one play report sender, found ${senders.size}" }
        senders.single().toMethod().hookMethod {
            before { param ->
                val item = param.args.firstOrNull { aweme.isInstance(it) } ?: return@before
                if (isStory(item, getIsStory, getAwemeType)) param.result = null
            }
        }
        installed += "story plays"
    }

    var statsDispatchHooked = false

    // Watch-history surfaces: each one on its own, same as above.
    layer("tiktok-ghost:followed-views") {
        val aweme = AWEME_CLASS.findClassOrNull(classLoader) ?: error("$AWEME_CLASS not found")
        FollowedViews.init(aweme)
        val senders = ::awemeStatsSenderFingerprints.dexMethodList.realMatches()
        check(senders.size == 1) { "expected one play report sender, found ${senders.size}" }
        senders.single().toMethod().hookMethod {
            before { param ->
                val item = param.args.firstOrNull { aweme.isInstance(it) } ?: return@before
                if (FollowedViews.isFollowedAuthor(item)) param.result = null
            }
        }
        installed += "watched videos"
    }

    layer("tiktok-ghost:stats-dispatch") {
        val byName = AWEME_STATS_API_CLASS.findClassOrNull(classLoader)?.declaredMethods?.filter {
            Modifier.isStatic(it.modifiers) && it.returnType == Void.TYPE && it.parameterCount == 1 &&
                !List::class.java.isAssignableFrom(it.parameterTypes[0]) &&
                statsParamsGetters(it.parameterTypes[0]).size == 1
        }.orEmpty()
        val dispatch = byName.singleOrNull()
            ?: ::awemeStatsDispatchFingerprints.dexMethodList.realMatches().singleOrNull()?.toMethod()
            ?: error("expected one AwemeStatsApi (model)V dispatcher, found ${byName.size}")
        val model = dispatch.parameterTypes.single()
        val params = statsParamsGetters(model).singleOrNull()
            ?: ::awemeStatsParamsFingerprints.dexMethodList.realMatches().singleOrNull()?.toMethod()
                ?.takeIf { it.declaringClass == model }
            ?: error("${model.name} has no ()HashMap stats params getter")
        dispatch.hookMethod {
            before { param ->
                val arg = param.args.getOrNull(0) ?: return@before
                val fields = runCatching { params.invoke(arg) as? Map<*, *> }.getOrNull() ?: return@before
                if (FollowedViews.isFollowedPlay { key -> fields[key] as? String }) param.result = null
            }
        }
        statsDispatchHooked = true
        installed += "stats requests"
    }

    layer("tiktok-ghost:followed-views-endpoint") {
        val service = AWEME_STATS_SERVICE_CLASS.findClassOrNull(classLoader)
        fun pathOf(method: String): String? {
            val declared = service?.declaredMethods?.firstOrNull { it.name == method }
            val path = declared?.let(::retrofitPath) ?: KNOWN_STATS_PATHS[method] ?: return null
            return ReportRequestBlocker.normalize(path)
        }
        val fastStats = pathOf(FAST_STATS_REPORT_METHOD) ?: error("fast stats path not resolved")
        val stats = if (statsDispatchHooked) null else pathOf(STATS_REPORT_METHOD)
        FollowedViewRequestBlocker.install(classLoader, fastStats, stats)
        installed += "watch history"
    }

    check(installed.isNotEmpty()) { "Ghost mode: nothing on this build could be anchored" }
    Logger.printInfo { "$TAG installed: ${installed.joinToString()}" }
}

private data class Reporter(val name: String, val path: String, val suspend: Boolean)

private fun isStory(aweme: Any, getIsStory: Method?, getAwemeType: Method?): Boolean {
    if (getIsStory != null && runCatching { getIsStory.invoke(aweme) == true }.getOrDefault(false)) return true
    val type = getAwemeType?.let { runCatching { it.invoke(aweme) as? Int }.getOrNull() } ?: return false
    return type in STORY_AWEME_TYPES
}

private fun retrofitPath(method: Method): String? {
    for (annotation in method.annotations) {
        val getters = annotation.annotationClass.java.declaredMethods
            .filter { it.parameterCount == 0 && it.returnType == String::class.java }
        for (getter in getters) {
            val value = runCatching {
                getter.isAccessible = true
                getter.invoke(annotation) as? String
            }.getOrNull()?.trim() ?: continue
            ReportRequestBlocker.pathOf(value)?.let { return it }
            if (RELATIVE_PATH.matches(value)) return "/$value"
        }
    }
    return null
}

internal object ReportRequestBlocker {

    private val NO_METHOD = Any()
    private val installed = AtomicBoolean(false)
    private val requestMethodCache = ConcurrentHashMap<Class<*>, RequestMethods>()
    private val onFailureCache = ConcurrentHashMap<Class<*>, Any>()
    private val writeToCache = ConcurrentHashMap<Class<*>, Any>()

    private class RequestMethods(val getPath: Method?, val getUrl: Method?, val getBody: Method?)

    @Volatile
    private var blocked: Set<String> = emptySet()

    @Volatile
    private var fastStatsPath: String? = null

    @Volatile
    private var statsPath: String? = null

    fun install(classLoader: ClassLoader, paths: Set<String>) {
        blocked = paths
        ensureHooked(classLoader)
    }

    internal fun installFollowedStats(classLoader: ClassLoader, fastPath: String, stats: String?) {
        fastStatsPath = fastPath
        statsPath = stats
        ensureHooked(classLoader)
    }

    private fun ensureHooked(classLoader: ClassLoader) {
        if (!installed.compareAndSet(false, true)) return
        try {
            val call = SS_HTTP_CALL_CLASS.findClassOrNull(classLoader)
                ?: error("$SS_HTTP_CALL_CLASS not found")
            val request = call.getDeclaredMethod("request")
            val execute = call.getDeclaredMethod("execute")
            val enqueue = call.declaredMethods.filter { it.name == "enqueue" && it.parameterCount == 1 }
            check(enqueue.isNotEmpty()) { "SsHttpCall.enqueue not found" }

            fun requestMethodsOf(req: Any): RequestMethods = requestMethodCache.getOrPut(req.javaClass) {
                RequestMethods(
                    getPath = runCatching { req.javaClass.getMethod("getPath") }.getOrNull(),
                    getUrl = runCatching { req.javaClass.getMethod("getUrl") }.getOrNull(),
                    getBody = runCatching { req.javaClass.getMethod("getBody") }.getOrNull(),
                )
            }

            fun isBlocked(callObj: Any?): Boolean {
                val req = callObj?.let { runCatching { request.invoke(it) }.getOrNull() } ?: return false
                val methods = requestMethodsOf(req)
                val rawPath = methods.getPath?.let { runCatching { it.invoke(req) as? String }.getOrNull() }
                    ?: methods.getUrl?.let { runCatching { it.invoke(req) as? String }.getOrNull() }?.let(::pathOf)
                    ?: return false
                val path = normalize(rawPath)
                if (path in blocked) return true
                val fast = fastStatsPath
                if (fast != null && path == fast) return true
                val stats = statsPath
                if (stats != null && path == stats) {
                    val body = methods.getBody?.let { runCatching { it.invoke(req) }.getOrNull() }
                    val fields = formFields(body) ?: return false
                    return FollowedViews.isFollowedPlay { fields[it] }
                }
                return false
            }

            fun notifyFailure(callback: Any?, callObj: Any?) {
                callback ?: return
                val onFailure = onFailureCache.getOrPut(callback.javaClass) {
                    callback.javaClass.methods.firstOrNull { m ->
                        m.name == "onFailure" && m.parameterCount == 2 &&
                            Throwable::class.java.isAssignableFrom(m.parameterTypes[1])
                    }?.apply { isAccessible = true } ?: NO_METHOD
                } as? Method ?: return
                runCatching { onFailure.invoke(callback, callObj, IOException(BLOCKED_MESSAGE)) }
            }

            execute.hookMethod {
                before { param ->
                    if (isBlocked(param.thisObject)) param.throwable = IOException(BLOCKED_MESSAGE)
                }
            }
            enqueue.forEach { method ->
                method.hookMethod {
                    before { param ->
                        if (!isBlocked(param.thisObject)) return@before
                        notifyFailure(param.args.getOrNull(0), param.thisObject)
                        param.result = null
                    }
                }
            }
        } catch (t: Throwable) {
            installed.set(false)
            throw t
        }
    }

    private fun formFields(body: Any?): Map<String, String>? {
        if (body == null) return null
        val writeTo = writeToCache.getOrPut(body.javaClass) {
            runCatching {
                body.javaClass.getMethod("writeTo", OutputStream::class.java).apply { isAccessible = true }
            }.getOrDefault(NO_METHOD)
        } as? Method ?: return null
        val out = ByteArrayOutputStream()
        runCatching { writeTo.invoke(body, out) }.getOrElse { return null }
        return out.toString("UTF-8").split('&')
            .filter { '=' in it }
            .associate { decode(it.substringBefore('=')) to decode(it.substringAfter('=')) }
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    fun pathOf(url: String): String? {
        val withoutQuery = url.substringBefore('#').substringBefore('?')
        if (withoutQuery.startsWith("/")) return withoutQuery
        val schemeEnd = withoutQuery.indexOf("://")
        if (schemeEnd <= 0) return null
        val slash = withoutQuery.indexOf('/', schemeEnd + 3)
        return if (slash < 0) "/" else withoutQuery.substring(slash)
    }

    fun normalize(path: String): String = path.trimEnd('/').ifEmpty { "/" }
}

private fun statsParamsGetters(model: Class<*>): List<Method> = model.declaredMethods.filter {
    !Modifier.isStatic(it.modifiers) && it.parameterCount == 0 && Map::class.java.isAssignableFrom(it.returnType)
}.onEach { it.isAccessible = true }

internal object FollowedViews {
    private lateinit var getAuthor: Method
    private lateinit var getFollowStatus: Method
    private var getForwardItem: Method? = null

    fun init(aweme: Class<*>) {
        getAuthor = aweme.getMethod("getAuthor")
        getFollowStatus = getAuthor.returnType.getMethod("getFollowStatus").also {
            check(it.returnType == Int::class.javaPrimitiveType) { "getFollowStatus returns ${it.returnType.name}" }
        }
        getForwardItem = aweme.methods.firstOrNull { it.name == "getForwardItem" && it.parameterCount == 0 }
            ?.takeIf { aweme.isAssignableFrom(it.returnType) }
    }

    fun isFollowedAuthor(aweme: Any): Boolean {
        if (followsAuthorOf(aweme)) return true
        val origin = getForwardItem?.let { runCatching { it.invoke(aweme) }.getOrNull() } ?: return false
        return followsAuthorOf(origin)
    }

    private fun followsAuthorOf(aweme: Any): Boolean {
        val author = runCatching { getAuthor.invoke(aweme) }.getOrNull() ?: return false
        val status = runCatching { getFollowStatus.invoke(author) as? Int }.getOrNull() ?: return false
        return status in FOLLOWING_STATUSES
    }

    fun isFollowedPlay(field: (String) -> String?): Boolean {
        if (values(field(PLAY_DELTA_FIELD)).none { (it.toIntOrNull() ?: 0) > 0 }) return false
        return FOLLOW_STATUS_FIELDS.any { key ->
            values(field(key)).any { value -> value.toIntOrNull()?.let { it in FOLLOWING_STATUSES } == true }
        }
    }

    private fun values(value: String?): List<String> = value?.split(',')?.map(String::trim).orEmpty()
}

internal object FollowedViewRequestBlocker {

    fun install(classLoader: ClassLoader, fastStatsPath: String, statsPath: String?) {
        ReportRequestBlocker.installFollowedStats(classLoader, fastStatsPath, statsPath)
    }
}
