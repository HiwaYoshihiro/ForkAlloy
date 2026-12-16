package io.github.nexalloy

import io.github.nexalloy.activity.SessionEdits
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SessionEditsTest {
    @Test
    fun `closing a reminder only dismisses that application until its next edit`() {
        val saved = SessionEdits().saved("zalo").saved("gmail")
        val closed = saved.dismiss("zalo")
        assertEquals(setOf("gmail"), closed.pending)
        assertEquals(saved.modified, closed.modified)
        assertEquals(saved, closed.saved("zalo"))
    }

    @Test
    fun `a new edit does not revive previously dismissed apps`() {
        val closed = SessionEdits().saved("zalo").saved("gmail").dismissAll()
        assertEquals(emptySet<String>(), closed.pending)
        assertEquals(setOf("zalo", "gmail"), closed.modified)
        assertEquals(setOf("gmail"), closed.saved("gmail").pending)
    }
}
