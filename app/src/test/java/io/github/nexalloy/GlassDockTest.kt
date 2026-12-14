package io.github.nexalloy

import io.github.nexalloy.activity.SEARCH_ACTION
import io.github.nexalloy.activity.dispatchNavigation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GlassDockTest {
    @Test
    fun `only valid page keys reach the pager`() {
        val pages = mutableListOf<Int>()
        for (key in -1..2) dispatchNavigation(key, { pages.add(it) }, { error("Unexpected search") })
        assertEquals(listOf(0, 1, 2), pages)
    }

    @Test
    fun `search is an action and never an invalid fourth page`() {
        var requests = 0
        dispatchNavigation(SEARCH_ACTION, { error("Unexpected page") }, { requests++ })
        assertEquals(1, requests)
    }
}
