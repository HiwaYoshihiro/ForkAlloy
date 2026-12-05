package io.github.nexalloy.morphe.tiktok.ads

import io.github.nexalloy.callMethodOrNull
import io.github.nexalloy.findClass
import io.github.nexalloy.findFieldOrNull
import io.github.nexalloy.getObjectFieldOrNull
import io.github.nexalloy.isNotStatic
import io.github.nexalloy.setObjectField
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

internal object AwemeAdFilter {

    @Volatile
    var hideAds = false

    @Volatile
    var hidePromotedMusic = false

    @Volatile
    var hideShopCards = false

    @Volatile
    var hidePaidPartnerships = false

    val enabled get() = hideAds || hidePromotedMusic || hideShopCards || hidePaidPartnerships

    val shopCardTypes: MutableSet<Int> = ConcurrentHashMap.newKeySet<Int>().apply { add(NATIVE_EC_CARD_TYPE) }

    private lateinit var awemeClass: Class<*>
    private var mIsAd: Method? = null
    private var mIsSoftAd: Method? = null
    private var mGetAwemeRawAd: Method? = null
    private var mIsWithPromotionalMusic: Method? = null
    private var mGetBrandContentAccounts: Method? = null
    private var mGetCommerceVideoAuthInfo: Method? = null
    private var mGetAnchorsExtras: Method? = null
    private var mGetContentModel: Method? = null
    private var mGetCardInsertInfo: Method? = null
    private var mGetAuthor: Method? = null

    private val zeroArgMethodCache = ConcurrentHashMap<Class<*>, ConcurrentHashMap<String, Any>>()
    private val namedFieldCache = ConcurrentHashMap<Class<*>, ConcurrentHashMap<String, Any>>()

    private fun resolveZeroArg(cls: Class<*>, name: String): Method? =
        runCatching { cls.getMethod(name).apply { isAccessible = true } }.getOrNull()

    private fun invokeCached(target: Any, name: String): Any? {
        val cls = target.javaClass
        val byName = zeroArgMethodCache.getOrPut(cls) { ConcurrentHashMap() }
        val m = byName.getOrPut(name) {
            resolveZeroArg(cls, name) ?: NO_FIELD
        } as? Method ?: return null
        return runCatching { m.invoke(target) }.getOrNull()
    }

    private fun invokeOpt(method: Method?, target: Any): Any? =
        method?.let { runCatching { it.invoke(target) }.getOrNull() }

    private fun cachedField(cls: Class<*>, name: String): Field? {
        val byName = namedFieldCache.getOrPut(cls) { ConcurrentHashMap() }
        return byName.getOrPut(name) {
            cls.findFieldOrNull(name)?.apply { isAccessible = true } ?: NO_FIELD
        } as? Field
    }

    fun init(classLoader: ClassLoader) {
        val cls = AWEME_CLASS.findClass(classLoader)
        awemeClass = cls
        mIsAd = resolveZeroArg(cls, "isAd")
        mIsSoftAd = resolveZeroArg(cls, "isSoftAd")
        mGetAwemeRawAd = resolveZeroArg(cls, "getAwemeRawAd")
        mIsWithPromotionalMusic = resolveZeroArg(cls, "isWithPromotionalMusic")
        mGetBrandContentAccounts = resolveZeroArg(cls, "getBrandContentAccounts")
        mGetCommerceVideoAuthInfo = resolveZeroArg(cls, "getCommerceVideoAuthInfo")
        mGetAnchorsExtras = resolveZeroArg(cls, "getAnchorsExtras")
        mGetContentModel = resolveZeroArg(cls, "getContentModel")
        mGetCardInsertInfo = resolveZeroArg(cls, "getCardInsertInfo")
        mGetAuthor = resolveZeroArg(cls, "getAuthor")
    }

    fun isFiltered(item: Any?): Boolean {
        if (item == null || !::awemeClass.isInitialized || !awemeClass.isInstance(item)) return false
        val matched = (hideAds && isAd(item)) ||
                (hideShopCards && isShopCard(item)) ||
                (hidePaidPartnerships && isPaidPartnership(item)) ||
                (hidePromotedMusic && invokeOpt(mIsWithPromotionalMusic, item) == true)
        return matched && !SignedInUser.owns(item)
    }

    fun isAdItem(item: Any?): Boolean {
        if (!hideAds || item == null || !::awemeClass.isInitialized || !awemeClass.isInstance(item)) return false
        return isAd(item) && !SignedInUser.owns(item)
    }

    private fun isAd(item: Any): Boolean =
        invokeOpt(mIsAd, item) == true ||
                invokeOpt(mIsSoftAd, item) == true ||
                invokeOpt(mGetAwemeRawAd, item) != null

    private fun isPaidPartnership(item: Any): Boolean {
        val accounts = invokeOpt(mGetBrandContentAccounts, item) as? Collection<*>
        if (!accounts.isNullOrEmpty()) return true

        invokeOpt(mGetCommerceVideoAuthInfo, item)?.let { commerce ->
            if (invokeCached(commerce, "isBrandedContent") == true ||
                invokeCached(commerce, "isBrandOrganicContent") == true ||
                commerce.nonZero("getBrandedContentType") ||
                commerce.nonZero("getBrandOrganicType") ||
                !(invokeCached(commerce, "getEcSearchBoBcLabelText") as? String).isNullOrBlank()
            ) return true
        }

        return hasCommissionDisclosure(item) || hasLocalAllianceLabel(item)
    }

    private fun Any.nonZero(getter: String) = (invokeCached(this, getter) as? Number)?.toLong()?.let { it != 0L } == true

    private const val COMMISSION_DISCLOSURE = "panel_top_disclosure_label"

    private fun hasCommissionDisclosure(item: Any): Boolean {
        val extras = (invokeOpt(mGetAnchorsExtras, item) as? String)?.trim()
        if (extras.isNullOrEmpty() || !extras.contains("\"$COMMISSION_DISCLOSURE\"")) return false
        return runCatching {
            val label = JSONObject(extras).optJSONObject(COMMISSION_DISCLOSURE) ?: return false
            label.optString("display_text").isNotBlank() || label.optString("truncatable_text").isNotBlank()
        }.getOrDefault(false)
    }

    private fun hasLocalAllianceLabel(item: Any): Boolean {
        val contentModel = invokeOpt(mGetContentModel, item) ?: return false
        val businessField = cachedField(contentModel.javaClass, "standardBusinessModel") ?: return false
        val business = runCatching { businessField.get(contentModel) }.getOrNull() ?: return false
        val alliance = invokeCached(business, "getLocalAllianceInfo") ?: return false
        return invokeCached(alliance, "showBottomLabel") == true
    }

    private val SEARCH_AD_FIELDS = arrayOf("aiAdCard", "brandZoneCard", "preciseAd", "multiAdCard")

    fun isSearchAdCard(card: Any?): Boolean {
        if (!hideAds || card == null) return false
        if (invokeCached(card, "isAdOrContainAd") == true) return true
        for (name in SEARCH_AD_FIELDS) {
            val f = cachedField(card.javaClass, name)
            if (f != null && runCatching { f.get(card) }.getOrNull() != null) return true
        }
        val awemeField = cachedField(card.javaClass, "aweme")
        val aweme = awemeField?.let { runCatching { it.get(card) }.getOrNull() }
        return isAdItem(aweme)
    }

    private object SignedInUser {
        private const val TTL_MS = 10_000L

        @Volatile private var uid: String? = null
        @Volatile private var readAt = 0L
        @Volatile private var unavailable = false
        private var serviceManager: Any? = null
        private var getService: Method? = null
        private var accountClass: Class<*>? = null

        fun owns(item: Any): Boolean {
            val self = currentUid() ?: return false
            val author = invokeOpt(mGetAuthor, item) ?: return false
            return self == invokeCached(author, "getUid")
        }

        private fun currentUid(): String? {
            val now = System.currentTimeMillis()
            if (now - readAt < TTL_MS) return uid
            uid = read()
            readAt = now
            return uid
        }

        private fun read(): String? {
            if (unavailable) return null
            return try {
                if (accountClass == null) {
                    val loader = awemeClass.classLoader
                    val manager = Class.forName("com.ss.android.ugc.aweme.framework.services.ServiceManager", false, loader)
                    accountClass = Class.forName("com.ss.android.ugc.aweme.IAccountUserService", false, loader)
                    getService = manager.getMethod("getService", Class::class.java)
                    serviceManager = manager.getMethod("get").invoke(null)
                }
                val service = getService!!.invoke(serviceManager, accountClass) ?: return null
                if (invokeCached(service, "isLogin") != true) return null
                (invokeCached(service, "getCurUserId") as? String)?.takeIf { it.isNotEmpty() && it != "0" }
            } catch (_: ClassNotFoundException) {
                unavailable = true
                null
            } catch (_: NoSuchMethodException) {
                unavailable = true
                null
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun isShopCard(item: Any): Boolean {
        val cardInsertInfo = invokeOpt(mGetCardInsertInfo, item) ?: return false
        val cardType = invokeCached(cardInsertInfo, "getCardType") as? Int ?: return false
        return cardType in shopCardTypes
    }

    fun filteredCopyOrNull(list: List<*>?, unwrap: (Any?) -> Any? = { it }): ArrayList<Any?>? {
        if (!enabled || list.isNullOrEmpty()) return null
        return try {
            var kept: ArrayList<Any?>? = null
            for (i in list.indices) {
                val element = list[i]
                if (isFiltered(unwrap(element))) {
                    if (kept == null) {
                        kept = ArrayList<Any?>(list.size).apply {
                            for (j in 0 until i) add(list[j])
                        }
                    }
                } else {
                    kept?.add(element)
                }
            }
            kept
        } catch (_: ConcurrentModificationException) {
            null
        }
    }

    fun filterListField(owner: Any?, fieldName: String, unwrap: (Any?) -> Any? = { it }): Int {
        owner ?: return 0
        val field = cachedField(owner.javaClass, fieldName) ?: return 0
        val list = runCatching { field.get(owner) as? List<*> }.getOrNull() ?: return 0
        val kept = filteredCopyOrNull(list, unwrap) ?: return 0
        val removed = list.size - kept.size
        @Suppress("UNCHECKED_CAST")
        val edited = runCatching { (list as MutableList<Any?>).run { clear(); addAll(kept) } }.isSuccess
        if (!edited) runCatching { field.set(owner, kept) }
        return removed
    }

    private val awemeFields = ConcurrentHashMap<Class<*>, Any>()
    private val NO_FIELD = Any()

    fun awemeOf(element: Any?): Any? {
        if (element == null || !::awemeClass.isInitialized) return null
        if (awemeClass.isInstance(element)) return element
        val field = awemeFields.getOrPut(element.javaClass) {
            element.javaClass.findFieldOrNull("aweme")?.takeIf { awemeClass.isAssignableFrom(it.type) } ?: NO_FIELD
        }
        return if (field is Field) field.get(element) else invokeCached(element, "getAweme")
    }

    private val singleListFields = ConcurrentHashMap<Class<*>, Any>()

    fun singleListField(owner: Any): Field? =
        singleListFields.getOrPut(owner.javaClass) {
            generateSequence(owner.javaClass) { it.superclass }
                .takeWhile { it != Any::class.java }
                .flatMap { it.declaredFields.asSequence() }
                .filter { it.isNotStatic && List::class.java.isAssignableFrom(it.type) }
                .singleOrNull()
                ?.apply { isAccessible = true }
                ?: NO_FIELD
        } as? Field

    private val seen = object : LinkedHashMap<Int, WeakReference<Any>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, WeakReference<Any>>?) = size > 256
    }

    fun markFirstSeen(owner: Any): Boolean = synchronized(seen) {
        val key = System.identityHashCode(owner)
        if (seen[key]?.get() === owner) return false
        seen[key] = WeakReference(owner)
        true
    }
}
