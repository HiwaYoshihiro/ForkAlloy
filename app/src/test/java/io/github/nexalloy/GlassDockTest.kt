package io.github.nexalloy

import io.github.nexalloy.activity.SEARCH_ACTION
import io.github.nexalloy.activity.dispatchNavigation
import io.github.nexalloy.activity.dockPosition
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GlassDockTest {
    @Test
    fun `scrubbing follows tab centers and mirrors in RTL`() {
        for (i in 0..2) {
            val center = 50f + 100f * i
            assertEquals(i.toFloat(), dockPosition(center, 400, false))
            assertEquals(i.toFloat(), dockPosition(400f - center, 400, true))
        }
        assertEquals(.5f, dockPosition(100f, 400, false))
    }

    @Test
    fun `drag beyond the tabs never selects search`() {
        assertEquals(2f, dockPosition(350f, 400, false))
        assertEquals(2f, dockPosition(-30f, 400, true))
        assertEquals(0f, dockPosition(-30f, 400, false))
    }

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
