package io.github.nexalloy.morphe.twitter.link.unshorten

import de.robv.android.xposed.XC_MethodHook.MethodHookParam
import io.github.nexalloy.morphe.twitter.utils.Constants

internal const val MAX_EXPANSION_ENTRIES = 2048

private val expansions = object : LinkedHashMap<String, String>(256, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>): Boolean =
        size > MAX_EXPANSION_ENTRIES
}

private fun cacheKey(url: String): String =
    url.removePrefix("https://")
        .removePrefix("http://")
        .substringBefore('?')
        .substringBefore('#')
        .trimEnd('/')
        .lowercase()

private fun isShortLinkKey(key: String): Boolean =
    key == Constants.SHORT_LINK_HOST || key.startsWith("${Constants.SHORT_LINK_HOST}/")

internal fun isShortLink(url: String?): Boolean {
    if (url.isNullOrEmpty()) return false
    return isShortLinkKey(cacheKey(url))
}

internal fun rememberExpansion(shortUrl: String?, expanded: String?) {
    if (shortUrl.isNullOrEmpty() || expanded.isNullOrEmpty()) return
    if (shortUrl == expanded) return
    val key = cacheKey(shortUrl)
    if (!isShortLinkKey(key)) return
    synchronized(expansions) {
        expansions[key] = expanded
    }
}

internal fun expandShortLinkOrNull(url: String?): String? {
    if (url.isNullOrEmpty()) return null
    val key = cacheKey(url)
    return synchronized(expansions) { expansions[key] }
}

internal fun clearExpansionsForTest() {
    synchronized(expansions) { expansions.clear() }
}

internal fun expansionCacheSizeForTest(): Int =
    synchronized(expansions) { expansions.size }

internal fun withScheme(url: String): String =
    if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
        url
    } else {
        "https://$url"
    }

internal fun unshortenArgs(
    param: MethodHookParam,
    displayIdx: Int,
    expandedIdx: Int,
    urlIdx: Int,
) {
    val expanded = param.args.getOrNull(expandedIdx) as? String ?: return
    if (expanded.isEmpty()) return

    rememberExpansion(param.args.getOrNull(urlIdx) as? String, expanded)

    param.args[displayIdx] = expanded
    param.args[urlIdx] = expanded
}

internal fun unshortenArgAt(param: MethodHookParam, index: Int) {
    val raw = param.args.getOrNull(index) ?: return
    val url = when (raw) {
        is String -> raw
        is android.net.Uri -> raw.toString()
        else -> return
    }
    val key = cacheKey(url)
    if (!isShortLinkKey(key)) return

    val expanded = synchronized(expansions) { expansions[key] } ?: return
    val target = withScheme(expanded)
    if (target != url) {
        param.args[index] = if (raw is android.net.Uri) android.net.Uri.parse(target) else target
    }
}
