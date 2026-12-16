package io.github.nexalloy

import io.github.nexalloy.activity.DiagnosticsHelper
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.File

class DiagnosticOutputTest {
    @Test
    fun largeReportDoesNotBlockTheWriter() = runBlocking {
        val classPath = listOf(DiagnosticWriter::class.java, Unit::class.java)
            .joinToString(File.pathSeparator) { File(checkNotNull(it.protectionDomain).codeSource.location.toURI()).path }
        val java = File(System.getProperty("java.home"), "bin/java")
        val child = ProcessBuilder(java.path, "-cp", classPath, DiagnosticWriter::class.java.name)
            .redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val bytes = checkNotNull(DiagnosticsHelper.readReportOutput(child))
        val (json, text) = checkNotNull(DiagnosticsHelper.decodeReports(bytes))
        assertEquals("{}", json)
        assertEquals("x".repeat(256 * 1024), text)
    }

    @Test
    fun rejectsInvalidFramesAndKeepsAnIntactCompanionReport() {
        fun read(s: String) = DiagnosticsHelper.decodeReports(s.toByteArray())
        assertNull(read("no separator"))
        assertNull(read("a\u0000b\u0000c"))
        assertEquals(null to "Đã tải", read("\u0000Đã tải"))
        assertEquals("{}" to null, read("{}\u0000  "))
        assertEquals(null to "ok", read("x".repeat(1024 * 1024 + 1) + "\u0000ok"))
    }
}

private object DiagnosticWriter {
    @JvmStatic
    fun main(args: Array<String>) {
        System.out.write(("{}\u0000" + "x".repeat(256 * 1024)).toByteArray())
        System.out.flush()
    }
}
