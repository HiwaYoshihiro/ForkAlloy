package io.github.nexalloy

import android.content.SharedPreferences
import io.github.nexalloy.revanced.instagram.download.UserUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PerformanceOptimizationTest {

    @Test
    fun `SharedPrefCache skips disk flush and native load on full cache hit`() {
        val prefs = InMemorySharedPreferences(
            mutableMapOf(
                "id" to "123-abc",
                "fp.one" to "Lcom/example/Foo;->bar()V",
                "fp.list" to "Lcom/example/A;->a()V|Lcom/example/B;->b()V",
            )
        )
        var misses = 0
        val cache = SharedPrefCache(prefs) { misses++ }

        assertEquals("123-abc", cache.getString("id", null))
        assertEquals("Lcom/example/Foo;->bar()V", cache.getString("fp.one", null))
        assertEquals(
            listOf("Lcom/example/A;->a()V", "Lcom/example/B;->b()V"),
            cache.getStringList("fp.list", null),
        )
        assertEquals(0, misses)
        assertFalse(cache.dirty)
        assertFalse(cache.saveCache())
        assertEquals(0, prefs.editCalls)
        assertEquals(0, prefs.applyCalls)
        assertEquals(0, prefs.commitCalls)
    }

    @Test
    fun `SharedPrefCache invokes onCacheMiss only on missing entries`() {
        val prefs = InMemorySharedPreferences(mutableMapOf("hit" to "ok"))
        var misses = 0
        val cache = SharedPrefCache(prefs) { misses++ }

        assertEquals("ok", cache.getString("hit", null))
        assertEquals(0, misses)

        assertNull(cache.getString("missing", null))
        assertEquals(1, misses)

        assertNull(cache.getStringList("missing_list", null))
        assertEquals(2, misses)
    }

    @Test
    fun `SharedPrefCache tracks dirty state accurately and persists via non-blocking apply`() {
        val prefs = InMemorySharedPreferences(mutableMapOf("k1" to "v1"))
        val cache = SharedPrefCache(prefs)

        // Writing identical value does not mark dirty.
        cache.putString("k1", "v1")
        assertFalse(cache.dirty)
        assertFalse(cache.saveCache())

        // Removing non-existent key does not mark dirty.
        cache.remove("nope")
        assertFalse(cache.dirty)

        // Updating and adding keys marks dirty and flushes once with apply().
        cache.putString("k2", "v2")
        cache.putStringList("k3", listOf("a", "b"))
        assertTrue(cache.dirty)
        assertTrue(cache.saveCache())
        assertFalse(cache.dirty)
        assertEquals(1, prefs.applyCalls)
        assertEquals(0, prefs.commitCalls)
        assertEquals("v1", prefs.getString("k1", null))
        assertEquals("v2", prefs.getString("k2", null))
        assertEquals("a|b", prefs.getString("k3", null))

        // Second saveCache() without further changes is a no-op.
        assertFalse(cache.saveCache())
        assertEquals(1, prefs.applyCalls)

        // Removing existing key marks dirty.
        cache.remove("k1")
        assertTrue(cache.dirty)
        assertTrue(cache.saveCache())
        assertFalse(prefs.contains("k1"))

        // Clearing non-empty cache marks dirty, empty clear does not.
        cache.clearAll()
        assertTrue(cache.dirty)
        assertTrue(cache.saveCache())
        cache.clearAll()
        assertFalse(cache.dirty)
    }

    @Test
    fun `UserUtils isValidUsername accepts valid handles and rejects invalid ones`() {
        assertTrue(UserUtils.isValidUsername("ab"))
        assertTrue(UserUtils.isValidUsername("fork_alloy.2026"))
        assertTrue(UserUtils.isValidUsername("a".repeat(30)))

        assertFalse(UserUtils.isValidUsername(null))
        assertFalse(UserUtils.isValidUsername(""))
        assertFalse(UserUtils.isValidUsername("a"))
        assertFalse(UserUtils.isValidUsername("a".repeat(31)))
        assertFalse(UserUtils.isValidUsername("ForkAlloy"))
        assertFalse(UserUtils.isValidUsername("fork-alloy"))
        assertFalse(UserUtils.isValidUsername("fork alloy"))
    }
}

private class InMemorySharedPreferences(
    initial: MutableMap<String, Any?> = mutableMapOf(),
) : SharedPreferences {
    private val store = initial.toMutableMap()
    var editCalls = 0
    var applyCalls = 0
    var commitCalls = 0

    override fun getAll(): MutableMap<String, *> = store.toMutableMap()

    override fun getString(key: String?, defValue: String?): String? =
        (store[key] as? String) ?: defValue

    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        @Suppress("UNCHECKED_CAST")
        (store[key] as? MutableSet<String>) ?: defValues

    override fun getInt(key: String?, defValue: Int): Int = (store[key] as? Int) ?: defValue

    override fun getLong(key: String?, defValue: Long): Long = (store[key] as? Long) ?: defValue

    override fun getFloat(key: String?, defValue: Float): Float = (store[key] as? Float) ?: defValue

    override fun getBoolean(key: String?, defValue: Boolean): Boolean =
        (store[key] as? Boolean) ?: defValue

    override fun contains(key: String?): Boolean = store.containsKey(key)

    override fun edit(): SharedPreferences.Editor {
        editCalls++
        return object : SharedPreferences.Editor {
            private var cleared = false
            private val updates = mutableMapOf<String, Any?>()

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) updates[key] = value
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) updates[key] = values?.toMutableSet()
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) updates[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) updates[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) updates[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) updates[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) updates[key] = null
            }

            override fun clear(): SharedPreferences.Editor = apply {
                cleared = true
                updates.clear()
            }

            private fun flush() {
                if (cleared) store.clear()
                updates.forEach { (k, v) ->
                    if (v == null) store.remove(k) else store[k] = v
                }
            }

            override fun commit(): Boolean {
                commitCalls++
                flush()
                return true
            }

            override fun apply() {
                applyCalls++
                flush()
            }
        }
    }

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) {}

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) {}
}
