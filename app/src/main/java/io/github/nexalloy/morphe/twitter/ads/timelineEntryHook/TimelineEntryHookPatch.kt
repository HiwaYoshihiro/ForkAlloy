package io.github.nexalloy.morphe.twitter.ads.timelineEntryHook

import app.morphe.extension.shared.Logger
import io.github.nexalloy.patch
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.ConcurrentHashMap

internal var hideAdsEnabled = false
internal var hideRevisitPinnedPostsEnabled = false
internal var hideCommunitiesToJoinEnabled = false
internal var hideCreatorsToSubscribeEnabled = false
internal var hideDetailedPostsEnabled = false
internal var hidePremiumPromptEnabled = false
internal var hideRevisitBookmarksEnabled = false
internal var hideTodaysNewsEnabled = false
internal var hideTopPeopleSearchEnabled = false
internal var hideWhoToFollowEnabled = false

internal object TimelineEntryMatcher {
    private fun hasExactlyThreeDashParts(s: String, firstDash: Int): Boolean {
        if (firstDash < 0) return false
        val secondDash = s.indexOf('-', firstDash + 1)
        if (secondDash < 0) return false
        return s.indexOf('-', secondDash + 1) < 0
    }

    fun isEntryIdRemove(
        entryId: String?,
        hideAds: Boolean,
        hideDetailedPosts: Boolean,
        hideRevisitBookmarks: Boolean,
        hideCommunitiesToJoin: Boolean,
        hideWhoToFollow: Boolean,
        hideCreatorsToSubscribe: Boolean,
        hideRevisitPinnedPosts: Boolean,
        hidePremiumPrompt: Boolean,
        hideTopPeopleSearch: Boolean,
        hideTodaysNews: Boolean,
    ): Boolean {
        if (entryId == null) return false
        val firstDash = entryId.indexOf('-')
        val head = if (firstDash < 0) entryId else entryId.substring(0, firstDash)

        if (head == "cursor" || head == "Guide" || head.startsWith("semantic_core")) return false

        return when {
            (entryId.contains("promoted") || (head == "conversationthread" && hasExactlyThreeDashParts(entryId, firstDash))) && hideAds -> true
            (head == "superhero" || head == "eventsummary") && hideAds -> true
            entryId.contains("rtb") && hideAds -> true
            head.startsWith("tweetdetail") && hideDetailedPosts -> true
            head == "bookmarked" && hideRevisitBookmarks -> true
            entryId.startsWith("community-to-join") && hideCommunitiesToJoin -> true
            entryId.startsWith("who-to-follow") && hideWhoToFollow -> true
            entryId.startsWith("who-to-subscribe") && hideCreatorsToSubscribe -> true
            entryId.startsWith("pinned-tweets") && hideRevisitPinnedPosts -> true
            entryId.startsWith("messageprompt-") && hidePremiumPrompt -> true
            (entryId.startsWith("main-event-") || head == "pivot") && hideAds -> true
            head == "toptabsrpusermodule" && hideTopPeopleSearch -> true
            entryId.startsWith("stories") && hideTodaysNews -> true
            else -> false
        }
    }
}

internal fun isEntryIdRemove(entryId: String?): Boolean = TimelineEntryMatcher.isEntryIdRemove(
    entryId = entryId,
    hideAds = hideAdsEnabled,
    hideDetailedPosts = hideDetailedPostsEnabled,
    hideRevisitBookmarks = hideRevisitBookmarksEnabled,
    hideCommunitiesToJoin = hideCommunitiesToJoinEnabled,
    hideWhoToFollow = hideWhoToFollowEnabled,
    hideCreatorsToSubscribe = hideCreatorsToSubscribeEnabled,
    hideRevisitPinnedPosts = hideRevisitPinnedPostsEnabled,
    hidePremiumPrompt = hidePremiumPromptEnabled,
    hideTopPeopleSearch = hideTopPeopleSearchEnabled,
    hideTodaysNews = hideTodaysNewsEnabled,
)

internal var logTimelineComponents = false

internal val recommendationComponents: MutableSet<String> = ConcurrentHashMap.newKeySet()

private fun matchesComponent(component: String?): Boolean {
    if (component == null || recommendationComponents.isEmpty()) return false
    return recommendationComponents.any { component.contains(it, ignoreCase = true) }
}

private val NO_FIELD = Any()
private val promotedFieldCache = ConcurrentHashMap<Class<*>, Any>()

private fun promotedFieldOf(itemClass: Class<*>, promotedClass: Class<*>): Field? =
    promotedFieldCache.getOrPut(itemClass) {
        itemClass.declaredFields
            .firstOrNull { it.type == promotedClass }
            ?.apply { isAccessible = true }
            ?: NO_FIELD
    } as? Field

private class ModuleShape(val itemsField: Field, val childItemField: Field)

private val NOT_MODULE = Any()
private val moduleShapeCache = ConcurrentHashMap<Class<*>, Any>()
private val listFieldsCache = ConcurrentHashMap<Class<*>, List<Field>>()

private fun moduleShapeOf(item: Any, itemInterface: Class<*>): ModuleShape? {
    val cls = item.javaClass
    moduleShapeCache[cls]?.let { return it as? ModuleShape }

    val listFields = listFieldsCache.getOrPut(cls) {
        cls.declaredFields
            .filter { !Modifier.isStatic(it.modifiers) && List::class.java.isAssignableFrom(it.type) }
            .onEach { it.isAccessible = true }
    }
    var undetermined = false
    for (field in listFields) {
        val first = (field.get(item) as? List<*>)?.firstOrNull { it != null }
        if (first == null) {
            undetermined = true
            continue
        }
        val childField = first.javaClass.declaredFields.firstOrNull {
            !Modifier.isStatic(it.modifiers) && it.type == itemInterface
        } ?: continue
        childField.isAccessible = true
        return ModuleShape(field, childField).also { moduleShapeCache[cls] = it }
    }
    if (!undetermined) moduleShapeCache[cls] = NOT_MODULE
    return null
}

private inline fun <T> resolving(what: String, block: () -> T): T =
    try {
        block()
    } catch (e: Throwable) {
        throw Exception("TimelineEntryHook: could not resolve $what", e)
    }

val TimelineEntryHook = patch(name = "<TimelineEntryHook>") {
    val itemInterface: Class<*> = resolving("mapper row -> UrtTimelineItem") {
        ::dbTimelineEntryToItemFingerprint.method.returnType
    }

    val entryIdGetter: Method = resolving("entryId getter on UrtTimelineItem") {
        itemInterface.declaredMethods.single {
            it.parameterCount == 0 && it.returnType == String::class.java
        }.apply { isAccessible = true }
    }

    val promotedClass: Class<*> = resolving("class TimelinePromotedMetadata") {
        PromotedMetadataToStringFingerprint.declaredClass
    }

    val componentReader: Lazy<Pair<Method, Field>> = lazy {
        val clientEventInfoClass = resolving("class ClientEventInfo") {
            ClientEventInfoToStringFingerprint.declaredClass
        }
        val getter = resolving("ClientEventInfo getter on UrtTimelineItem") {
            itemInterface.declaredMethods.single {
                it.parameterCount == 0 && it.returnType == clientEventInfoClass
            }.apply { isAccessible = true }
        }

        val field = resolving("component field of ClientEventInfo") {
            clientEventInfoClass.declaredFields
                .filter { it.type == String::class.java }
                .minByOrNull { it.name }!!
                .apply { isAccessible = true }
        }
        getter to field
    }

    fun componentOf(item: Any): String? {
        val (getter, field) = componentReader.value
        val info = getter.invoke(item) ?: return null
        return field.get(info) as? String
    }

    fun shouldRemove(item: Any): Boolean {
        if (hideAdsEnabled && promotedFieldOf(item.javaClass, promotedClass)?.get(item) != null) {
            return true
        }

        if (logTimelineComponents || recommendationComponents.isNotEmpty()) {
            val component = componentOf(item)
            if (logTimelineComponents) {
                Logger.printInfo {
                    "[Twitter] timeline item: ${item.javaClass.simpleName} component=$component " +
                        "entryId=${entryIdGetter.invoke(item)}"
                }
            }
            if (matchesComponent(component)) return true
        }

        return isEntryIdRemove(entryIdGetter.invoke(item) as? String)
    }

    fun filterModuleChildren(item: Any): Boolean {
        val shape = moduleShapeOf(item, itemInterface) ?: return false
        val children = shape.itemsField.get(item) as? List<*> ?: return false
        if (children.isEmpty()) return false

        var changed = false
        val kept = ArrayList<Any?>(children.size)
        for (wrapper in children) {
            val child = wrapper?.let { shape.childItemField.get(it) }
            if (child != null && (shouldRemove(child) || filterModuleChildren(child))) {
                changed = true
                continue
            }
            kept.add(wrapper)
        }
        if (!changed) return false
        if (kept.isEmpty()) return true

        shape.itemsField.set(item, kept)
        return false
    }

    ::dbTimelineEntryToItemFingerprint.hookMethod {
        after { param ->
            val item = param.result ?: return@after
            val remove = try {
                shouldRemove(item) || filterModuleChildren(item)
            } catch (e: Throwable) {
                Logger.printException({ "[Twitter] TimelineEntryHook: filtering failed" }, e)
                false
            }
            if (remove) param.result = null
        }
    }
}
