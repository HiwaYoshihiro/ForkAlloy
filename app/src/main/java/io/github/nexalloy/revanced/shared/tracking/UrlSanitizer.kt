package io.github.nexalloy.revanced.shared.tracking

import java.net.URLDecoder
import java.util.Locale

/**
 * Pure-JVM URL tracking-query sanitizer that removes only matching query parameters while preserving
 * unrelated parameters, query separator `?`, URL encoding, and fragment `#...`.
 */
internal object UrlSanitizer {
    private val urlInText = Regex("https?://[^\\s]+")

    fun cleanText(
        text: String,
        hostContains: String,
        trackingKeys: Set<String>,
    ): String = urlInText.replace(text) { match ->
        val candidate = match.value
        if (candidate.contains(hostContains, ignoreCase = true)) {
            stripQueryParams(candidate, trackingKeys)
        } else {
            candidate
        }
    }

    fun stripQueryParams(
        url: String,
        trackingKeys: Set<String>,
    ): String = runCatching {
        val colon = url.indexOf(':')
        if (colon <= 0) return url
        val scheme = url.substring(0, colon).lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return url

        val fragment = url.indexOf('#')
        val end = if (fragment < 0) url.length else fragment
        val query = url.indexOf('?')
        if (query < 0 || query >= end) return url

        val rawQuery = url.substring(query + 1, end)
        if (rawQuery.isEmpty()) return url

        var removed = false
        val kept = rawQuery.split('&').filter { pair ->
            if (pair.isEmpty()) return@filter false
            val rawKey = pair.substringBefore('=')
            val decodedKey = if ('%' in rawKey) {
                runCatching { URLDecoder.decode(rawKey.replace("+", "%2B"), "UTF-8") }.getOrDefault(rawKey)
            } else {
                rawKey
            }
            val shouldStrip = decodedKey.lowercase(Locale.ROOT) in trackingKeys
            if (shouldStrip) removed = true
            !shouldStrip
        }
        if (!removed) return url
        val rest = kept.joinToString("&")
        url.substring(0, if (rest.isEmpty()) query else query + 1) + rest + url.substring(end)
    }.getOrDefault(url)
}
