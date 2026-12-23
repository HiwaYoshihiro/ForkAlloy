package io.github.nexalloy

import android.content.Context
import org.luckypray.dexkit.DexKitCacheBridge
import org.luckypray.dexkit.annotations.DexKitExperimentalApi
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private const val BINARY_CACHE_MAGIC = 0x46414643 // "FAFC"
private const val BINARY_CACHE_VERSION = 1
private const val BINARY_CACHE_FILE_NAME = "forkalloy-cache.bin"
private const val IO_BUFFER_BYTES = 16 * 1024
private const val MAX_UTF_MODIFIED_BYTES = 65_535
private const val MAX_CACHE_ENTRIES = 100_000

private val HEX_DIGITS = "0123456789ABCDEF".toCharArray()

private fun fitsWriteUtf(value: String): Boolean {
    if (value.length <= MAX_UTF_MODIFIED_BYTES / 3) return true
    var bytes = 0
    for (i in 0 until value.length) {
        val c = value[i].code
        bytes += when {
            c in 0x0001..0x007F -> 1
            c == 0 || c <= 0x07FF -> 2
            else -> 3
        }
        if (bytes > MAX_UTF_MODIFIED_BYTES) return false
    }
    return true
}

internal fun encodeCacheKeySegment(raw: String): String {
    var needsEncode = false
    for (i in 0 until raw.length) {
        val ch = raw[i]
        if (ch == ':' || ch == '%') {
            needsEncode = true
            break
        }
    }
    if (!needsEncode) return raw
    val bytes = raw.toByteArray(Charsets.UTF_8)
    val out = StringBuilder(bytes.size + 8)
    for (byte in bytes) {
        val value = byte.toInt() and 0xFF
        val ch = value.toChar()
        if (ch == ':' || ch == '%') {
            out.append('%')
            out.append(HEX_DIGITS[value ushr 4])
            out.append(HEX_DIGITS[value and 0x0F])
        } else {
            out.append(ch)
        }
    }
    return out.toString()
}

internal fun dexKitUserCacheKey(
    encodedAppTag: String,
    kindChar: Char,
    resultChar: Char,
    key: String,
): String = "dkcb:$encodedAppTag:$kindChar:$resultChar:user:${encodeCacheKeySegment(key)}"

/**
 * Compact binary cache replacing Android's XML SharedPreferences (`xpmorphe.xml`).
 * Stores DexKit cache entries, negative-cache miss markers, persisted Android resource IDs,
 * and the cached `isReVancedPatched` check in a single atomic file under `noBackupFilesDir`.
 */
@OptIn(DexKitExperimentalApi::class)
internal class BinaryCacheStore(
    val file: File,
    private val onCacheMiss: () -> Unit = {},
    private val onWriteError: (Throwable) -> Unit = {},
) : DexKitCacheBridge.Cache {

    constructor(context: Context, onCacheMiss: () -> Unit = {}, onWriteError: (Throwable) -> Unit = {}) : this(
        File(context.noBackupFilesDir ?: context.filesDir, BINARY_CACHE_FILE_NAME),
        onCacheMiss,
        onWriteError,
    )

    private val entries = ConcurrentHashMap<String, String>()
    private val resourceIds = ConcurrentHashMap<String, Int>()
    private val dirty = AtomicBoolean(false)
    private val snapshotLock = Any()
    private val writeLock = Any()
    private var nextSnapshotSeq = 0L
    private var lastWrittenSeq = 0L

    @Volatile
    private var cacheId: String = ""

    @Volatile
    var isPatchedChecked: Boolean = false
        private set

    @Volatile
    var isPatched: Boolean = false
        private set

    val isDirty: Boolean
        get() = dirty.get()

    /**
     * Loads the cache if present, valid, and matching [expectedCacheId].
     * Returns `true` on a valid warm-cache hit, or `false` after resetting state for a cold scan.
     */
    fun load(expectedCacheId: String): Boolean {
        if (file.isFile && file.length() >= 8L) {
            val loaded = runCatching { readFile(expectedCacheId) }.getOrDefault(false)
            if (loaded) {
                cacheId = expectedCacheId
                dirty.set(false)
                return true
            }
        }
        entries.clear()
        resourceIds.clear()
        cacheId = expectedCacheId
        isPatchedChecked = false
        isPatched = false
        dirty.set(true)
        return false
    }

    private fun readFile(expectedCacheId: String): Boolean {
        DataInputStream(BufferedInputStream(FileInputStream(file), IO_BUFFER_BYTES)).use { input ->
            if (input.readInt() != BINARY_CACHE_MAGIC) return false
            if (input.readInt() != BINARY_CACHE_VERSION) return false
            val storedId = input.readUTF()
            if (storedId != expectedCacheId) return false
            val patchedChecked = input.readBoolean()
            val patchedValue = input.readBoolean()
            val fileLen = file.length()
            val entryCount = input.readInt()
            if (entryCount < 0 || entryCount > MAX_CACHE_ENTRIES || entryCount.toLong() > fileLen / 4L) return false
            val nextEntries = HashMap<String, String>(entryCount * 4 / 3 + 16)
            for (i in 0 until entryCount) {
                nextEntries[input.readUTF()] = input.readUTF()
            }
            val resourceCount = input.readInt()
            if (resourceCount < 0 || resourceCount > MAX_CACHE_ENTRIES || resourceCount.toLong() > fileLen / 6L) return false
            val nextResources = HashMap<String, Int>(resourceCount * 4 / 3 + 16)
            for (i in 0 until resourceCount) {
                nextResources[input.readUTF()] = input.readInt()
            }
            entries.clear()
            entries.putAll(nextEntries)
            resourceIds.clear()
            resourceIds.putAll(nextResources)
            isPatchedChecked = patchedChecked
            isPatched = patchedValue
            return true
        }
    }

    fun setPatched(value: Boolean) {
        if (!isPatchedChecked || isPatched != value) {
            isPatched = value
            isPatchedChecked = true
            dirty.set(true)
        }
    }

    fun getResourceId(key: String): Int? = resourceIds[key]

    fun putResourceId(key: String, id: Int) {
        if (resourceIds.put(key, id) != id) {
            dirty.set(true)
        }
    }

    /** Reads a cached string without invoking [onCacheMiss]. */
    fun peekString(key: String): String? = entries[key]

    override fun clearAll() {
        if (entries.isNotEmpty() || resourceIds.isNotEmpty() || isPatchedChecked) {
            entries.clear()
            resourceIds.clear()
            isPatchedChecked = false
            isPatched = false
            dirty.set(true)
        }
    }

    override fun getString(key: String, default: String?): String? {
        val value = entries[key]
        if (value != null) return value
        onCacheMiss()
        return default
    }

    override fun getAllKeys(): Collection<String> = entries.keys.toList()

    override fun getStringList(key: String, default: List<String>?): List<String>? {
        val value = entries[key]
        if (value != null) {
            return if (value.isBlank()) emptyList() else value.split('|')
        }
        onCacheMiss()
        return default
    }

    override fun putString(key: String, value: String) {
        if (entries.put(key, value) != value) {
            dirty.set(true)
        }
    }

    override fun putStringList(key: String, value: List<String>) {
        val joined = if (value.isEmpty()) "" else value.joinToString("|")
        if (entries.put(key, joined) != joined) {
            dirty.set(true)
        }
    }

    override fun remove(key: String) {
        if (entries.remove(key) != null) {
            dirty.set(true)
        }
    }

    private fun snapshot(): CacheSnapshot = synchronized(snapshotLock) {
        CacheSnapshot(
            seq = ++nextSnapshotSeq,
            id = cacheId,
            patchedChecked = isPatchedChecked,
            patched = isPatched,
            entries = HashMap(entries),
            resources = HashMap(resourceIds),
        )
    }

    private class CacheSnapshot(
        val seq: Long,
        val id: String,
        val patchedChecked: Boolean,
        val patched: Boolean,
        val entries: Map<String, String>,
        val resources: Map<String, Int>,
    )

    fun saveSync(): Boolean {
        if (!dirty.get() || !dirty.compareAndSet(true, false)) return false
        return runCatching {
            writeSnapshot(snapshot())
            true
        }.getOrElse {
            dirty.set(true)
            onWriteError(it)
            throw it
        }
    }

    fun saveAsync(submit: (() -> Unit) -> Unit): Boolean {
        if (!dirty.get() || !dirty.compareAndSet(true, false)) return false
        val snap = snapshot()
        try {
            submit {
                runCatching { writeSnapshot(snap) }.onFailure { err ->
                    dirty.set(true)
                    onWriteError(err)
                }
            }
        } catch (t: Throwable) {
            dirty.set(true)
            onWriteError(t)
            throw t
        }
        return true
    }

    private fun writeSnapshot(snap: CacheSnapshot) = synchronized(writeLock) {
        if (snap.seq <= lastWrittenSeq) return@synchronized
        val persistEntries = if (snap.entries.all { (k, v) -> fitsWriteUtf(k) && fitsWriteUtf(v) }) {
            snap.entries
        } else {
            snap.entries.filter { (k, v) -> fitsWriteUtf(k) && fitsWriteUtf(v) }
        }
        val persistResources = if (snap.resources.keys.all(::fitsWriteUtf)) {
            snap.resources
        } else {
            snap.resources.filterKeys(::fitsWriteUtf)
        }
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.${System.nanoTime()}.tmp")
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(temp), IO_BUFFER_BYTES)).use { out ->
                out.writeInt(BINARY_CACHE_MAGIC)
                out.writeInt(BINARY_CACHE_VERSION)
                out.writeUTF(snap.id)
                out.writeBoolean(snap.patchedChecked)
                out.writeBoolean(snap.patched)
                out.writeInt(persistEntries.size)
                for ((k, v) in persistEntries) {
                    out.writeUTF(k)
                    out.writeUTF(v)
                }
                out.writeInt(persistResources.size)
                for ((k, v) in persistResources) {
                    out.writeUTF(k)
                    out.writeInt(v)
                }
                out.flush()
            }
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
            lastWrittenSeq = snap.seq
        } catch (t: Throwable) {
            runCatching { temp.delete() }
            throw t
        }
    }

    companion object {
        fun deleteLegacyXml(context: Context) {
            runCatching {
                val dataDir = context.applicationInfo.dataDir ?: return
                val legacy = File(dataDir, "shared_prefs/xpmorphe.xml")
                if (legacy.exists()) legacy.delete()
            }
        }
    }
}
