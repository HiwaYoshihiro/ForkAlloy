package io.github.nexalloy

import io.github.nexalloy.morphe.Fingerprint
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.params.AfterParameterizedClassInvocation
import org.junit.jupiter.params.ParameterizedClass
import org.junit.jupiter.params.provider.ArgumentsSource
import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.ClassData
import org.luckypray.dexkit.result.FieldData
import org.luckypray.dexkit.result.MethodData
import java.io.File
import java.lang.reflect.Modifier
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.jar.JarFile
import kotlin.io.path.Path
import kotlin.io.path.invariantSeparatorsPathString

@ParameterizedClass
@ArgumentsSource(FilePathArgumentsProvider::class)
@ExtendWith(FingerprintsApkCondition::class)
class FingerprintsKtTest(val apkPath: Path) {
    val context = contexts.computeIfAbsent(apkPath) { ApkContext(it.toString()) }
    val dexkit: DexKitBridge = context.dexkit
    val appVersion: AppVersion = context.appVersion

    // region Test runner

    private val errors = mutableListOf<Throwable>()
    private lateinit var resultGroup: FingerprintTestReport.Group

    companion object {
        private val contexts = ConcurrentHashMap<Path, ApkContext>()

        @AfterParameterizedClassInvocation
        @JvmStatic
        fun closeApkContext(apkPath: Path) {
            contexts.remove(apkPath)?.close()
        }

        @AfterAll
        @JvmStatic
        fun writeJsonReport() = FingerprintTestReport.write()
    }

    private fun validateMatch(value: Any?, allowAbstract: Boolean) {
        when (value) {
            is MethodData -> check(allowAbstract || !Modifier.isAbstract(value.modifiers)) {
                "Matched abstract method: ${value.descriptor}"
            }
            is List<*> -> {
                assertTrue(value.isNotEmpty())
                value.forEach { validateMatch(it, allowAbstract) }
            }
        }
    }

    private fun Any?.toMatchDescriptor(): String = when (this) {
        is ClassData -> descriptor
        is FieldData -> descriptor
        is MethodData -> descriptor
        else -> toString()
    }

    /**
     * Run a named fingerprint test, printing result and timing.
     */
    private fun runTest(name: String, annotations: Array<Annotation>, block: DexKitBridge.() -> Any?) {
        print("$name: ")
        val started = System.nanoTime()
        try {
            val value = block(dexkit)
            validateMatch(value, annotations.any { it is AllowAbstract })
            val matches = when (value) {
                is List<*> -> value.map { it.toMatchDescriptor() }
                null -> emptyList()
                else -> listOf(value.toMatchDescriptor())
            }
            print(if (value is List<*>) value.joinToString(", ") else "$value")
            val time = (System.nanoTime() - started) / 1_000_000
            if (time > 20) print(", slow match: ${time}ms")
            println()
            resultGroup.results.add(FingerprintTestReport.Result(
                name, if (value == null) "unvalidated" else "matched", matches, time
            ))
        } catch (e: FingerprintNotApplicableException) {
            println("Skipping: ${e.message}")
            resultGroup.results.add(FingerprintTestReport.Result(
                name, "skipped", reason = e.message
            ))
        } catch (e: Throwable) {
            println()
            errors.add(e)
            System.err.println(e.stackTraceToString())
            resultGroup.results.add(FingerprintTestReport.Result(
                name, "failed", duration_ms = (System.nanoTime() - started) / 1_000_000,
                error = e.stackTraceToString()
            ))
        }
    }

    /**
     * Check @SkipTest / @RequireAppVersion / @TargetApp annotations.
     * Returns true if the test should be skipped.
     */
    private fun shouldSkip(
        name: String,
        annotations: Array<Annotation>,
        app: String,
    ): Boolean {
        fun skip(reason: String): Boolean {
            resultGroup.results.add(FingerprintTestReport.Result(name, "skipped", reason = reason))
            return true
        }

        if (annotations.any { it is SkipTest }) return skip("skip_test")

        annotations.filterIsInstance<TargetApp>().firstOrNull()?.let {
            if (it.app != app) return skip("target_app")
        }

        annotations.filterIsInstance<RequireAppVersion>().firstOrNull()?.let { anno ->
            try {
                match(appVersion, anno.minVersion, anno.maxVersion)
            } catch (e: VersionConstraintFailedException) {
                print("$name: ")
                System.out.flush()
                System.err.println("Skipping: ${e.message}")
                return skip("version")
            }
        }

        return false
    }

    // endregion

    // region Fingerprint discovery

    /**
     * Test all fingerprints for a given package:
     * - val properties returning [FindFunc] or [Fingerprint] on every *FingerprintsKt class
     *   (or the community app's *PatchesKt class)
     * - object : Fingerprint(...) declarations in the same package
     */
    fun testFingerprints(app: String, group: FingerprintTestReport.Group) {
        resultGroup = group
        errors.clear()
        try {
            context.setupCurrentThread()

            val classLoader = Thread.currentThread().contextClassLoader!!
            val packageClassNames = findClassNamesInPackage(group.package_name, classLoader).sorted()

            // Test val properties on the community file or every *FingerprintsKt class in the package.
            val communityFile = FingerprintTestReport.communityFileByApp[app]
            val targetClassNames = if (communityFile != null) {
                listOf("${group.package_name}.$communityFile")
            } else {
                packageClassNames.filter { it.substringAfterLast('.').endsWith("FingerprintsKt") }
            }
            for (className in targetClassNames) {
                val fingerprintsKtClass = try {
                    classLoader.loadClass(className)
                } catch (_: ClassNotFoundException) {
                    null
                } ?: continue
                testValProperties(app, fingerprintsKtClass)
            }

            // Test object : Fingerprint(...) declarations.
            testFingerprintObjects(app, packageClassNames, classLoader)
        } catch (e: Throwable) {
            group.error = e.stackTraceToString()
            throw e
        } finally {
            ApkContext.jadxResourceReader.remove()
            group.completed = true
        }
        if (errors.isNotEmpty()) throw AssertionError()
    }

    /**
     * Test top-level val properties whose getter returns [FindFunc] or [Fingerprint].
     */
    private fun testValProperties(app: String, clazz: Class<*>) {
        clazz.methods.asSequence()
            .filter {
                it.isStatic && it.parameterCount == 0 && (
                    it.name.startsWith("get") ||
                        // Kotlin omits the "get" prefix for top-level val properties like isDoubleTapField / isVideoMethods.
                        (it.name.length > 2 && it.name.startsWith("is") && !it.name[2].isLowerCase())
                    )
            }
            .filter {
                Function1::class.java.isAssignableFrom(it.returnType) ||
                    Fingerprint::class.java.isAssignableFrom(it.returnType)
            }
            .sortedBy { it.name }
            .forEach { method ->
                val name = if (method.name.startsWith("get")) method.name.drop(3) else method.name
                if (shouldSkip(name, method.annotations, app)) return@forEach

                runTest(name, method.annotations) {
                    val target = method(null)
                    if (target is Fingerprint) {
                        target()
                    } else {
                        @Suppress("UNCHECKED_CAST")
                        val func = target as FindFunc
                        func()
                    }
                }
            }
    }

    /**
     * Test `object : Fingerprint(...)` declarations in [packageClassNames].
     */
    private fun testFingerprintObjects(app: String, packageClassNames: List<String>, classLoader: ClassLoader) {
        for (className in packageClassNames) {
            val cls = try {
                classLoader.loadClass(className)
            } catch (_: ClassNotFoundException) {
                continue
            }

            if (!Fingerprint::class.java.isAssignableFrom(cls)) continue
            val instance = try {
                cls.kotlin.objectInstance as? Fingerprint ?: continue
            } catch (_: IllegalAccessException) {
                // Private object declarations cannot be accessed via reflection.
                continue
            }

            val name = cls.simpleName
            if (shouldSkip(name, cls.annotations, app)) continue

            runTest(name, cls.annotations) {
                instance.run()
            }
        }
    }

    /**
     * Find all class names in [packageName],
     * handling both directory-based and JAR-based classpaths.
     */
    private fun findClassNamesInPackage(
        packageName: String,
        classLoader: ClassLoader,
    ): Set<String> {
        val packagePath = packageName.replace('.', '/')
        val result = mutableSetOf<String>()

        // Try to find the package directory via classpath resources.
        val urls = classLoader.getResources(packagePath)
        for (url in urls.asSequence()) {
            when (url.protocol) {
                "file" -> {
                    val dir = File(url.toURI())
                    if (!dir.isDirectory) continue
                    dir.listFiles { f -> f.isClassFile }
                        ?.forEach { result.add("$packageName.${it.nameWithoutExtension}") }
                }
            }
        }

        // Also scan JAR files on the classpath.
        if (result.isEmpty()) {
            val classpath = System.getProperty("java.class.path") ?: return result
            for (entry in classpath.split(File.pathSeparator)) {
                val file = File(entry)
                if (!file.isFile || !file.name.endsWith(".jar")) continue
                try {
                    JarFile(file).use { jar ->
                        jar.entries().asSequence()
                            .map { it.name }
                            .filter { it.startsWith("$packagePath/") && it.endsWith(".class") }
                            .filter { !it.contains('$') }
                            .filter { it.removePrefix("$packagePath/").indexOf('/') < 0 }
                            .forEach { result.add(it.removeSuffix(".class").replace('/', '.')) }
                    }
                } catch (_: Exception) {
                    // Skip unreadable JARs.
                }
            }
        }

        return result
    }

    private val File.isClassFile get() = name.endsWith(".class") && !name.contains('$')

    // endregion

    // region Test factory

    @TestFactory
    fun fingerprintTest(): Iterator<DynamicTest> {
        val app = FingerprintTestReport.appFor(apkPath) ?: return emptyList<DynamicTest>().iterator()
        val report = FingerprintTestReport.forApk(apkPath, appVersion)

        fun findFingerprintPackages(rootPackage: String): MutableList<String> =
            Files.walk(Path(rootPackage)).use { stream ->
                stream
                    .filter { Files.isRegularFile(it) && it.fileName.toString().endsWith("Fingerprints.kt") }
                    .map {
                        // drop src/main/java, drop filename → package name
                        it.parent.invariantSeparatorsPathString.split("/").drop(3)
                            .joinToString(".")
                    }.toList().toMutableList()
            }

        val appRoot = when (app) {
            "appsflyer" -> "src/main/java/io/github/nexalloy/community/appsflyer"
            "alltrails", "protonvpn" -> "src/main/java/io/github/nexalloy/hoodles/morphe/$app"
            "gmail" -> "src/main/java/io/github/nexalloy/mrxsin/gmail"
            "soundcloud" -> "src/main/java/io/github/nexalloy/v4n1x/morphe/soundcloud"
            "facebook", "googlephotos", "instagram", "messenger", "photomath", "strava", "threads", "zalo" ->
                "src/main/java/io/github/nexalloy/revanced/$app"
            else -> "src/main/java/io/github/nexalloy/morphe/$app"
        }
        val packageNames = if (app in FingerprintTestReport.communityFileByApp) {
            mutableListOf("io.github.nexalloy.community.$app")
        } else findFingerprintPackages(appRoot)

        // Add shared fingerprints packages.
        if (app == "youtube" || app == "music") {
            packageNames.addAll(findFingerprintPackages("src/main/java/io/github/nexalloy/morphe/shared"))
        } else if (app in setOf("facebook", "instagram", "messenger", "threads")) {
            // Only Facebook and Messenger install the Java MQTT hooks. Instagram and
            // Threads use the Instagram Tigon service instead.
            val shared = findFingerprintPackages("src/main/java/io/github/nexalloy/revanced/shared")
            val facebookFamily = app == "facebook" || app == "messenger"
            packageNames.addAll(shared.filter {
                when (it.substringAfterLast('.')) {
                    "presence" -> facebookFamily
                    "tigon" -> !facebookFamily
                    else -> true
                }
            })
        }

        return packageNames.distinct().map { packageName ->
            val group = FingerprintTestReport.Group(packageName)
            report.groups.add(group)
            var category = packageName.split(".").drop(5).joinToString(".")
            if (category == "") category = "shared"
            DynamicTest.dynamicTest(category) { testFingerprints(app, group) }
        }.iterator()
    }

    // endregion
}
