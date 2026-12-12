package io.github.nexalloy

import org.junit.jupiter.api.extension.ExtensionContext
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.ArgumentsProvider
import org.junit.jupiter.params.support.ParameterDeclarations
import java.nio.file.Files
import java.nio.file.Paths
import java.util.stream.Stream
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
                Files.isRegularFile(path) && path.normalize().none { it.name.startsWith(".") }
            }.toList()
        }
        FingerprintTestReport.start(paths)
        return paths.stream().map { Arguments.of(it) }
    }
}
