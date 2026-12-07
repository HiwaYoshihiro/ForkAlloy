package io.github.nexalloy.community.pinterest

import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.patch
import org.luckypray.dexkit.query.enums.UsingType
import org.luckypray.dexkit.query.matchers.FieldMatcher
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.IdentityHashMap
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

const val PINTEREST_PACKAGE_NAME = "com.pinterest"

private const val ADVERTISING_ID_INFO = "com.google.android.gms.ads.identifier.AdvertisingIdClient\$Info"
private const val LEGACY_FEED = "com.pinterest.legacy.feeds.Feed"

// region Fingerprints

internal val pinterestFeedCtorFingerprint = findMethodDirect {
    val feedClass = findClass {
        matcher { usingEqStrings(", _items count:") }
    }.single()
    feedClass.methods.single { m ->
        m.name == "<init>" &&
            m.paramCount == 4 &&
            m.paramTypeNames.count { it == "java.util.List" } == 1
    }
}

internal val pinterestFeedListAccessorFingerprint = findMethodDirect {
    val feedClass = pinterestFeedCtorFingerprint().declaredClass!!
    feedClass.methods.first { m ->
        !Modifier.isAbstract(m.modifiers) &&
            !Modifier.isStatic(m.modifiers) &&
            m.paramCount == 0 &&
            m.returnTypeName == "java.util.List"
    }
}

internal val pinterestPagedResponseCtorFingerprint = findMethodDirect {
    val cls = findClass {
        matcher { usingEqStrings("PagedResponse(bookmark=") }
    }.single()
    cls.methods.single { m ->
        m.name == "<init>" &&
            m.paramTypeNames == listOf("java.lang.String", "java.lang.String", "java.util.List")
    }
}

internal val pinterestModelListWithBookmarkCtorFingerprint = findMethodDirect {
    val cls = findClass {
        matcher { usingEqStrings("ModelListWithBookmark(models=") }
    }.single()
    cls.methods.single { m ->
        m.name == "<init>" && m.paramTypeNames.firstOrNull() == "java.util.List"
    }
}

internal val pinterestLegacyFeedItemsFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = LEGACY_FEED
            returnType = "void"
            paramTypes("java.util.List")
        }
    }.single { !Modifier.isAbstract(it.modifiers) && it.name != "<init>" }
}

internal val pinterestMetaAdsConsentFingerprint = findMethodDirect {
    val configMethod = findMethod {
        matcher {
            addUsingField(FieldMatcher().name("META_AUDIENCE_NETWORK"), UsingType.Read)
        }
    }.single { m ->
        m.usingStrings.contains("android_ads_3p_config_consent") ||
            m.invokes.any { it.name == "getThirdPartyAdConfigForSdksSuspend" }
    }
    val vendorEnum = configMethod.instructions.firstNotNullOf { insn ->
        insn.fieldRef?.takeIf { it.name == "META_AUDIENCE_NETWORK" && it.typeName == it.declaredClassName }
    }.typeName
    configMethod.invokes.filter {
        it.returnTypeName == "boolean" && it.paramTypeNames == listOf(vendorEnum)
    }.distinctBy { it.descriptor }.single()
}

internal val pinterestAdIdGetIdFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = ADVERTISING_ID_INFO
            name = "getId"
            returnType = "java.lang.String"
            paramCount = 0
        }
    }.single()
}

internal val pinterestAdIdLimitTrackingFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = ADVERTISING_ID_INFO
            name = "isLimitAdTrackingEnabled"
            returnType = "boolean"
            paramCount = 0
        }
    }.single()
}

// endregion

// region Patches

val DisableAds = patch(
    name = "Disable ads",
    description = "Filters promoted and sponsored pins out of Pinterest home, search, related, and board feeds.",
) {
    var landed = 0

    for ((label, prop) in listOf(
        "pinterest:ads:feed-ctor" to ::pinterestFeedCtorFingerprint,
        "pinterest:ads:paged-response" to ::pinterestPagedResponseCtorFingerprint,
        "pinterest:ads:model-list" to ::pinterestModelListWithBookmarkCtorFingerprint,
    )) {
        if (layer(label) {
                prop.constructor.hookMethod {
                    after { param -> PinterestAdFilter.filterObject(param.thisObject) }
                }
            }
        ) landed++
    }

    if (layer("pinterest:ads:feed-accessor") {
            ::pinterestFeedListAccessorFingerprint.method.hookMethod {
                after { param -> PinterestAdFilter.filterListOnce(param.result) }
            }
        }
    ) landed++

    if (layer("pinterest:ads:legacy-feed") {
            ::pinterestLegacyFeedItemsFingerprint.method.hookMethod {
                before { param ->
                    val list = param.args.getOrNull(0) as? List<*> ?: return@before
                    val filtered = PinterestAdFilter.filterCopy(list)
                    if (filtered !== list) param.args[0] = filtered
                }
            }
        }
    ) landed++

    layer("pinterest:ads:meta-consent") {
        ::pinterestMetaAdsConsentFingerprint.method.hookMethod {
            before { param ->
                if ((param.args.getOrNull(0) as? Enum<*>)?.name == "META_AUDIENCE_NETWORK") {
                    param.result = false
                }
            }
        }
    }

    check(landed > 0) { "No Pinterest Disable ads hook resolved" }
}

val NeutralizeAdvertisingId = patch(
    name = "Neutralize advertising ID",
    description = "Returns an empty Google Advertising ID and forces Limit Ad Tracking enabled.",
) {
    ::pinterestAdIdGetIdFingerprint.method.hookMethod {
        before { it.result = "" }
    }
    ::pinterestAdIdLimitTrackingFingerprint.method.hookMethod {
        before { it.result = true }
    }
}

val PinterestPatches = arrayOf<Patch>(
    DisableAds,
    NeutralizeAdvertisingId,
)

// endregion

// region Runtime Filter (Gson @SerializedName reflection)

internal object PinterestAdFilter {
    private const val MAX_FILTER_DEPTH = 3

    private val BOOLEAN_MARKERS = setOf(
        "is_promoted",
        "is_active_ad",
        "is_cpc_ad",
        "is_third_party_ad",
        "is_downstream_promotion",
        "promoted_is_lead_ad",
    )

    private val STRING_MARKERS = setOf(
        "ad_destination_url",
        "pin_promotion_id",
        "pin_promotion_id_reformatted",
        "promoted_android_deep_link",
    )

    private val OBJECT_MARKERS = setOf("ad_data")

    private val markerCache = ConcurrentHashMap<Class<*>, List<Field>>()
    private val annotationValueCache = ConcurrentHashMap<Class<*>, Method>()
    private val filteredLists: MutableMap<Any, Boolean> = Collections.synchronizedMap(WeakHashMap())

    fun filterObject(obj: Any?) {
        if (obj == null) return
        filterRecursive(obj, 0, IdentityHashMap())
    }

    fun filterListOnce(list: Any?) {
        if (list !is MutableList<*>) return
        synchronized(filteredLists) {
            if (filteredLists.containsKey(list)) return
            filteredLists[list] = true
        }
        removeAdsInPlace(list, 0)
    }

    fun filterCopy(list: List<*>): List<*> {
        if (list.isEmpty()) return list
        var ads = 0
        for (item in list) {
            if (isAd(item)) ads++
        }
        if (ads == 0 || ads >= list.size) return list
        return list.filterTo(ArrayList(list.size - ads)) { !isAd(it) }
    }

    private fun filterRecursive(obj: Any, depth: Int, seen: IdentityHashMap<Any, Boolean>) {
        if (depth > MAX_FILTER_DEPTH || seen.put(obj, true) != null) return
        runCatching {
            var cur: Class<*>? = obj.javaClass
            while (cur != null) {
                val name = cur.name
                if (name.startsWith("java.") || name.startsWith("android.") ||
                    name.startsWith("kotlin.") || name.startsWith("androidx.")
                ) break
                for (field in cur.declaredFields) {
                    if (Modifier.isStatic(field.modifiers)) continue
                    if (!List::class.java.isAssignableFrom(field.type)) continue
                    field.isAccessible = true
                    val value = field.get(obj) as? MutableList<*> ?: continue
                    removeAdsInPlace(value, depth)
                }
                cur = cur.superclass
            }
        }
    }

    private fun removeAdsInPlace(items: MutableList<*>, depth: Int) {
        if (items.isEmpty()) return
        runCatching {
            synchronized(items) {
                val total = items.size
                var matching = 0
                for (item in items) {
                    if (isAd(item)) matching++
                }
                if (matching == 0) {
                    if (depth < MAX_FILTER_DEPTH) {
                        for (item in items) {
                            if (item != null && !isCandidateModel(item.javaClass)) {
                                filterRecursive(item, depth + 1, IdentityHashMap())
                            }
                        }
                    }
                    return
                }
                // Keep page intact if every single element matched so pagination does not terminate early.
                if (matching >= total) return

                val iterator = items.iterator()
                while (iterator.hasNext()) {
                    if (isAd(iterator.next())) {
                        try {
                            iterator.remove()
                        } catch (_: UnsupportedOperationException) {
                            return
                        }
                    }
                }
            }
        }
    }

    private fun isCandidateModel(clazz: Class<*>): Boolean = markersFor(clazz).isNotEmpty()

    private fun isAd(model: Any?): Boolean {
        if (model == null) return false
        for (field in markersFor(model.javaClass)) {
            val value = runCatching { field.get(model) }.getOrNull()
            if (isTruthy(value)) return true
        }
        return false
    }

    private fun isTruthy(value: Any?): Boolean = when (value) {
        null -> false
        is Boolean -> value
        is CharSequence -> value.isNotEmpty()
        is Collection<*> -> value.isNotEmpty()
        is Map<*, *> -> value.isNotEmpty()
        else -> true
    }

    private fun markersFor(clazz: Class<*>): List<Field> {
        markerCache[clazz]?.let { return it }
        val markers = ArrayList<Field>()
        runCatching {
            var cur: Class<*>? = clazz
            while (cur != null && !cur.name.startsWith("java.")) {
                for (field in cur.declaredFields) {
                    val serializedName = serializedNameOf(field) ?: continue
                    if (serializedName in BOOLEAN_MARKERS ||
                        serializedName in STRING_MARKERS ||
                        serializedName in OBJECT_MARKERS
                    ) {
                        field.isAccessible = true
                        markers.add(field)
                    }
                }
                cur = cur.superclass
            }
        }
        val frozen = if (markers.isEmpty()) emptyList() else Collections.unmodifiableList(markers)
        markerCache[clazz] = frozen
        return frozen
    }

    private fun serializedNameOf(field: Field): String? {
        for (annotation in field.declaredAnnotations) {
            val type = annotation.annotationClass.java
            val valueMethod = annotationValueCache[type] ?: run {
                val m = runCatching { type.getMethod("value") }.getOrNull()
                    ?.takeIf { it.returnType == String::class.java }
                    ?: continue
                annotationValueCache[type] = m
                m
            }
            val value = runCatching { valueMethod.invoke(annotation) as? String }.getOrNull()
            if (value != null) return value
        }
        return null
    }
}

// endregion
