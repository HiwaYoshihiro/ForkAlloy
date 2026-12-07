package io.github.nexalloy.community.amazon

import android.webkit.WebView
import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodDirect
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import org.luckypray.dexkit.query.enums.StringMatchType
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Modifier
import java.lang.reflect.Proxy

const val AMAZON_PACKAGE_NAME = "com.amazon.mShop.android.shopping"

private const val WEB_VIEW_CLIENT = "com.amazon.mShop.web.MShopWebViewClient"
private const val MOBILE_WEBLAB = "com.amazon.weblab.mobile.IMobileWeblab"
private const val ELIGIBILITY_MANAGER = "com.amazon.mShop.savX.manager.eligibility.SavXStableEligibilityManager"
private const val ELIGIBILITY_STATE = "com.amazon.mShop.savX.manager.eligibility.SavXEligibilityState"

internal val amazonPageCommitVisibleFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = WEB_VIEW_CLIENT
            name = "onPageCommitVisible"
            paramTypes("android.webkit.WebView", "java.lang.String")
            returnType = "void"
        }
    }.single()
}

internal val amazonPageFinishedFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = WEB_VIEW_CLIENT
            name = "onPageFinished"
            paramTypes("android.webkit.WebView", "java.lang.String")
            returnType = "void"
        }
    }.single()
}

internal val amazonSavXEvaluateEligibilityFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = ELIGIBILITY_MANAGER
            name = "evaluateEligibility"
            returnType = ELIGIBILITY_STATE
            paramCount = 0
        }
    }.single { !Modifier.isAbstract(it.modifiers) }
}

internal val amazonSavXIsEligibleFingerprint = findMethodDirect {
    findMethod {
        matcher {
            declaredClass = ELIGIBILITY_MANAGER
            name = "isEligible"
            returnType = "boolean"
            paramCount = 0
        }
    }.single { !Modifier.isAbstract(it.modifiers) }
}

internal val amazonWeblabTreatmentAssignmentFingerprint = findMethodListDirect {
    findMethod {
        matcher {
            declaredClass { className("com.amazon.", StringMatchType.StartsWith) }
            name = "getTreatmentAssignment"
            returnType = "java.lang.String"
            paramCount = 0
        }
    }.filter { !Modifier.isAbstract(it.modifiers) && !Modifier.isStatic(it.modifiers) }
}

internal val amazonWeblabTreatmentAndTriggerFingerprint = findMethodListDirect {
    findMethod {
        matcher {
            declaredClass { className("com.amazon.", StringMatchType.StartsWith) }
            name = "getTreatmentAndRecordTrigger"
            paramCount = 0
        }
    }.filter { !Modifier.isAbstract(it.modifiers) && !Modifier.isStatic(it.modifiers) }
}

val HideSponsoredListings = patch(
    name = "Hide sponsored listings",
    description = "Hides sponsored products and ad carousels in Amazon search results and product pages.",
) {
    var landed = 0
    if (layer("amazon:sponsored:commit") {
            ::amazonPageCommitVisibleFingerprint.method.hookMethod {
                before { param -> AmazonSponsoredFilter.hide(param.args.getOrNull(0) as? WebView) }
            }
        }
    ) landed++
    if (layer("amazon:sponsored:finished") {
            ::amazonPageFinishedFingerprint.method.hookMethod {
                before { param -> AmazonSponsoredFilter.hide(param.args.getOrNull(0) as? WebView) }
            }
        }
    ) landed++
    check(landed > 0) { "No Amazon MShopWebViewClient hook resolved" }
}

val DisableAI = patch(
    name = "Disable AI",
    description = "Turns off Rufus shopping assistant and Amazon Pay AI assistant weblabs.",
    use = false,
) {
    var landed = 0

    if (layer("amazon:ai:savx") {
            val stateClass = classLoader.loadClass(ELIGIBILITY_STATE)
            val notEligible = stateClass.getField("NOT_ELIGIBLE").get(null)
            ::amazonSavXEvaluateEligibilityFingerprint.method.hookMethod {
                before { it.result = notEligible }
            }
            ::amazonSavXIsEligibleFingerprint.method.hookMethod {
                before { it.result = false }
            }
        }
    ) landed++

    if (layer("amazon:ai:weblab") {
            val weblabInterface = classLoader.loadClass(MOBILE_WEBLAB)
            val getNameMethod = weblabInterface.getMethod("getName")
            val resultInterface = runCatching {
                classLoader.loadClass("${MOBILE_WEBLAB}TreatmentAndTriggerResult")
            }.getOrNull()

            fun isAiWeblab(target: Any?): Boolean {
                if (target == null || !weblabInterface.isInstance(target)) return false
                val name = runCatching { getNameMethod.invoke(target) as? String }.getOrNull() ?: return false
                return name.startsWith("RUFUS_") || name.contains("_RUFUS_") || name.contains("AI_ASSISTANT")
            }

            val assignments = ::amazonWeblabTreatmentAssignmentFingerprint.dexMethodList
            val triggers = ::amazonWeblabTreatmentAndTriggerFingerprint.dexMethodList
            check(assignments.isNotEmpty() || triggers.isNotEmpty()) {
                "No IMobileWeblab treatment implementations found"
            }

            assignments.forEach { method ->
                method.hookMethod {
                    before { param ->
                        if (isAiWeblab(param.thisObject)) {
                            param.result = "C"
                        }
                    }
                }
            }

            triggers.forEach { method ->
                method.hookMethod {
                    after { param ->
                        val real = param.result ?: return@after
                        if (!isAiWeblab(param.thisObject)) return@after
                        val iface = resultInterface ?: return@after
                        if (!iface.isInstance(real)) return@after
                        param.result = Proxy.newProxyInstance(
                            real.javaClass.classLoader,
                            arrayOf(iface),
                        ) { _, m, args ->
                            if (m.name == "getTreatment" && m.parameterTypes.isEmpty()) {
                                "C"
                            } else {
                                try {
                                    if (args == null) m.invoke(real) else m.invoke(real, *args)
                                } catch (e: InvocationTargetException) {
                                    throw e.targetException
                                }
                            }
                        }
                    }
                }
            }
        }
    ) landed++

    check(landed > 0) { "No Amazon Disable AI hook resolved" }
}

internal object AmazonSponsoredFilter {
    private val selectors = listOf(
        ".s-result-item.AdHolder",
        ".s-result-item:has(.puis-sponsored-label-text)",
        ".s-result-item:has([data-component-type=\"sp-sponsored-result\"])",
        ".s-result-item:has(.sbv-ad-content-container)",
        ".s-result-item:has([data-ad-feedback])",
        ".sbv-video-single-product",
        "#sponsoredProducts_feature_div",
        "#sponsoredProducts2_feature_div",
        "[id^=\"sp_detail\"]",
        ".sponsored-products-detail-mobile",
        "[cel_widget_id*=\"sp_atf\"]",
        "[cel_widget_id*=\"sp_btf\"]",
        "[cel_widget_id*=\"adplacements\"]",
        "[class*=\"mosaic-container\"][class*=\"widgetContainer\"]:has([class*=\"sponsored-disclosure\"])",
        ".a-carousel-card:has(.p13n-sc-sponsored-label)",
        ".a-carousel-card:has([data-ad-placement-metadata])",
        "[data-ad-id]",
        ".amzn-safe-frame-container",
        "[id^=\"ape_\"]",
    ).joinToString(",")

    private val script: String = run {
        val escaped = "'" + selectors.replace("\\", "\\\\").replace("'", "\\'") + "'"
        """
        (function () {
          if (document.getElementById('fa-hide-sponsored')) { return; }
          var sel = $escaped;
          var style = document.createElement('style');
          style.id = 'fa-hide-sponsored';
          style.textContent = sel + '{display:none !important}[data-fa-collapsed]{display:none !important}';
          (document.head || document.documentElement).appendChild(style);
          var SKIP = {SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, TEMPLATE: 1, LINK: 1, META: 1};
          function onlyAds(el) {
            for (var n = el.firstChild; n; n = n.nextSibling) {
              if (n.nodeType === 3 && n.nodeValue.trim()) { return false; }
            }
            for (var i = 0; i < el.children.length; i++) {
              var c = el.children[i];
              if (SKIP[c.tagName] || c.matches(sel) || c.hasAttribute('data-fa-collapsed')) { continue; }
              if (getComputedStyle(c).display === 'none') { continue; }
              if (c.children.length === 0) {
                var r = c.getBoundingClientRect();
                if ((r.width > 0 && r.height > 0) || c.textContent.trim()) { return false; }
                continue;
              }
              if (!onlyAds(c)) { return false; }
            }
            return true;
          }
          function collapse() {
            document.querySelectorAll(sel).forEach(function (ad) {
              if (ad.closest('[data-fa-collapsed]')) { return; }
              var box = null;
              for (var p = ad.parentElement; p && p !== document.body; p = p.parentElement) {
                if (p.getBoundingClientRect().height > 900 || !onlyAds(p)) { break; }
                box = p;
              }
              if (box) { box.setAttribute('data-fa-collapsed', ''); }
            });
          }
          var timer = 0;
          new MutationObserver(function () {
            if (!timer) { timer = setTimeout(function () { timer = 0; collapse(); }, 300); }
          }).observe(document.documentElement, {childList: true, subtree: true});
          collapse();
        })();
        """.trimIndent()
    }

    fun hide(webView: WebView?) {
        if (webView == null) return
        runCatching { webView.evaluateJavascript(script, null) }
    }
}

val AmazonPatches = arrayOf<Patch>(
    HideSponsoredListings,
    DisableAI,
)
