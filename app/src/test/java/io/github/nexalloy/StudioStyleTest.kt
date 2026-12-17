package io.github.nexalloy

import io.github.nexalloy.activity.StudioStyle
import io.github.nexalloy.activity.readableTint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.nexalloy.activity.settlePage
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StudioStyleTest {
    @Test fun duskRemainsReadableAfterThemeSwitch() {
        val blue = Color(0xFF173461)
        assertEquals(blue, blue.readableTint(true))
        assertTrue(blue.readableTint(false).luminance() > .55f)
        assertTrue(Color.White.readableTint(true).luminance() < .21f)
    }

    @Test fun defaultsLoad() {
        val style = StudioStyle.parse(StudioStyle.EXAMPLE)
        assertEquals(.62f, style.surfaces["card"]?.opacity)
        assertTrue(style.widgets.isEmpty())
    }

    @Test fun pageAndShortcut() {
        val style = StudioStyle.parse("""{
            "version":1, "accent":"#aaccee",
            "surfaces":{"app:com.example":{"image":"hero","radius":20}},
            "widgets":[{"title":"Open","action":"apps"}]
        }""")
        assertEquals(0xffaaccee.toInt(), style.accent)
        assertEquals("hero", style.surfaces["app:com.example"]?.image)
        assertEquals("apps", style.widgets.single().action)
    }

    @Test fun rejectsInvalidThemes() {
        for (extra in listOf(
            """"diffusion":-1""", """"volume":1.2""", """"accent":"#qqqqqq"""",
            """"surfaces":{"card":{"image":"file:///private"}}""",
            """"widgets":[{"title":"x","action":"unknown"}]""",
            """"widgets":[${List(13) { """{"title":"x"}""" }.joinToString()}]""",
            """"loop":"yes"""", """"extra":null""",
        )) assertThrows(Exception::class.java) { StudioStyle.parse("""{"version":1,$extra}""") }
        assertThrows(Exception::class.java) { StudioStyle.parse(" ".repeat(StudioStyle.LIMIT + 1)) }
    }

    @Test fun pagerClampsVelocityAndEdges() {
        assertEquals(1, settlePage(.23f, 500f, 400f, 3))
        assertEquals(0, settlePage(.23f, 300f, 400f, 3))
        assertEquals(1, settlePage(1.8f, -500f, 400f, 3))
        assertEquals(2, settlePage(2f, 500f, 400f, 3))
        assertEquals(0, settlePage(0f, -500f, 400f, 3))
    }
}
