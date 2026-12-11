package io.github.nexalloy.mrxsin.gmail.community

import android.net.Uri
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch
import io.github.nexalloy.scopedHook
import java.util.Collections
import java.util.Locale

private const val SHOW_IMAGES_ASK = 1

val HideAI = patch(
    name = "Hide AI",
    description = "Hides Gemini, Help me write, Polish, summaries, the AI inbox, and Gemini replies.",
) {
    var landed = 0

    if (layer("gmail:hide-ai:eligibility") {
            val ineligibleField = ::gmailGenAiIneligibleFieldFingerprint.field.apply { isAccessible = true }
            val ineligible = ineligibleField.get(null)
            checkNotNull(ineligible) { "GenAI ineligible singleton is null" }
            val ctor = ::gmailGenAiEligibilityCtorFingerprint.constructor
            val indices = gmailAiFeatureIndices(ctor.declaringClass, ctor.parameterTypes, ineligibleField.type)
            ctor.hookMethod {
                before { param ->
                    for (idx in indices) {
                        if (idx < param.args.size) param.args[idx] = ineligible
                    }
                }
            }
        }
    ) landed++

    if (layer("gmail:hide-ai:sidekick") {
            val isGoogleAccount = ::gmailSidekickIsGoogleAccountFingerprint.method
            ::gmailSidekickFutureFingerprint.hookMethod(
                scopedHook(isGoogleAccount) {
                    before { it.result = false }
                },
            )
        }
    ) landed++

    if (layer("gmail:hide-ai:search") {
            ::gmailSearchBarGeminiTestFingerprint.method.hookMethod {
                before { it.result = false }
            }
        }
    ) landed++

    if (layer("gmail:hide-ai:toolbar") {
            ::gmailConversationToolbarGeminiTestFingerprint.method.hookMethod {
                before { it.result = false }
            }
            ::gmailActionBarGeminiShowFingerprint.method.hookMethod {
                before { it.args[0] = false }
            }
        }
    ) landed++

    if (layer("gmail:hide-ai:meet") {
            ::gmailMeetGeminiBindFingerprint.method.hookMethod {
                before { param ->
                    param.args[0] = false
                    param.args[1] = false
                }
            }
        }
    ) landed++

    check(landed > 0) { "No Gmail Hide AI layer resolved" }
}

val HideUpsells = patch(
    name = "Hide upsells",
    description = "Hides dismissible storage nags and Google One, Gemini, and Workspace upgrade offers.",
) {
    var landed = 0

    if (layer("gmail:hide-upsells:storage-banner") {
            val bannerField = ::gmailDismissibleStorageBannerFieldFingerprint.field.apply { isAccessible = true }
            val saved = ThreadLocal<Any?>()
            ::gmailDismissibleStorageBannerBindFingerprint.method.hookMethod {
                before { param ->
                    val state = param.args.getOrNull(0) ?: return@before
                    saved.set(bannerField.get(state))
                    bannerField.set(state, null)
                }
                after { param ->
                    val state = param.args.getOrNull(0)
                    val prev = saved.get()
                    saved.remove()
                    if (state != null && prev != null) {
                        runCatching { bannerField.set(state, prev) }
                    }
                }
            }
        }
    ) landed++

    if (layer("gmail:hide-upsells:storage-card") {
            ::gmailAccountMenuStorageCardFingerprint.method.hookMethod {
                before { it.result = null }
            }
        }
    ) landed++

    if (layer("gmail:hide-upsells:gemnova") {
            ::gmailGemnovaUpsellBannerFingerprint.method.hookMethod {
                before { it.result = null }
            }
            ::gmailGemnovaUpsellCardFingerprint.method.hookMethod {
                before { it.result = null }
            }
        }
    ) landed++

    if (layer("gmail:hide-upsells:workspace-offers") {
            val wrapperCtor = ::gmailWorkspaceOffersWrapperClassFingerprint.clazz
                .getDeclaredConstructor(List::class.java)
                .apply { isAccessible = true }
            ::gmailWorkspaceOffersBuilderFingerprint.method.hookMethod {
                before { param ->
                    param.result = wrapperCtor.newInstance(Collections.emptyList<Any>())
                }
            }
        }
    ) landed++

    check(landed > 0) { "No Gmail Hide upsells layer resolved" }
}

val TurnOffSmartCompose = patch(
    name = "Turn off Smart Compose",
    description = "Turns off Smart Compose and Smart Reply so typed drafts are not sent for suggestions.",
) {
    var landed = 0
    if (layer("gmail:smart-compose") {
            ::gmailSmartComposeEnabledFingerprint.method.hookMethod {
                before { it.result = false }
            }
        }
    ) landed++
    if (layer("gmail:smart-reply") {
            ::gmailSmartReplyEnabledFingerprint.method.hookMethod {
                before { it.result = false }
            }
        }
    ) landed++
    check(landed > 0) { "No Gmail Smart Compose/Reply getter resolved" }
}

val BlockRemoteImages = patch(
    name = "Block remote images",
    description = "Forces Ask before displaying external images so tracking pixels do not fire automatically.",
) {
    val showImagesField = ::gmailSettingsShowImagesFieldFingerprint.field.apply { isAccessible = true }
    val ctors = ::gmailSettingsShowImagesCtorsFingerprint.dexMethodList
    check(ctors.isNotEmpty()) { "No Gmail Settings constructors resolved" }
    ctors.forEach { ctor ->
        ctor.hookMethod {
            after { param ->
                val target = param.thisObject ?: return@after
                showImagesField.setInt(target, SHOW_IMAGES_ASK)
            }
        }
    }
}

val StripLinkTrackers = patch(
    name = "Strip link trackers",
    description = "Opens links without Google's redirect wrapper and strips utm and click-tracking parameters.",
) {
    ::gmailConversationWebViewOverrideFingerprint.method.hookMethod {
        before { param ->
            val rawUrl = param.args.getOrNull(1) as? String ?: return@before
            val cleaned = GmailLinkCleaner.clean(rawUrl)
            if (cleaned != null && cleaned != rawUrl) {
                param.args[1] = cleaned
            }
        }
    }
}

internal object GmailLinkCleaner {
    private const val GMAIL_LINK_PREFIX = "gmail-link:"
    private val TRACKERS = setOf(
        "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "yclid", "igshid", "ttclid",
        "mc_cid", "mc_eid", "_hsenc", "_hsmi", "mkt_tok",
    )

    fun clean(url: String?): String? {
        if (url == null) return null
        return runCatching {
            if (url.startsWith(GMAIL_LINK_PREFIX)) cleanGmailLink(url) else cleanWeb(url)
        }.getOrDefault(url)
    }

    private fun cleanGmailLink(url: String): String {
        val at = url.indexOf('?')
        if (at < 0) return url
        val pairs = url.substring(at + 1).split('&')
        val isWarning = pairs.any { it.startsWith("safeRedirectReason=") }
        val out = StringBuilder(url.substring(0, at + 1))
        var first = true
        for (rawPair in pairs) {
            if (rawPair.isEmpty()) continue
            if (!isWarning && rawPair.startsWith("safeRedirectUrl=")) continue
            val pair = if (rawPair.startsWith("url=")) {
                "url=" + Uri.encode(cleanWeb(Uri.decode(rawPair.substring(4))))
            } else {
                rawPair
            }
            if (!first) out.append('&')
            out.append(pair)
            first = false
        }
        return out.toString()
    }

    private fun cleanWeb(url: String?): String? {
        if (url == null) return null
        return runCatching {
            var current: String = url
            repeat(3) {
                val inner = unwrapGoogleRedirect(current) ?: return@repeat
                current = inner
            }
            stripTrackers(current)
        }.getOrDefault(url)
    }

    private fun unwrapGoogleRedirect(url: String): String? {
        val uri = Uri.parse(url)
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (host != "google.com" && host != "www.google.com") return null
        if (uri.path != "/url") return null
        val target = uri.getQueryParameter("q")?.takeIf { it.isNotEmpty() }
            ?: uri.getQueryParameter("url")
            ?: return null
        val lower = target.lowercase(Locale.ROOT)
        return target.takeIf { lower.startsWith("http://") || lower.startsWith("https://") }
    }

    private fun stripTrackers(url: String): String {
        val uri = Uri.parse(url)
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return url
        if (scheme != "http" && scheme != "https") return url
        val query = uri.encodedQuery ?: return url
        if (query.isEmpty()) return url

        val kept = StringBuilder()
        var dropped = false
        for (pair in query.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val name = Uri.decode(if (eq < 0) pair else pair.substring(0, eq)).lowercase(Locale.ROOT)
            if (name.startsWith("utm_") || name in TRACKERS) {
                dropped = true
                continue
            }
            if (kept.isNotEmpty()) kept.append('&')
            kept.append(pair)
        }
        if (!dropped) return url
        return uri.buildUpon()
            .encodedQuery(if (kept.isEmpty()) null else kept.toString())
            .build()
            .toString()
    }
}

val RemoveTelemetry = patch(
    name = "Remove telemetry",
    description = "Disables Gmail link-click logging, survey host fetching, and GrowthKit promo sync.",
) {
    var landed = 0

    if (layer("gmail:telemetry:link-click") {
            ::gmailLinkClickLogFingerprint.method.hookMethod {
                before { it.result = null }
            }
        }
    ) landed++

    if (layer("gmail:telemetry:survey-host") {
            ::gmailSurveyHostGetterFingerprint.method.hookMethod {
                before { it.result = "scone-pa.invalid" }
            }
        }
    ) landed++

    if (layer("gmail:telemetry:growthkit") {
            val futureClass = classLoader.loadClass("com.google.common.util.concurrent.SettableFuture")
            val create = futureClass.getMethod("create")
            val set = futureClass.getMethod("set", Any::class.java)
            ::gmailGrowthKitStartFingerprint.method.hookMethod {
                before { param ->
                    val future = create.invoke(null)
                    set.invoke(future, null)
                    param.result = future
                }
            }
        }
    ) landed++

    check(landed > 0) { "No Gmail Remove telemetry layer resolved" }
}
