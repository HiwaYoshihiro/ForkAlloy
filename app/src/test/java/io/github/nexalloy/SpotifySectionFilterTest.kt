package io.github.nexalloy

import io.github.nexalloy.community.spotify.SpotifyAdSectionsFilter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SpotifySectionFilterTest {
    private data class Section(@JvmField val tag: Int)

    @Test
    fun removesOnlyAdCasesForTheCurrentPage() {
        val field = Section::class.java.getDeclaredField("tag").apply { isAccessible = true }
        val original = listOf(null, "other", Section(6), Section(20), Section(21), Section(4))
        val home = original.toMutableList()
        val browse = original.toMutableList()
        SpotifyAdSectionsFilter.removeByCase(home, field, home = true)
        SpotifyAdSectionsFilter.removeByCase(browse, field, home = false)
        assertEquals(listOf(null, "other", Section(6), Section(4)), home)
        assertEquals(listOf(null, "other", Section(20), Section(21), Section(4)), browse)
    }
}
