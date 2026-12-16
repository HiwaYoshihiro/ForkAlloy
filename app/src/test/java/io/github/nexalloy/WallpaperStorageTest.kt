package io.github.nexalloy

import io.github.nexalloy.activity.replaceWallpaper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException

class WallpaperStorageTest {
    @Test
    fun `a replacement becomes visible only after encoding finishes`(@TempDir dir: File) {
        val target = dir.resolve("photos/wallpaper.webp")
        replaceWallpaper(target) {
            it.write("old".toByteArray())
            assertFalse(target.exists())
            true
        }
        replaceWallpaper(target) {
            it.write("new".toByteArray())
            assertEquals("old", target.readText())
            true
        }
        assertEquals("new", target.readText())
        assertEquals(listOf(target), target.parentFile!!.listFiles()!!.toList())
    }

    @Test
    fun `failed or empty encodes preserve the previous wallpaper and remove staging files`(@TempDir dir: File) {
        val target = dir.resolve("wallpaper.webp").apply { writeText("old") }
        assertThrows(IOException::class.java) {
            replaceWallpaper(target) {
                it.write(1)
                throw IOException("Interrupted write")
            }
        }
        assertThrows(IllegalStateException::class.java) {
            replaceWallpaper(target) {
                it.write(1)
                false
            }
        }
        assertThrows(IllegalStateException::class.java) { replaceWallpaper(target) { true } }
        assertEquals("old", target.readText())
        assertEquals(listOf(target), dir.listFiles()!!.toList())
    }
}
