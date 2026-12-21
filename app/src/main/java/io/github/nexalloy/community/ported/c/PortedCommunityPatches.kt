package io.github.nexalloy.community.ported.c

import android.app.Activity
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.nexalloy.Patch
import io.github.nexalloy.hookMethod
import io.github.nexalloy.morphe.findMethodListDirect
import io.github.nexalloy.patch
import java.lang.reflect.Modifier

private const val WHATSAPP = "com.whatsapp"
private const val WEIBO = "com.sina.weibo"
private const val SHOPEE = "com.shopee.vn"
private const val AUTO_CLICKER = "com.truedevelopersstudio.automatictap.autoclicker"
private const val STEAM = "com.valvesoftware.android.steam.community"
private const val TWITCH = "tv.twitch.android.app"

private fun methodsByString(value: String) = findMethodListDirect {
    findMethod { matcher { usingEqStrings(value) } }.distinctBy { it.descriptor }
}

private fun methodsIn(className: String, methodName: String, returnType: String, parameterCount: Int) =
    findMethodListDirect {
        findMethod {
            matcher {
                declaredClass = className
                name = methodName
                this.returnType = returnType
                paramCount = parameterCount
            }
        }.filter { !Modifier.isAbstract(it.modifiers) }
    }

private val weiboFeedAdMethods = findMethodListDirect {
    findMethod {
        matcher {
            declaredClass = "com.sina.weibo.feedv2.flow.services.adresort.ADResortFlowService"
            returnType = "void"
            name = "a"
            paramCount = 1
        }
    }.filter { !Modifier.isAbstract(it.modifiers) }
}

private val weiboSearchAdMethods = findMethodListDirect {
    findMethod {
        matcher {
            declaredClass = "com.sina.weibo.page.SearchResultActivity\$4"
            returnType = "void"
            paramTypes("com.sina.weibo.models.SearchAdParentBean")
        }
    } + findMethod {
        matcher {
            declaredClass = "com.sina.weibo.page.SearchResultActivity"
            returnType = "void"
            paramTypes("com.sina.weibo.models.SearchAdBean")
        }
    }
}

private val weiboSplashMethods = findMethodListDirect {
    listOf(
        "com.sina.weibo.mobileads.view.FlashAdActivity",
        "com.sina.weibo.mobileads.view.FlashAdAlphaActivity",
    ).flatMap { owner ->
        findMethod {
            matcher {
                declaredClass = owner
                name = "onCreate"
                paramTypes("android.os.Bundle")
                returnType = "void"
            }
        }
    }
}

private val weiboSupergroupMethods = findMethodListDirect {
    findMethod {
        matcher {
            declaredClass = "com.sina.weibo.supergroup.i.c"
            returnType = "boolean"
            paramCount = 0
        }
    }.filter { !Modifier.isAbstract(it.modifiers) }
}

private val hideWeiboFeedAds = patch(
    name = "Hide feed ads",
    description = "Stops Weibo's feed ad ordering service from inserting ad items.",
    use = false,
) {
    val targets = ::weiboFeedAdMethods.dexMethodList
    check(targets.isNotEmpty()) { "Weibo feed ad service changed" }
    targets.forEach { it.hookMethod { before { it.result = null } } }
}

private val hideWeiboSearchAds = patch(
    name = "Hide search ads",
    description = "Skips Weibo search result and video ad callbacks.",
    use = false,
) {
    val targets = ::weiboSearchAdMethods.dexMethodList
    check(targets.isNotEmpty()) { "Weibo search ad callbacks changed" }
    targets.forEach { it.hookMethod { before { it.result = null } } }
}

private val hideWeiboSplashAds = patch(
    name = "Hide splash ads",
    description = "Closes the two known Weibo flash ad activities as soon as they start.",
    use = false,
) {
    val targets = ::weiboSplashMethods.dexMethodList
    check(targets.isNotEmpty()) { "Weibo flash ad activities changed" }
    targets.forEach { target ->
        target.hookMethod {
            after { param ->
                (param.thisObject as? Activity)?.finish()
            }
        }
    }
}

private val hideWeiboSupergroup = patch(
    name = "Hide supergroup",
    description = "Hides the Weibo supergroup feed item.",
    use = false,
) {
    val targets = ::weiboSupergroupMethods.dexMethodList
    check(targets.isNotEmpty()) { "Weibo supergroup predicate changed" }
    targets.single().hookMethod { before { it.result = false } }
}

private val waTypingMethods = findMethodListDirect {
    methodsByString("HandleMeComposing/sendComposing; toJid=")().filter {
        it.returnTypeName == "void" && !it.isConstructor && !Modifier.isAbstract(it.modifiers)
    }
}

private val hideWhatsAppTyping = patch("Hide Typing", "Skip the composing status sender.", use = false) {
    ::waTypingMethods.dexMethodList.single().hookMethod { before { it.result = null } }
}

private val shopeeUpdateResolver = methodsIn(
    "com.shopee.inappupdate.a",
    "a",
    "com.shopee.inappupdate.store.model.UpdateType",
    2,
)

private val shopeeLegacyUpdateGate = methodsIn(
    "com.shopee.app.commonbiz.baseutils.inappupdate.internal.a",
    "c",
    "boolean",
    0,
)

private val disableShopeeUpdatePrompt = patch(
    name = "Disable app update prompt",
    description = "Returns SKIP from the known in-app update resolver and false from its legacy update gate.",
    use = false,
) {
    val resolvers = ::shopeeUpdateResolver.dexMethodList
    val legacy = ::shopeeLegacyUpdateGate.dexMethodList
    check(resolvers.isNotEmpty() || legacy.isNotEmpty()) { "Shopee update checks changed" }
    val updateType = runCatching {
        classLoader.loadClass("com.shopee.inappupdate.store.model.UpdateType").enumConstants
            ?.firstOrNull { (it as? Enum<*>)?.name == "SKIP" }
    }.getOrNull()
    resolvers.forEach { target ->
        target.hookMethod {
            before { param -> if (updateType != null) param.result = updateType }
        }
    }
    legacy.forEach { target -> target.hookMethod { before { it.result = false } } }
}

private val disableShopeeAnalytics = patch(
    name = "Disable analytics / telemetry",
    description = "Disables explicit Firebase Analytics, Crashlytics and AppsFlyer collection methods found in Shopee.",
    use = false,
) {
    val targets = buildList {
        for (className in listOf(
            "com.google.firebase.analytics.FirebaseAnalytics",
            "com.google.firebase.crashlytics.FirebaseCrashlytics",
        )) {
            runCatching { classLoader.loadClass(className) }.getOrNull()?.declaredMethods?.forEach { method ->
                if (Modifier.isPublic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
                    (method.name == "logEvent" || method.name == "recordException" || method.name == "log" ||
                        method.name == "setAnalyticsCollectionEnabled" || method.name == "setCrashlyticsCollectionEnabled")
                ) add(method)
            }
        }
        ::appsFlyerMethods.dexMethodList.forEach { add(it.toMethod()) }
    }.distinctBy { it.declaringClass.name + it.name + it.parameterTypes.contentToString() }
    check(targets.isNotEmpty()) { "No Shopee analytics SDK methods found" }
    targets.forEach { method ->
        method.hookMethod {
            before { param ->
                when {
                    method.returnType == java.lang.Boolean.TYPE -> param.result = false
                    method.name == "isEnabled" -> param.result = false
                    else -> param.result = null
                }
            }
        }
    }
}

private val appsFlyerMethods = findMethodListDirect {
    findMethod {
        matcher {
            declaredClass { superClass = "com.appsflyer.AppsFlyerLib" }
            name = "logEvent"
            returnType = "void"
            paramCount = 3
        }
    }.filter { !Modifier.isAbstract(it.modifiers) }
}

private val disableAutoClickerAdsAndTracking = patch(
    name = "Disable ads and tracking",
    description = "Disables explicit Firebase Analytics and Crashlytics collection hooks in Auto Clicker.",
    use = false,
) {
    val targets = buildList {
        for (className in listOf(
            "com.google.firebase.analytics.FirebaseAnalytics",
            "com.google.firebase.crashlytics.FirebaseCrashlytics",
        )) {
            runCatching { classLoader.loadClass(className) }.getOrNull()?.declaredMethods?.forEach { method ->
                if (method.name in setOf("logEvent", "recordException", "log", "setAnalyticsCollectionEnabled",
                        "setCrashlyticsCollectionEnabled") && Modifier.isPublic(method.modifiers)
                ) add(method)
            }
        }
    }.distinctBy { it.declaringClass.name + it.name + it.parameterTypes.contentToString() }
    check(targets.isNotEmpty()) { "No analytics SDK methods found" }
    targets.forEach { method ->
        method.hookMethod {
            before { param ->
                if (method.returnType == java.lang.Boolean.TYPE) param.result = false else param.result = null
            }
        }
    }
}

private val disableTwitchCrashReporting = patch(
    name = "Disable Bugsnag / crash reporting",
    description = "Prevents Sentry and Crashlytics initialization and blocks manual crash report calls.",
    use = false,
) {
    val sentry = runCatching { classLoader.loadClass("io.sentry.Sentry") }.getOrNull()
    var hooked = 0
    sentry?.declaredMethods?.filter {
        Modifier.isStatic(it.modifiers) && (
            (it.name == "init" && it.returnType == Void.TYPE) ||
                (it.name == "isEnabled" && it.returnType == java.lang.Boolean.TYPE)
            )
    }?.forEach { method ->
        method.hookMethod {
            before { param ->
                if (method.name == "isEnabled") param.result = false else param.result = null
            }
        }
        hooked++
    }

    val crashlytics = runCatching {
        classLoader.loadClass("com.google.firebase.crashlytics.FirebaseCrashlytics")
    }.getOrNull()
    crashlytics?.declaredMethods?.filter {
        Modifier.isPublic(it.modifiers) && it.returnType == Void.TYPE &&
            it.name in setOf("recordException", "log", "sendUnsentReports")
    }?.forEach { method ->
        method.hookMethod { before { it.result = null } }
        hooked++
    }
    check(hooked > 0) { "No Twitch crash reporting SDK methods found" }
}

// Dabrogost/Twitch-Proxy-Patches DisableComscorePatch. Comscore's SDK is bundled
// under its original package names, so its public reporting surface is stable.
private val disableTwitchComscore = patch(
    name = "Disable Comscore measurement",
    description = "Stops Twitch's Comscore audience and streaming analytics SDK from reporting playback events.",
    use = false,
) {
    val analyticsNames = setOf(
        "start", "notifyEnterForeground", "notifyExitForeground", "notifyUxActive", "notifyUxInactive",
        "notifyViewEvent", "notifyHiddenEvent", "notifyDistributedContentViewEvent", "flushOfflineCache",
    )
    val streamingNames = setOf(
        "createPlaybackSession", "loopPlaybackSession", "setMetadata", "startFromDvrWindowOffset",
        "startFromPosition",
    )
    fun concreteMethods(className: String, predicate: (java.lang.reflect.Method) -> Boolean) =
        classLoader.loadClass(className).declaredMethods.filter {
            !Modifier.isAbstract(it.modifiers) && !Modifier.isNative(it.modifiers) && predicate(it)
        }

    var hooked = 0
    concreteMethods("com.comscore.Analytics") {
        it.returnType == Void.TYPE && it.name in analyticsNames
    }.forEach { method ->
        method.hookMethod { before { it.result = null } }
        hooked++
    }
    concreteMethods("com.comscore.Configuration") {
        it.name == "isEnabled" && it.parameterCount == 0 && it.returnType == Boolean::class.javaPrimitiveType
    }.forEach { method ->
        method.hookMethod { before { it.result = false } }
        hooked++
    }
    concreteMethods("com.comscore.streaming.StreamingAnalytics") {
        it.returnType == Void.TYPE && (it.name in streamingNames || it.name.startsWith("notify"))
    }.forEach { method ->
        method.hookMethod { before { it.result = null } }
        hooked++
    }
    check(hooked > 0) { "No Twitch Comscore SDK methods found" }
}

// Store page behaviors adapted from JoFSlash/morphe-patches, extensions/steam.
private fun steamPage(name: String, description: String, code: String) = patch(name, description, use = false) {
    val installed = java.util.concurrent.ConcurrentHashMap.newKeySet<java.lang.reflect.Method>()
    WebView::class.java.getDeclaredMethod("setWebViewClient", WebViewClient::class.java).hookMethod {
        before { registration ->
            val client = registration.args.firstOrNull() as? WebViewClient ?: return@before
            val callback = client.javaClass.getMethod("onPageFinished", WebView::class.java, String::class.java)
            if (installed.add(callback)) callback.hookMethod {
                after { event ->
                    val web = event.args.firstOrNull() as? WebView ?: return@after
                    if (web.context.packageName != STEAM) return@after
                    val url = web.url ?: return@after
                    if (!url.startsWith("https://store.steampowered.com/")) return@after
                    web.evaluateJavascript(
                        "(function(){if(location.origin!=='https://store.steampowered.com')return;$code})();",
                        null,
                    )
                }
            }
        }
    }
}

private fun steamStyle(name: String, description: String, id: String, css: String) =
    steamPage(name, description, """
        if(document.getElementById('fa-$id'))return;
        const style=document.createElement('style');
        style.id='fa-$id';style.textContent='$css';document.head.appendChild(style);
    """.trimIndent())

private val steamPatches = arrayOf(
    steamStyle("Black theme", "Use black backgrounds on Steam Store pages.", "dark",
        "html,body,.page_content_ctn,.home_page_body_ctn,.game_page_background,.home_page_content,.responsive_page_template_content{background:#000!important}"),
    steamStyle("Hide owned games", "Hide games marked as owned or ignored on store listings.", "owned",
        ".ds_owned,.ds_ignored{display:none!important}"),
    steamStyle("Hide recommendations", "Hide store recommendations, curator panels and suggested franchises.", "suggestions",
        "#module_recommender,#recommended_block,.steam_curators_block,#module_community_recommendations,#franchise_block,.recommended_creators_ctn{display:none!important}"),
    steamPage("Stop autoplay", "Pause automatic video previews on store pages until you interact.", """
        if(window.__faManual)return;
        window.__faManual=true;
        let last=-Infinity;
        function stop(v){if(v.tagName==='VIDEO'&&performance.now()-last>3000){v.autoplay=false;v.pause();}}
        document.addEventListener('pointerdown',e=>{if(e.isTrusted)last=performance.now()},true);
        document.addEventListener('play',e=>stop(e.target),true);
        document.querySelectorAll('video[autoplay]').forEach(stop);
    """.trimIndent()),
)

private val weiboPatches = arrayOf(
    hideWeiboFeedAds,
    hideWeiboSearchAds,
    hideWeiboSplashAds,
    hideWeiboSupergroup,
)

private val whatsappPatches = arrayOf(hideWhatsAppTyping)
private val shopeePatches = arrayOf(disableShopeeAnalytics, disableShopeeUpdatePrompt)
private val twitchPatches = arrayOf(disableTwitchCrashReporting, disableTwitchComscore)
private val autoClickerPatches = arrayOf(disableAutoClickerAdsAndTracking)

internal fun groupCPatches(packageName: String): Array<Patch> = when (packageName) {
    WEIBO -> weiboPatches
    WHATSAPP -> whatsappPatches
    SHOPEE -> shopeePatches
    TWITCH -> twitchPatches
    AUTO_CLICKER -> autoClickerPatches
    STEAM -> steamPatches
    else -> emptyArray()
}
