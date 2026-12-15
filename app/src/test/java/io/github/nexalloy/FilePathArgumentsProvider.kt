package io.github.nexalloy

import org.junit.jupiter.api.extension.ExtensionContext
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.ArgumentsProvider
import org.junit.jupiter.params.support.ParameterDeclarations
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.stream.Stream
import java.util.zip.ZipFile
import kotlin.io.path.Path
import kotlin.io.path.name

class FilePathArgumentsProvider : ArgumentsProvider {
    override fun provideArguments(
        parameters: ParameterDeclarations,
        context: ExtensionContext
    ): Stream<out Arguments> {
        println(Path(".").toAbsolutePath())
        val testInputPath = FingerprintApkSource.directory()
            ?: throw IllegalStateException(
                "APKs folder not found: ${Paths.get("binaries").toAbsolutePath()}"
            )

        val paths = Files.walk(testInputPath).use { files ->
            files.filter { path ->
                Files.isRegularFile(path) &&
                    path.normalize().none { it.name.startsWith(".") } &&
                    !isMetaCompressedDexApk(path)
            }.toList()
        }
        FingerprintTestReport.start(paths)
        return paths.stream().map { Arguments.of(it) }
    }

    /**
     * Meta Superpack APKs store secondary DEX inside compressed assets/secondary-program-dex-jars (.xzs)
     * and load them via [io.github.nexalloy.DexSource.CLASS_LOADER] at runtime rather than classes*.dex.
     */
    private fun isMetaCompressedDexApk(path: Path): Boolean {
        if (!path.name.endsWith(".apk", ignoreCase = true)) return false
        return runCatching {
            ZipFile(path.toFile()).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    // Standard multidex builds also ship dex_manifest.txt and metadata.txt here.
                    if (!entry.isDirectory && entry.name.startsWith("assets/secondary-program-dex-jars/") &&
                        !entry.name.endsWith(".txt")
                    ) {
                        return@use true
                    }
                }
                false
            }
        }.getOrDefault(false)
    }
}
