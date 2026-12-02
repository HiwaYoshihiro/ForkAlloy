package io.github.nexalloy.revanced.instagram.ads

import io.github.nexalloy.HookDsl
import io.github.nexalloy.IScopedHookCallback
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook
import java.lang.reflect.Field
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

internal fun interface ReelsRule {
    fun hides(media: Any): Boolean
}

private val rules = CopyOnWriteArrayList<Pair<String, ReelsRule>>()

internal fun addReelsRule(name: String, rule: ReelsRule) {
    synchronized(rules) { if (rules.none { it.first == name }) rules += name to rule }
}

private const val MEDIA = "com.instagram.feed.media.Media"

private val PICKED_BY_INSTAGRAM = setOf(
    "clips_viewer_clips_tab",
    "clips_viewer_homecoming_fyp",
    "clips_viewer_clips_connected",
    "clips_viewer_clips_location",
    "clips_viewer_friends_lane",
    "clips_viewer_trending_only",
    "clips_viewer_clips_shop_lane",
    "clips_viewer_clips_ads_only",
    "clips_viewer_social_debug",
    "clips_viewer_clips_voice_translation_dogfooding",
    "clips_viewer_clips_translated_stickers_dogfooding",
    "clips_viewer_clips_translated_closed_captions_dogfooding",
)

private val NONE = Any()
private val mediaFields = ConcurrentHashMap<Class<*>, Any>()
private val callbackStringFields = ConcurrentHashMap<Class<*>, List<Field>>()

private fun mediaOf(item: Any): Any? {
    val field = mediaFields.getOrPut(item.javaClass) {
        item.javaClass.declaredFields
            .filter { it.type.name == MEDIA && !Modifier.isStatic(it.modifiers) }
            .singleOrNull()?.apply { isAccessible = true } ?: NONE
    } as? Field ?: return null
    return runCatching { field.get(item) }.getOrNull()
}

private fun moduleOf(callback: Any): String? {
    val fields = callbackStringFields.getOrPut(callback.javaClass) {
        val out = ArrayList<Field>()
        var type: Class<*>? = callback.javaClass
        while (type != null && type != Any::class.java) {
            for (f in type.declaredFields) {
                if (f.type != String::class.java || Modifier.isStatic(f.modifiers)) continue
                if (runCatching { f.isAccessible = true }.isSuccess) out += f
            }
            type = type.superclass
        }
        out
    }
    for (f in fields) {
        val value = runCatching { f.get(callback) as? String }.getOrNull()
        if (value?.startsWith("clips_viewer_") == true) return value
    }
    return null
}

private fun filter(items: List<*>): List<*>? {
    var reels = 0
    var keptReels = 0
    var kept: ArrayList<Any?>? = null
    for (i in items.indices) {
        val item = items[i]
        val media = item?.let(::mediaOf)
        if (media == null) {
            kept?.add(item)
            continue
        }
        reels++
        val hidden = rules.any { (_, rule) -> runCatching { rule.hides(media) }.getOrDefault(false) }
        if (hidden) {
            if (kept == null) {
                kept = ArrayList<Any?>(items.size).apply {
                    for (j in 0 until i) add(items[j])
                }
            }
        } else {
            keptReels++
            kept?.add(item)
        }
    }
    if (kept == null) return null
    if (keptReels == 0 && reels > 0) return null
    return kept
}

internal val ReelsPageFilterHook = patch(name = "<ReelsPageFilterHook>") {
    // Anchored on the Compose source-information string "ClipsItemsNetworkCallback_onSuccess",
    // which Instagram 457 no longer emits anywhere. Nothing in this patch can run until the
    // Reels callback is located structurally, and the two ad patches that depend on it fail with
    // this message rather than a bare fingerprint-not-found.
    check(runCatching { ::reelsPageCallbackFingerprint.method }.isSuccess) {
        "Reels ad filtering needs the Reels page callback, which this Instagram build no longer " +
            "identifies by name. Disable this patch until it is re-anchored."
    }
    val callback = ::reelsPageCallbackFingerprint.method
    val sources = ::reelsPageSourceMethodsFingerprint.dexMethodList.map { it.toMethod() }
    check(sources.isNotEmpty()) { "no Reels page source found" }

    val onPage: HookDsl<IScopedHookCallback>.() -> Unit = {
        after { param ->
            if (rules.isEmpty()) return@after
            if (moduleOf(outerParam.thisObject) !in PICKED_BY_INSTAGRAM) return@after
            val items = param.result as? List<*> ?: return@after
            filter(items)?.let { param.result = it }
        }
    }
    callback.hookMethod(scopedHook(*sources.map { it to onPage }.toTypedArray()))
}
