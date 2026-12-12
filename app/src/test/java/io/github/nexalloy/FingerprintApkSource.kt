package io.github.nexalloy

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Where the fingerprint suite finds the app APKs it validates.
 *
 * The unit-test working directory is not guaranteed to be the module: depending on the runner and the
 * task it can be `app/` or the repository root, and a condition that hard-codes one of them silently
 * disables the whole suite ("No tests found for given includes"), which looks like a broken filter
 * rather than a missing folder.
 */
object FingerprintApkSource {

    /** The first existing `binaries` directory, or null when there is none. */
    fun directory(): Path? = listOf(Paths.get("binaries"), Paths.get("app", "binaries"))
        .firstOrNull { Files.isDirectory(it) }

    /** True when at least one real APK sits there (dot-files are placeholders, not APKs). */
    fun hasApks(): Boolean = directory()?.let { dir ->
        Files.walk(dir).use { paths ->
            paths.anyMatch { Files.isRegularFile(it) && !it.fileName.toString().startsWith(".") }
        }
    } ?: false
}
