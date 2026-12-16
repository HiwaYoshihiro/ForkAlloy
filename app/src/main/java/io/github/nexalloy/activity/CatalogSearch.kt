package io.github.nexalloy.activity

import io.github.nexalloy.AppPatchInfo
import io.github.nexalloy.Patch
import io.github.nexalloy.appPatchConfigurations
import java.text.Normalizer

private val marks = Regex("\\p{M}+")
private val spaces = Regex("\\s+")

private fun normalizeSearch(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(marks, "").replace('đ', 'd')

internal fun searchTerms(query: String): List<String> =
    normalizeSearch(query).split(spaces).filter(String::isNotEmpty).distinct()

// Patch metadata is predominantly English. Match whole words so "ad" in "download"
// does not add the Vietnamese advertising keywords.
private val vietnameseKeywords = listOf(
    Regex("\\b(?:ads?|adverts?|advertisements?|advertising)\\b") to "quang cao",
    Regex("\\bdownload(?:s|ing|er)?\\b") to "tai xuong",
    Regex("\\b(?:tracking|trackers?)\\b") to "theo doi",
    Regex("\\b(?:photos?|images?)\\b") to "hinh anh",
    Regex("\\bnotifications?\\b") to "thong bao",
    Regex("\\b(?:subtitles?|captions?)\\b") to "phu de",
    Regex("\\b(?:links?|urls?)\\b") to "lien ket",
)

internal class SearchablePatch(val patch: Patch) {
    private val text = buildString {
        val metadata = "${normalizeSearch(patch.name)}\n${normalizeSearch(patch.description)}"
        append(metadata)
        for ((pattern, keywords) in vietnameseKeywords) {
            if (pattern.containsMatchIn(metadata)) append(' ').append(keywords)
        }
    }

    fun matches(terms: List<String>) = terms.all(text::contains)
}

// The registry is fixed for the lifetime of the settings process.
internal val catalogSearchIndex by lazy { appPatchConfigurations.associateWith(::SearchableApp) }

internal class SearchableApp(val app: AppPatchInfo) {
    private val text = normalizeSearch("${app.appName}\n${app.packageName}")
    val patches by lazy { visiblePatches(app).map(::SearchablePatch) }

    fun matches(terms: List<String>) = terms.all(text::contains)

    fun patchTerms(terms: List<String>): List<String> {
        // An app name alone should not expand into every patch in the app.
        val remaining = terms.filterNot(text::contains)
        return remaining.ifEmpty { terms }
    }
}

internal fun shouldSearchPatches(terms: List<String>): Boolean =
    terms.size > 1 || (terms.singleOrNull()?.length ?: 0) >= 2

internal fun matchingPatches(
    apps: List<SearchableApp>,
    terms: List<String>,
): List<Pair<AppPatchInfo, Patch>> {
    if (!shouldSearchPatches(terms)) return emptyList()
    return buildList {
        for (entry in apps) {
            val required = entry.patchTerms(terms)
            for (match in entry.patches) {
                if (match.matches(required)) add(entry.app to match.patch)
            }
        }
    }
}
