package io.github.nexalloy

import io.github.nexalloy.activity.ForkAlloyCatalogFilter
import io.github.nexalloy.activity.ForkAlloyCatalogSort
import io.github.nexalloy.activity.SearchableApp
import io.github.nexalloy.activity.SearchablePatch
import io.github.nexalloy.activity.matchingPatches
import io.github.nexalloy.activity.searchTerms
import io.github.nexalloy.activity.sortAndFilterApps
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CatalogSearchTest {
    @Test
    fun `Vietnamese search example finds the real Spotify playlist patch`() {
        val spotify = appPatchConfigurations.single { it.appName == "Spotify" }
        val results = matchingPatches(listOf(SearchableApp(spotify)), searchTerms("Spotify quảng cáo"))
        assertTrue(results.any { it.second.name == "Hide playlist ads" })
    }

    private fun patch(name: String, description: String = "") = Patch(name, description, false) {}

    private fun app(name: String, vararg patches: Patch) =
        AppPatchInfo(name, "test.search.${name.lowercase()}", { arrayOf(*patches) })

    @Test
    fun `short queries leave patch providers cold until the first real search`() {
        var loads = 0
        val app = AppPatchInfo("Cold", "test.search.cold", {
            loads++
            arrayOf(patch("Hide ads"))
        })
        val entries = listOf(SearchableApp(app))
        for (query in listOf("", " ", "a", "a a")) {
            assertTrue(matchingPatches(entries, searchTerms(query)).isEmpty())
        }
        assertEquals(0, loads)
        assertEquals(1, matchingPatches(entries, searchTerms("ad")).size)
        assertEquals(1, matchingPatches(entries, searchTerms("cold ads")).size)
        assertEquals(1, loads)
    }

    @Test
    fun `normalize Vietnamese and accept terms across name and description`() {
        val item = SearchablePatch(patch("Ẩn đề xuất", "Hide sponsored ads"))
        for (query in listOf("đề xuất", "  DE   xuat ", "ads ẩn", "quảng cáo", "quang cao")) {
            assertTrue(item.matches(searchTerms(query)), query)
        }
        assertFalse(item.matches(searchTerms("ẩn video")))
        assertTrue(searchTerms("  ").isEmpty())
    }

    @Test
    fun `Vietnamese aliases match whole English words`() {
        val item = SearchablePatch(patch("Download photos", "Open links"))
        assertTrue(item.matches(searchTerms("tải xuống hình ảnh liên kết")))
        assertFalse(item.matches(searchTerms("quảng cáo")))
        assertTrue(SearchablePatch(patch("Tracking notifications and subtitles"))
            .matches(searchTerms("theo dõi thông báo phụ đề")))
    }

    @Test
    fun `combine app or package and patch in either order without listing unrelated patches`() {
        val ads = patch("Hide ads")
        val entry = SearchableApp(app("Player", ads, patch("Audio"), patch("<internal ads"), patch("", "ads")))
        val catalog = listOf(entry)
        assertTrue(entry.matches(searchTerms("PLAYER")))
        assertTrue(matchingPatches(catalog, searchTerms("Player")).isEmpty())
        for (query in listOf("player quảng cáo", "ads test.search.player", "ads player hide")) {
            assertEquals(listOf(entry.app to ads), matchingPatches(catalog, searchTerms(query)))
        }
        assertTrue(matchingPatches(catalog, searchTerms("a")).isEmpty())
        assertTrue(matchingPatches(catalog, emptyList()).isEmpty())
    }

    @Test
    fun `respect installed filter and sort order without truncating results`() {
        val beta = app("Beta", patch("Hide ads"))
        val alpha = app("Alpha", *Array(35) { patch("Hide ads $it") })
        fun results(filter: ForkAlloyCatalogFilter): List<AppPatchInfo> {
            val apps = sortAndFilterApps(
                listOf(beta, alpha), mapOf(beta.packageName to "1"),
                ForkAlloyCatalogSort.Alphabetical, filter,
            )
            return matchingPatches(apps.map(::SearchableApp), searchTerms("ads")).map { it.first }
        }
        assertEquals(listOf(beta), results(ForkAlloyCatalogFilter.Installed))
        assertEquals(List(35) { alpha }, results(ForkAlloyCatalogFilter.Uninstalled))
        assertEquals(List(35) { alpha } + beta, results(ForkAlloyCatalogFilter.All))
    }
}
