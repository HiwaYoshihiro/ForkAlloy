@file:OptIn(DexKitExperimentalApi::class)

package io.github.nexalloy

import android.content.SharedPreferences
import de.robv.android.xposed.XC_MethodHook
import io.github.nexalloy.morphe.CachingResourceFinder
import io.github.nexalloy.morphe.google.discover.DiscoverAdFilter
import io.github.nexalloy.morphe.twitter.ads.timelineEntryHook.TimelineEntryMatcher
import io.github.nexalloy.morphe.twitter.link.unshorten.MAX_EXPANSION_ENTRIES
import io.github.nexalloy.morphe.twitter.link.unshorten.clearExpansionsForTest
import io.github.nexalloy.morphe.twitter.link.unshorten.expandShortLinkOrNull
import io.github.nexalloy.morphe.twitter.link.unshorten.expansionCacheSizeForTest
import io.github.nexalloy.morphe.twitter.link.unshorten.rememberExpansion
import io.github.nexalloy.morphe.twitter.link.unshorten.withScheme
import io.github.nexalloy.revanced.instagram.download.UserUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.luckypray.dexkit.annotations.DexKitExperimentalApi
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Path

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

        // Explicitly cached empty list must return emptyList() without triggering a cache miss.
        cache.putStringList("empty_list", emptyList())
        assertEquals(emptyList<String>(), cache.getStringList("empty_list", null))
        assertEquals(2, misses)

        // Negative-cache probes via peekString must never trigger native DexKit load.
        assertNull(cache.peekString("miss:m:nonexistent"))
        assertEquals(2, misses)
        cache.putString("miss:m:brokenFp", "NoSuchElementException: No result found for query")
        assertEquals("NoSuchElementException: No result found for query", cache.peekString("miss:m:brokenFp"))
        assertEquals(2, misses)

        // Cached miss exception preserves diagnostic text cleanly.
        val ex = FingerprintNotFoundException("brokenFp", detail = "NoSuchElementException: No result found for query")
        assertEquals("Fingerprint brokenFp not found: NoSuchElementException: No result found for query", ex.message)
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

    @Test
    fun `CachingResourceFinder memoizes hits and missing resource misses`() {
        var lookups = 0
        val finder = CachingResourceFinder { type, name ->
            lookups++
            when ("$type/$name") {
                "id/ad_attribution" -> 0x7f0a0001
                "layout/ad_attribution" -> 0x7f0c0002
                else -> 0
            }
        }

        assertEquals(0x7f0a0001, finder["id", "ad_attribution"])
        assertEquals(0x7f0a0001, finder.findOrNull("id", "ad_attribution"))
        assertEquals(1, lookups)

        // Same name with different type resolves independently.
        assertEquals(0x7f0c0002, finder["layout", "ad_attribution"])
        assertEquals(2, lookups)

        // Missing resources cache 0 so repeat calls skip lookup.
        assertNull(finder.findOrNull("id", "non_existent"))
        assertThrows(Exception::class.java) { finder["id", "non_existent"] }
        assertNull(finder.findOrNull("id", "non_existent"))
        assertEquals(3, lookups)
    }

    @Test
    fun `HookDsl tracks whether before and after callbacks are actually registered`() {
        val empty = HookDsl<() -> Unit> {}
        assertFalse(empty.hasBefore)
        assertFalse(empty.hasAfter)

        val beforeOnly = HookDsl<() -> Unit> {}.apply { before {} }
        assertTrue(beforeOnly.hasBefore)
        assertFalse(beforeOnly.hasAfter)

        val afterOnly = HookDsl<() -> Unit> {}.apply { after {} }
        assertFalse(afterOnly.hasBefore)
        assertTrue(afterOnly.hasAfter)

        val both = HookDsl<() -> Unit> {}.apply {
            before {}
            after {}
        }
        assertTrue(both.hasBefore)
        assertTrue(both.hasAfter)
    }

    @Test
    fun `Twitter short link expansion cache stays bounded by LRU limit`() {
        clearExpansionsForTest()
        val total = MAX_EXPANSION_ENTRIES + 150
        for (i in 0 until total) {
            rememberExpansion("https://t.co/link$i", "https://example.com/$i")
        }
        assertEquals(MAX_EXPANSION_ENTRIES, expansionCacheSizeForTest())
        assertNull(expandShortLinkOrNull("https://t.co/link0"))
        assertEquals("https://example.com/${total - 1}", expandShortLinkOrNull("https://t.co/link${total - 1}"))
        assertEquals("HTTP://EXAMPLE.COM", withScheme("HTTP://EXAMPLE.COM"))
        assertEquals("https://example.com", withScheme("example.com"))
        clearExpansionsForTest()
    }

    private class DiscoverSliceCandidate(val key: String?)
    private class DiscoverNoStringFields(val count: Int)

    @Test
    fun `DiscoverAdFilter does not blacklist classes with temporarily null String fields`() {
        assertTrue(DiscoverAdFilter.isAdItem("Card#FeedAds_cluster_1"))
        assertFalse(DiscoverAdFilter.isAdItem("Card#organic_news_1"))

        // First instance has a null String field: must NOT blacklist the class.
        assertNull(DiscoverAdFilter.stableItemKey(DiscoverSliceCandidate(null)))
        // Second instance of the same class has a valid ad key: must still be detected.
        val key = DiscoverAdFilter.stableItemKey(DiscoverSliceCandidate("cluster_feedads_99"))
        assertNotNull(key)
        assertTrue(DiscoverAdFilter.isAdItem(key!!))

        // Class with zero String fields returns null cleanly.
        assertNull(DiscoverAdFilter.stableItemKey(DiscoverNoStringFields(42)))
    }

    @Test
    fun `Twitter isEntryIdRemove matches without regex or split allocations`() {
        fun check(id: String?, hideAds: Boolean = true, hideWhoToFollow: Boolean = false) =
            TimelineEntryMatcher.isEntryIdRemove(
                entryId = id,
                hideAds = hideAds,
                hideDetailedPosts = false,
                hideRevisitBookmarks = false,
                hideCommunitiesToJoin = false,
                hideWhoToFollow = hideWhoToFollow,
                hideCreatorsToSubscribe = false,
                hideRevisitPinnedPosts = false,
                hidePremiumPrompt = false,
                hideTopPeopleSearch = false,
                hideTodaysNews = false,
            )

        assertFalse(check("cursor-top-123"))
        assertFalse(check("Guide-item-1"))
        assertFalse(check("semantic_core_123"))
        assertTrue(check("promoted-tweet-999"))
        assertTrue(check("conversationthread-123-456"))
        assertFalse(check("conversationthread-123-456-789"))
        assertFalse(check("who-to-follow-1", hideWhoToFollow = false))
        assertTrue(check("who-to-follow-1", hideWhoToFollow = true))
    }

    @Test
    fun `AppPatchInfo resolves patches lazily without touching other target apps`() {
        var providerCalls = 0
        val info = AppPatchInfo(
            appName = "Sample",
            packageName = "com.example.sample",
            patchesProvider = {
                providerCalls++
                emptyArray()
            },
        )
        assertEquals(0, providerCalls)
        assertEquals("com.example.sample", info.packageName)
        assertEquals(0, providerCalls)

        val first = info.patches
        val second = info.patches
        assertEquals(1, providerCalls)
        assertEquals(0, first.size)
        assertTrue(first === second)
    }

    @Test
    fun `SharedPrefCache preserves untouched keys on incremental saveCache`() {
        val prefs = InMemorySharedPreferences(mutableMapOf("keep" to "original", "drop" to "old"))
        val cache = SharedPrefCache(prefs)
        cache.putString("add", "new")
        cache.remove("drop")
        assertTrue(cache.saveCache())
        assertEquals("original", prefs.getString("keep", null))
        assertEquals("new", prefs.getString("add", null))
        assertFalse(prefs.contains("drop"))
    }

    @Test
    fun `AppPatchInfo allowsProcess restricts secondary processes unless opted in`() {
        val mainOnly = AppPatchInfo("Demo", "com.example.demo", { emptyArray() })
        assertTrue(mainOnly.allowsProcess("com.example.demo"))
        assertTrue(mainOnly.allowsProcess(null))
        assertFalse(mainOnly.allowsProcess("com.example.demo:push"))

        val withPush = AppPatchInfo(
            "Demo",
            "com.example.demo",
            { emptyArray() },
            allowedProcesses = setOf("com.example.demo:browser"),
        )
        assertTrue(withPush.allowsProcess("com.example.demo:browser"))
        assertFalse(withPush.allowsProcess("com.example.demo:push"))
    }

    @Test
    fun `DelegatingDexKitCache swaps active caches safely across instances`() {
        val p1 = InMemorySharedPreferences(mutableMapOf("k" to "v1"))
        val p2 = InMemorySharedPreferences(mutableMapOf("k" to "v2"))
        DelegatingDexKitCache.bind(SharedPrefCache(p1))
        assertEquals("v1", DelegatingDexKitCache.getString("k", null))
        DelegatingDexKitCache.bind(SharedPrefCache(p2))
        assertEquals("v2", DelegatingDexKitCache.getString("k", null))
    }

    @Test
    fun `KProperty0 cacheKey preserves owner package identity to avoid collisions`() {
        val ref1 = CollisionFixtureA::sampleCollisionTarget
        val ref2 = CollisionFixtureB::sampleCollisionTarget
        assertTrue(ref1.cacheKey() != ref2.cacheKey())
    }

    @Test
    fun `ScopedMemberDispatcher isolates errors per binding and runs after in reverse order`() {
        var registrationCount = 0
        val errors = mutableListOf<String>()
        val dispatcher = ScopedMemberDispatcher(
            registerWithXposed = { registrationCount++ },
            onError = { errors.add(it.message ?: it.javaClass.simpleName) },
        )
        val log = mutableListOf<String>()
        val tracker = ScopedScopeTracker()
        tracker.registerInnerBinding(
            dispatcher,
            before = { _ -> log.add("before-1"); error("boom") },
            after = { _ -> log.add("after-1") },
        )
        tracker.registerInnerBinding(
            dispatcher,
            before = { _ -> log.add("before-2") },
            after = { _ -> log.add("after-2"); error("boom-after") },
        )

        val outerParam = XposedBridgeCompat.newDummyParam()
        val innerParam = XposedBridgeCompat.newDummyParam()
        tracker.enterOuter(outerParam)
        assertEquals(1, dispatcher.activeScopes.get())
        dispatcher.dispatchBefore(innerParam)
        dispatcher.dispatchAfter(innerParam)
        tracker.exitOuter()

        assertEquals(1, registrationCount)
        assertEquals(0, dispatcher.activeScopes.get())
        assertEquals(listOf("before-1", "before-2", "after-2", "after-1"), log)
        assertEquals(listOf("boom", "boom-after"), errors)
    }

    @Test
    fun `BinaryCacheStore round-trips entries, resource IDs, patched flag, and rejects stale IDs`(
        @TempDir tempDir: Path,
    ) {
        val file = File(tempDir.toFile(), "forkalloy-cache.bin")
        var misses = 0
        val writer = BinaryCacheStore(file) { misses++ }
        assertFalse(writer.load("v1"))
        writer.setPatched(false)
        writer.putString("dkcb::m:s:user:pkg#fn", "Lcom/example/A;->b()V")
        writer.putStringList("dkcb::m:l:user:pkg#empty", emptyList())
        writer.putString("miss:f:pkg#gone", "FingerprintNotApplicableException: POJO build")
        writer.putResourceId("id/foo", 0x7f0a1234)
        writer.putResourceId("id/missing", 0)
        assertTrue(writer.isDirty)
        assertTrue(writer.saveSync())
        assertFalse(writer.isDirty)
        assertFalse(writer.saveSync())

        val reader = BinaryCacheStore(file) { misses++ }
        assertTrue(reader.load("v1"))
        assertTrue(reader.isPatchedChecked)
        assertFalse(reader.isPatched)
        assertEquals("Lcom/example/A;->b()V", reader.getString("dkcb::m:s:user:pkg#fn", null))
        assertEquals(emptyList<String>(), reader.getStringList("dkcb::m:l:user:pkg#empty", null))
        assertEquals("FingerprintNotApplicableException: POJO build", reader.peekString("miss:f:pkg#gone"))
        assertEquals(0x7f0a1234, reader.getResourceId("id/foo"))
        assertEquals(0, reader.getResourceId("id/missing"))
        assertEquals(0, misses)
        assertFalse(reader.isDirty)

        // Changing cacheId invalidates everything cleanly.
        val stale = BinaryCacheStore(file) { misses++ }
        assertFalse(stale.load("v2"))
        assertFalse(stale.isPatchedChecked)
        assertNull(stale.peekString("dkcb::m:s:user:pkg#fn"))
        assertNull(stale.getResourceId("id/foo"))

        // Corrupt file resets cleanly instead of crashing.
        file.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9))
        val corrupt = BinaryCacheStore(file) { misses++ }
        assertFalse(corrupt.load("v1"))
    }

    @Test
    fun `CachingResourceFinder serves persisted hits and misses without host lookup`() {
        val persisted = mutableMapOf("id/saved" to 0x7f0a0099, "id/absent" to 0)
        var hostLookups = 0
        val finder = CachingResourceFinder(
            initialLoader = { persisted[it] },
            onResolved = { k, v -> persisted[k] = v },
        ) { type, name ->
            hostLookups++
            if ("$type/$name" == "string/fresh") 0x7f120001 else 0
        }
        assertEquals(0x7f0a0099, finder["id", "saved"])
        assertNull(finder.findOrNull("id", "absent"))
        assertEquals(0, hostLookups)
        assertEquals(0x7f120001, finder["string", "fresh"])
        assertEquals(1, hostLookups)
        assertEquals(0x7f120001, persisted["string/fresh"])
    }

    @Test
    fun `dexKitUserCacheKey matches CacheBridgeKeys encoding for colons and percents`() {
        assertEquals(
            "dkcb::m:s:user:io.github.Foo#bar",
            dexKitUserCacheKey("", 'm', 's', "io.github.Foo#bar"),
        )
        assertEquals(
            "dkcb:com.example%3Aapp:f:l:user:a%25b%3Ac",
            dexKitUserCacheKey(encodeCacheKeySegment("com.example:app"), 'f', 'l', "a%b:c"),
        )
    }

    @Test
    fun `BinaryCacheStore tracks dirty state, removes entries, and clears patched metadata`(
        @TempDir tempDir: Path,
    ) {
        val file = File(tempDir.toFile(), "dirty-check.bin")
        val cache = BinaryCacheStore(file)
        assertFalse(cache.load("v1"))
        assertTrue(cache.isDirty)
        assertTrue(cache.saveSync())
        assertFalse(cache.isDirty)

        // Writing identical values or removing absent keys keeps dirty false.
        cache.putString("k", "v")
        cache.putStringList("l", listOf("a", "b"))
        cache.putResourceId("id/x", 42)
        cache.setPatched(true)
        assertTrue(cache.saveSync())
        assertFalse(cache.isDirty)

        cache.putString("k", "v")
        cache.putStringList("l", listOf("a", "b"))
        cache.putResourceId("id/x", 42)
        cache.setPatched(true)
        cache.remove("absent")
        assertFalse(cache.isDirty)
        assertEquals(setOf("k", "l"), cache.getAllKeys().toSet())
        assertEquals(listOf("a", "b"), cache.getStringList("l", null))

        // Removing an existing key marks dirty and persists removal.
        cache.remove("k")
        assertTrue(cache.isDirty)
        assertTrue(cache.saveSync())
        assertEquals(setOf("l"), cache.getAllKeys().toSet())

        // Clearing resets entries, resources, and patched flag; repeating clear is a no-op.
        cache.clearAll()
        assertTrue(cache.isDirty)
        assertFalse(cache.isPatchedChecked)
        assertFalse(cache.isPatched)
        assertNull(cache.getResourceId("id/x"))
        assertTrue(cache.saveSync())
        cache.clearAll()
        assertFalse(cache.isDirty)
    }

    @Test
    fun `BinaryCacheStore handles saveAsync, write failure rollback, and truncated payloads`(
        @TempDir tempDir: Path,
    ) {
        val file = File(tempDir.toFile(), "async-cache.bin")
        val queued = mutableListOf<() -> Unit>()
        val cache = BinaryCacheStore(file)
        assertFalse(cache.load("v1"))
        cache.putString("dkcb::m:s:user:pkg#m", "Lcom/example/C;->m()V")
        assertTrue(cache.saveAsync { queued.add(it) })
        assertFalse(cache.isDirty)
        assertFalse(cache.saveAsync { queued.add(it) })
        assertEquals(1, queued.size)

        queued.removeAt(0).invoke()
        val reloaded = BinaryCacheStore(file)
        assertTrue(reloaded.load("v1"))
        assertEquals("Lcom/example/C;->m()V", reloaded.peekString("dkcb::m:s:user:pkg#m"))

        // Truncated payload with valid header/id resets cleanly instead of throwing.
        DataOutputStream(FileOutputStream(file)).use { out ->
            out.writeInt(0x46414643)
            out.writeInt(1)
            out.writeUTF("v1")
            out.writeBoolean(true)
            out.writeBoolean(false)
            out.writeInt(2)
            out.writeUTF("only-key")
        }
        assertFalse(reloaded.load("v1"))
        assertFalse(reloaded.isPatchedChecked)
        assertNull(reloaded.peekString("dkcb::m:s:user:pkg#m"))
        assertTrue(reloaded.isDirty)

        // Out-of-range entry count resets cleanly.
        DataOutputStream(FileOutputStream(file)).use { out ->
            out.writeInt(0x46414643)
            out.writeInt(1)
            out.writeUTF("v1")
            out.writeBoolean(false)
            out.writeBoolean(false)
            out.writeInt(100_001)
        }
        assertFalse(reloaded.load("v1"))

        // Short file (< 8 bytes) resets existing state.
        file.writeBytes(byteArrayOf(1, 2, 3))
        reloaded.putString("temp", "val")
        assertFalse(reloaded.load("v1"))
        assertNull(reloaded.peekString("temp"))

        // Failed async write (target is a non-empty directory) restores dirty and cleans temp files.
        val dirTarget = File(tempDir.toFile(), "blocked-dir").apply {
            mkdirs()
            File(this, "keep").writeText("x")
        }
        val failing = BinaryCacheStore(dirTarget)
        assertFalse(failing.load("v1"))
        failing.putString("k", "v")
        val failQueue = mutableListOf<() -> Unit>()
        assertTrue(failing.saveAsync { failQueue.add(it) })
        assertFalse(failing.isDirty)
        failQueue.single().invoke()
        assertTrue(failing.isDirty)
        assertTrue(tempDir.toFile().listFiles { f -> f.name.endsWith(".tmp") }.orEmpty().isEmpty())
    }
}

private object CollisionFixtureA {
    val sampleCollisionTarget = "a"
}

private object CollisionFixtureB {
    val sampleCollisionTarget = "b"
}

private object XposedBridgeCompat {
    private val unsafe: sun.misc.Unsafe by lazy {
        val field = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply {
            isAccessible = true
        }
        field.get(null) as sun.misc.Unsafe
    }

    fun newDummyParam(): XC_MethodHook.MethodHookParam =
        unsafe.allocateInstance(XC_MethodHook.MethodHookParam::class.java) as XC_MethodHook.MethodHookParam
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
