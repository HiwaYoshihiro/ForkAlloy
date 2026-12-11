package io.github.nexalloy.morphe.twitter.link.unshorten

import app.morphe.extension.shared.Logger
import io.github.nexalloy.hookMethod
import io.github.nexalloy.patch

private const val TAG = "[No shortened URL]"

val NoShortenedUrl = patch(
    name = "No shortened URL",
    description = "Gets rid of t.co short urls by showing the expanded URL instead.",
) {
    // X 12.46 renamed or dropped the model classes this patch used to read the display and
    // expanded addresses from. Every surface below now lands on its own, so a build that keeps
    // only some of them still gets those instead of losing the whole feature.
    val installed = ArrayList<String>()

    if (layer("twitter-unshorten:entity") {
            var hooked = 0
            for (constructor in UrlEntityToStringFingerprint.declaredClass.declaredConstructors) {
                val stringIndices = constructor.parameterTypes
                    .mapIndexedNotNull { index, type -> index.takeIf { type == String::class.java } }
                if (stringIndices.size != 3) continue

                val (displayIdx, expandedIdx, urlIdx) = stringIndices
                constructor.hookMethod {
                    before { param -> unshortenArgs(param, displayIdx, expandedIdx, urlIdx) }
                }
                hooked++
            }

            check(hooked > 0) { "No UrlEntity constructor with exactly 3 String parameters" }
        }) installed += "link entities"

    for ((label, fingerprint) in listOf(
        "external" to OpenExternalUrlFingerprint,
        "browser" to OpenExternalBrowserFingerprint,
        "in-app" to OpenUrlInAppFingerprint,
    )) {
        if (layer("twitter-unshorten:$label") {
                val method = fingerprint.method
                val urlIndex = method.parameterTypes.indexOfFirst {
                    it == String::class.java || it == android.net.Uri::class.java
                }
                check(urlIndex >= 0) { "${method.name} has no String or Uri parameter" }

                method.hookMethod {
                    before { param -> unshortenArgAt(param, urlIndex) }
                }
            }) installed += label
    }

    for ((label, fingerprint) in listOf(
        "post-detail" to LinkWithPostDetailArgsToStringFingerprint,
        "web-view" to WebViewArgsToStringFingerprint,
    )) {
        if (layer("twitter-unshorten:$label") {
                var hooked = 0
                for (constructor in fingerprint.declaredClass.declaredConstructors) {
                    val urlIndex = constructor.parameterTypes.indexOfFirst { it == String::class.java }
                    if (urlIndex < 0) continue

                    constructor.hookMethod {
                        before { param -> unshortenArgAt(param, urlIndex) }
                    }
                    hooked++
                }
                check(hooked > 0) { "$label has no String parameter" }
            }) installed += label
    }

    check(installed.isNotEmpty()) { "No shortened URL: X renamed every surface this patch hooks" }
    Logger.printInfo { "$TAG installed: ${installed.joinToString()}" }
}
