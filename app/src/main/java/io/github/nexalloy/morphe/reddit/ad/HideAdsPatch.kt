package io.github.nexalloy.morphe.reddit.ad

import app.morphe.extension.shared.Logger
import io.github.nexalloy.findFieldOrNull
import io.github.nexalloy.morphe.Fingerprint
import io.github.nexalloy.morphe.reddit.misc.version.VersionCheck
import io.github.nexalloy.morphe.reddit.misc.version.is_2026_04_0_or_greater
import io.github.nexalloy.morphe.reddit.misc.version.is_2026_16_0_or_greater
import io.github.nexalloy.patch
import java.lang.reflect.Field
import java.util.concurrent.ConcurrentHashMap

val HideAds = patch(
    name = "Hide ads",
    description = "Adds options to hide ads."
) {
    dependsOn(VersionCheck)

    // region Filter promoted ads (does not work in popular or latest feed)

    val noField = Any()
    val childrenFieldCache = ConcurrentHashMap<Class<*>, Any>()

    fun hideOldAds(fingerprint: Fingerprint) {
        fingerprint.hookMethod {
            val iLink = classLoader.loadClass("com.reddit.domain.model.ILink")
            val getPromoted = iLink.methods.single { it.name == "getPromoted" }
            after { param ->
                val self = param.thisObject ?: return@after
                val childrenField = childrenFieldCache.getOrPut(self.javaClass) {
                    self.javaClass.findFieldOrNull("children")?.apply { isAccessible = true } ?: noField
                } as? Field ?: return@after
                val arrayList = childrenField.get(self) as? Iterable<Any?> ?: return@after
                var result: ArrayList<Any?>? = null
                var filtered = 0
                var total = 0
                for (item in arrayList) {
                    var isAd = false
                    try {
                        if (item != null && iLink.isAssignableFrom(item.javaClass) && getPromoted(item) == true) {
                            isAd = true
                        }
                    } catch (_: Throwable) {
                        Logger.printDebug { "not iLink, keep it" }
                        // not iLink, keep it
                    }
                    if (isAd) {
                        if (result == null) {
                            val cap = if (arrayList is Collection<*>) arrayList.size else 16
                            result = ArrayList<Any?>(cap)
                            var idx = 0
                            for (prev in arrayList) {
                                if (idx++ >= total) break
                                result.add(prev)
                            }
                        }
                        filtered++
                    } else {
                        result?.add(item)
                    }
                    total++
                }
                if (filtered > 0 && result != null) {
                    Logger.printDebug { "Filtered $filtered ads in $total posts" }
                    childrenField.set(self, result)
                }
            }
        }
    }

    hideOldAds(ListingFingerprint)

    if (!is_2026_16_0_or_greater) {
        hideOldAds(SubmittedListingFingerprint)
    }

    AdPostSectionConstructorFingerprint.hookMethod {
        val immutableListBuilder = ::ImmutableListBuilderReference.method
        before {
            Logger.printDebug { "Emptied AdPostSection" }
            it.args[4] = immutableListBuilder(null, arrayListOf<Any>())
        }
    }

    // endregion

    // region Filter comment ads

    CommentsViewModelAdLoaderFingerprint.hookMethod {
        before {
            it.result = Unit
        }
    }

    // As of Reddit 2026.04+, placeholders are not hidden unless 'adsLoadCompleted' is false.
    // Hide placeholders by overriding 'adsLoadCompleted' to true.
    if (is_2026_04_0_or_greater) {
        CommentsAdStateConstructorFingerprint.hookMethod {
            val adsLoadCompletedField = ::adsLoadCompletedField.field
            after {
                adsLoadCompletedField.set(it.thisObject, true)
            }
        }
    }

    // endregion
}