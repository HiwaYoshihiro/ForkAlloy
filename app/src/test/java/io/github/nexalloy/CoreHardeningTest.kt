@file:OptIn(DexKitExperimentalApi::class)

package io.github.nexalloy

import de.robv.android.xposed.XC_MethodHook
import io.github.nexalloy.common.parseReleaseInfoJson
import io.github.nexalloy.common.verifyApkSigningDigests
import io.github.nexalloy.morphe.shared.misc.litho.filter.ScopedButtonViewModelTracker
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.luckypray.dexkit.annotations.DexKitExperimentalApi
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class CoreHardeningTest {

    @Test
    fun `BinaryCacheStore prevents stale saveAsync snapshot from overwriting newer saveSync`(
        @TempDir tempDir: Path,
    ) {
        val file = File(tempDir.toFile(), "race-cache.bin")
        val cache = BinaryCacheStore(file)
        assertFalse(cache.load("v1"))
        cache.putString("k", "old")
        val queued = mutableListOf<() -> Unit>()
        assertTrue(cache.saveAsync { queued.add(it) })

        // Newer mutation flushed synchronously before the queued async snapshot executes.
        cache.putString("k", "new")
        assertTrue(cache.saveSync())

        queued.single().invoke()

        val reloaded = BinaryCacheStore(file)
        assertTrue(reloaded.load("v1"))
        assertEquals("new", reloaded.peekString("k"))
    }

    @Test
    fun `BinaryCacheStore restores dirty and reports error when saveAsync submit throws`(
        @TempDir tempDir: Path,
    ) {
        val file = File(tempDir.toFile(), "reject-cache.bin")
        var reported: Throwable? = null
        val cache = BinaryCacheStore(file, onWriteError = { reported = it })
        assertFalse(cache.load("v1"))
        cache.putString("k", "v")
        assertThrows(RejectedExecutionException::class.java) {
            cache.saveAsync { throw RejectedExecutionException("shutdown") }
        }
        assertTrue(cache.isDirty)
        assertTrue(reported is RejectedExecutionException)
    }

    @Test
    fun `BinaryCacheStore skips oversized UTF values without breaking persistence`(
        @TempDir tempDir: Path,
    ) {
        val file = File(tempDir.toFile(), "oversized-cache.bin")
        val cache = BinaryCacheStore(file)
        assertFalse(cache.load("v1"))
        cache.putString("ok", "value")
        cache.putString("huge", "a".repeat(70_000))
        cache.putResourceId("id/kept", 0x7f010002)
        assertTrue(cache.saveSync())

        val reloaded = BinaryCacheStore(file)
        assertTrue(reloaded.load("v1"))
        assertEquals("value", reloaded.peekString("ok"))
        assertNull(reloaded.peekString("huge"))
        assertEquals(0x7f010002, reloaded.getResourceId("id/kept"))
    }

    @Test
    fun `buildCachedMissException preserves FingerprintNotApplicableException under R8`() {
        val ex = buildCachedMissException("commentRowTimeFieldFingerprint", "NOT_APPLICABLE: Compose header")
        assertTrue(ex.cause is FingerprintNotApplicableException)
        val legacy = buildCachedMissException("legacyFp", "FingerprintNotApplicableException: old cache")
        assertTrue(legacy.cause is FingerprintNotApplicableException)
        val real = buildCachedMissException("brokenFp", "rp0: No result found")
        assertNull(real.cause)
    }

    @Test
    fun `BinaryCacheStore rejects tiny corrupt file claiming huge entryCount`(
        @TempDir tempDir: Path,
    ) {
        val file = File(tempDir.toFile(), "corrupt-count.bin")
        DataOutputStream(FileOutputStream(file)).use { out ->
            out.writeInt(0x46414643)
            out.writeInt(1)
            out.writeUTF("v1")
            out.writeBoolean(true)
            out.writeBoolean(false)
            out.writeInt(100_000)
        }
        val cache = BinaryCacheStore(file)
        assertFalse(cache.load("v1"))
        assertFalse(cache.isPatchedChecked)
    }

    @Test
    fun `ScopedScopeTracker balances activeScopes when dispatcher registers mid-outer call`() {
        val d1 = ScopedMemberDispatcher(registerWithXposed = {})
        val d2 = ScopedMemberDispatcher(registerWithXposed = {})
        val tracker = ScopedScopeTracker()
        tracker.registerInnerBinding(d1, before = null, after = null)

        val outerParam = newDummyParam()
        tracker.enterOuter(outerParam)
        assertEquals(1, d1.activeScopes.get())
        assertEquals(0, d2.activeScopes.get())

        // Registering d2 while an outer call is in flight must not drive d2.activeScopes negative.
        tracker.registerInnerBinding(d2, before = null, after = null)
        tracker.exitOuter()
        assertEquals(0, d1.activeScopes.get())
        assertEquals(0, d2.activeScopes.get())

        // Subsequent outer call must still activate d2 cleanly.
        var fired = false
        tracker.registerInnerBinding(d2, before = { _ -> fired = true }, after = null)
        tracker.enterOuter(outerParam)
        assertEquals(1, d2.activeScopes.get())
        d2.dispatchBefore(newDummyParam())
        tracker.exitOuter()
        assertTrue(fired)
        assertEquals(0, d2.activeScopes.get())
    }

    @Test
    fun `ScopedMemberDispatcher retries registration after failure and ignores non-positive scopes`() {
        var attempts = 0
        val dispatcher = ScopedMemberDispatcher(
            registerWithXposed = {
                attempts++
                if (attempts == 1) error("transient")
            },
        )
        val tracker = ScopedScopeTracker()
        assertThrows(IllegalStateException::class.java) {
            tracker.registerInnerBinding(dispatcher, before = { _ -> error("must not run") }, after = null)
        }
        tracker.registerInnerBinding(dispatcher, before = { _ -> error("must not run") }, after = null)
        assertEquals(2, attempts)

        dispatcher.activeScopes.set(-1)
        dispatcher.dispatchBefore(newDummyParam())
        dispatcher.dispatchAfter(newDummyParam())
    }

    @Test
    fun `ScopedButtonViewModelTracker isolates nested and concurrent owners`() {
        val tracker = ScopedButtonViewModelTracker()
        val outer = Any()
        val inner = Any()
        val innerNoVm = Any()
        val outerVm1 = Any()
        val outerVm2 = Any()
        val innerVm = Any()

        tracker.record(outer, outerVm1)
        tracker.record(outer, outerVm2) // same owner updates in-place
        assertEquals(1, tracker.pending)

        tracker.record(inner, innerVm)
        assertEquals(2, tracker.pending)

        assertNull(tracker.consume(innerNoVm))
        assertEquals(2, tracker.pending)
        assertSame(innerVm, tracker.consume(inner))
        assertEquals(1, tracker.pending)
        assertSame(outerVm2, tracker.consume(outer))
        assertEquals(0, tracker.pending)

        val latch = CountDownLatch(1)
        val otherError = AtomicReference<Throwable?>(null)
        val otherOwner = Any()
        val otherVm = Any()
        val t1Owner = Any()
        val t1Vm = Any()
        val otherThread = Thread {
            runCatching {
                tracker.record(otherOwner, otherVm)
                latch.await(2, TimeUnit.SECONDS)
                assertSame(otherVm, tracker.consume(otherOwner))
            }.onFailure { otherError.set(it) }
        }
        otherThread.start()
        tracker.record(t1Owner, t1Vm)
        assertSame(t1Vm, tracker.consume(t1Owner))
        latch.countDown()
        otherThread.join(2000)
        assertNull(otherError.get())
        assertEquals(0, tracker.pending)
    }

    @Test
    fun `verifyApkSigningDigests enforces missing, multi-signer, and rotation lineage rules`() {
        assertEquals(
            "missing signature",
            verifyApkSigningDigests(
                installedDigests = setOf("a"),
                archiveDigests = emptySet(),
                archiveHasMultipleSigners = false,
            ),
        )
        assertNull(
            verifyApkSigningDigests(
                installedDigests = setOf("a", "b"),
                archiveDigests = setOf("a", "b"),
                archiveHasMultipleSigners = true,
            ),
        )
        assertEquals(
            "signature mismatch",
            verifyApkSigningDigests(
                installedDigests = setOf("a", "b"),
                archiveDigests = setOf("a"),
                archiveHasMultipleSigners = true,
            ),
        )
        assertNull(
            verifyApkSigningDigests(
                installedDigests = setOf("old"),
                archiveDigests = setOf("new"),
                archiveHasMultipleSigners = false,
                archiveHistoryDigests = setOf("old", "new"),
            ),
        )
        assertEquals(
            "signature mismatch",
            verifyApkSigningDigests(
                installedDigests = setOf("old"),
                archiveDigests = setOf("evil"),
                archiveHasMultipleSigners = false,
                archiveHistoryDigests = setOf("evil"),
            ),
        )
    }

    @Test
    fun `buildCachedMissException preserves FingerprintNotApplicableException cause`() {
        val notApplicable = buildCachedMissException(
            "pkg#permanentMediaSeenSendFingerprint",
            "FingerprintNotApplicableException: Separate permanent-media route absent",
        )
        assertTrue(notApplicable.cause is FingerprintNotApplicableException)
        assertTrue(notApplicable.message!!.contains("Separate permanent-media route absent"))

        val regularMiss = buildCachedMissException("pkg#broken", "NoSuchElementException: List is empty")
        assertNull(regularMiss.cause)
        assertEquals("Fingerprint pkg#broken not found: NoSuchElementException: List is empty", regularMiss.message)
    }

    @Test
    fun `parseReleaseInfoJson rejects non-HTTPS release URL`() {
        val insecure = """
            {
              "tag_name": "2.0.242",
              "html_url": "http://example.com/release",
              "assets": []
            }
        """.trimIndent()
        assertThrows(IllegalArgumentException::class.java) { parseReleaseInfoJson(insecure) }
    }

    private fun newDummyParam(): XC_MethodHook.MethodHookParam {
        val field = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = field.get(null) as sun.misc.Unsafe
        return unsafe.allocateInstance(XC_MethodHook.MethodHookParam::class.java) as XC_MethodHook.MethodHookParam
    }
}
