package io.github.nexalloy

import io.github.nexalloy.activity.ForkAlloyConfigBackup
import io.github.nexalloy.activity.ForkAlloyUiPreferences
import io.github.nexalloy.activity.PackageCache
import io.github.nexalloy.activity.PreferenceStoreAdapter
import io.github.nexalloy.activity.XposedPreferenceStoreAdapter
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ManagerReliabilityTest {
    private class Store : PreferenceStoreAdapter {
        val data = mutableMapOf<String, Map<String, Any?>>(
            "prefs" to mapOf("theme" to "old"),
            "first" to mapOf("a" to true),
            "last" to mapOf("b" to false),
        )
        val writes = mutableListOf<String>()
        var failOnce = false
        override fun readAll(storeName: String) = data.getValue(storeName)
        override fun replaceAll(storeName: String, values: Map<String, Any?>) {
            writes.add(storeName)
            data[storeName] = values
            if (failOnce && storeName == "last") {
                failOnce = false
                error("Simulated commit failure")
            }
        }
    }

    private fun restore(store: Store, last: String) = ForkAlloyConfigBackup.importJson(
        """{"schema":1,"managerPrefs":{"theme":"new"},"appPatches":{"first":{"a":false},"last":{"b":$last}}}""",
        store, setOf("first", "last"), ForkAlloyUiPreferences(),
    )

    @Test
    fun `invalid final preference causes no writes`() {
        val store = Store()
        for (value in listOf(
            """{"t":"b","v":"oops"}""", """{"t":"ss","v":[1]}""",
            """{"t":"i","v":2147483648}""", """{"t":"unknown","v":true}""", "null",
        )) {
            assertThrows(IllegalArgumentException::class.java) { restore(store, value) }
        }
        assertTrue(store.writes.isEmpty())
    }

    @Test
    fun `restore rolls back partially committed stores in reverse order`() {
        val store = Store()
        val before = store.data.toMap()
        store.failOnce = true
        assertThrows(IllegalStateException::class.java) { restore(store, "true") }
        assertEquals(before, store.data)
        assertEquals(listOf("prefs", "first", "last", "last", "first", "prefs"), store.writes)
    }

    @Test
    fun `unavailable service cannot report a successful remote backup`() {
        val adapter = XposedPreferenceStoreAdapter(null)
        assertThrows(IllegalStateException::class.java) { adapter.readAll("prefs") }
        assertThrows(IllegalStateException::class.java) { adapter.replaceAll("prefs", emptyMap()) }
    }

    @Test
    fun `backup reader enforces its limit across chunks`() {
        val content = "a".repeat(ForkAlloyConfigBackup.MAX_BACKUP_CHARS)
        assertEquals(content, ForkAlloyConfigBackup.readBackup(content.reader()))
        assertThrows(IllegalArgumentException::class.java) {
            ForkAlloyConfigBackup.readBackup((content + "x").reader())
        }
    }

    @Test
    fun `cache shares a single lookup between prefetch and visible rows`() {
        val cache = PackageCache<String>()
        val count = AtomicInteger()
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(4)
        try {
            val results = List(8) {
                pool.submit<String?> {
                    start.await()
                    cache.load("app") { count.incrementAndGet(); "icon" }
                }
            }
            start.countDown()
            results.forEach { assertEquals("icon", it.get(5, TimeUnit.SECONDS)) }
            assertEquals(1, count.get())
            assertEquals("icon", cache.peek("app"))
            assertNull(cache.load("uninstalled") { null })
            assertNull(cache.load("uninstalled") { error("Duplicate miss") })
        } finally {
            pool.shutdownNow()
        }
    }
}
