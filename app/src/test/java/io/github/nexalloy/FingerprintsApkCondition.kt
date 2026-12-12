package io.github.nexalloy

import org.junit.jupiter.api.extension.ConditionEvaluationResult
import org.junit.jupiter.api.extension.ExecutionCondition
import org.junit.jupiter.api.extension.ExtensionContext
import java.nio.file.Files
import java.nio.file.Paths

/**
 * The fingerprint suite reads real APKs out of `app/binaries`, which only exist on a developer
 * machine and in the Fingerprint Gate workflow — never in the Android CI job that builds the module.
 *
 * Skipping the suite there cannot be done by returning an empty argument stream: a
 * `@ParameterizedClass` with no arguments fails the run with
 * `TemplateInvocationValidationException: You must configure at least one set of arguments`, so the
 * build goes red for a suite that had nothing to check. Disabling the container is the supported way
 * out.
 *
 * `-Pfingerprints=true` (which the gate workflow passes) forces the suite on, so a missing folder
 * there still fails loudly instead of passing an empty run.
 */
class FingerprintsApkCondition : ExecutionCondition {
    override fun evaluateExecutionCondition(context: ExtensionContext): ConditionEvaluationResult {
        if (System.getProperty("fingerprints.required")?.toBoolean() == true) {
            return ConditionEvaluationResult.enabled("-Pfingerprints=true")
        }
        val directory = Paths.get("binaries")
        val hasApk = Files.isDirectory(directory) && Files.walk(directory).use { paths ->
            paths.anyMatch { Files.isRegularFile(it) && !it.fileName.toString().startsWith(".") }
        }
        return if (hasApk) {
            ConditionEvaluationResult.enabled("APKs under $directory")
        } else {
            ConditionEvaluationResult.disabled("no APKs under $directory, nothing to check")
        }
    }
}
