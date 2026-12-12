import com.google.protobuf.gradle.proto
import groovy.json.JsonGenerator
import groovy.xml.MarkupBuilder
import groovy.xml.XmlSlurper
import groovy.xml.slurpersupport.NodeChild
import org.gradle.kotlin.dsl.support.uppercaseFirstChar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.protobuf)
    alias(libs.plugins.kotlin.compose)
}

// Commit stamp for BuildConfig.
//
// `-PcommitHash=abc1234 -PcommitDate=1700000000` wins (CI already resolves both, so it passes them
// instead of making Gradle shell out). Local builds fall back to reading the git ref files, because
// Gradle 9 refuses *any* external process started during configuration: the previous
// `providers.exec { git ... }` failed the whole build with "A problem occurred starting process
// 'command git'" whenever the daemon could not see git on PATH, and also failed the configuration
// cache store. Reading files is allowed and needs no process.
val headRefFile = runCatching {
    val head = rootProject.file(".git/HEAD").readText().trim()
    if (head.startsWith("ref: ")) rootProject.file(".git/" + head.removePrefix("ref: ")) else null
}.getOrNull()
val headSha = runCatching { headRefFile?.readText()?.trim() }.getOrNull()
val commitHash = (findProperty("commitHash") as String?)?.trim()?.takeIf { it.isNotEmpty() }
    ?: headSha?.takeIf { it.length >= 7 }?.take(7)
    ?: "unknown"
val commitDate = (findProperty("commitDate") as String?)?.trim()?.toLongOrNull()
    ?: headRefFile?.lastModified()?.div(1000)?.takeIf { it > 0 }
    ?: 0L

val forkalloyVersionCode = (findProperty("forkalloy.versionCode") as String?)?.toIntOrNull() ?: 1

// Which translation files the module ships into the patched apps' settings screens.
//
// Every locale is a full copy of the patch strings (~88KB compressed, ~7.3MB for all 81), read only
// by a patched app whose UI language matches, and falling back to English otherwise. The default set
// is the app's own languages (en/vi/zh-rCN) plus the largest non-English YouTube audiences, which
// takes ~5.4MB off the APK. Override with -Pforkalloy.locales=vi-rVN,ja-rJP for a custom set, or
// -Pforkalloy.locales=all to ship every language again.
val defaultShippedLocales = setOf(
    "vi-rVN", "zh-rCN", "zh-rTW", "ja-rJP", "ko-rKR", "de-rDE", "fr-rFR", "es-rES",
    "pt-rBR", "ru-rRU", "in-rID", "th-rTH", "tr-rTR", "ar-rSA", "hi-rIN", "it-rIT",
    "pl-rPL", "nl-rNL",
)
val shippedLocales: Set<String> = when (val raw = (findProperty("forkalloy.locales") as String?)?.trim()) {
    null, "" -> defaultShippedLocales
    "all" -> emptySet() // empty = no filtering
    else -> raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}

android {
    namespace = "io.github.nexalloy"

    defaultConfig {
        applicationId = "io.github.hiwayoshihiro.forkalloy"
        versionCode = forkalloyVersionCode
        versionName = "2.0.$forkalloyVersionCode"
        val patchVersion = Properties().apply {
            rootProject.file("morphe-patches/gradle.properties").inputStream().use { load(it) }
        }["version"]
        buildConfigField("String", "PATCH_VERSION", "\"$patchVersion\"")
        buildConfigField("String", "COMMIT_HASH", "\"$commitHash\"")
        buildConfigField("long", "COMMIT_DATE", "${commitDate}L")
        // x86/x86_64 only exist so an emulator can load dexkit; a phone never does, and the two
        // libraries are ~0.88MB of the APK stored uncompressed.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }
    androidResources {
        additionalParameters += arrayOf("--allow-reserved-package-id", "--package-id", "0x4b")
        localeFilters += listOf("en", "vi", "zh-rCN")
    }
    lint {
        // Lint was off entirely (checkReleaseBuilds = false), so nothing static ever ran: dead
        // branches such as `Build.VERSION.SDK_INT >= P` under minSdk 31 stayed in the tree.
        // The baseline records the existing backlog; anything new fails the build.
        baseline = file("lint-baseline.xml")
        checkReleaseBuilds = true
        abortOnError = true
        // Version nags, not defects: AGP/Kotlin/dependency pins here are deliberate.
        disable += setOf(
            "GradleDependency",
            "AndroidGradlePluginVersion",
            "NewerVersionAvailable",
            "KtxExtensionAvailable",
        )
    }
    packaging.resources {
        excludes.addAll(
            arrayOf(
                "META-INF/**", "**.bin", "google/**"
            )
        )
    }
    val ksFile = rootProject.file("signing.properties")
    signingConfigs {
        if (ksFile.exists()) {
            create("release") {
                val properties = Properties().apply {
                    ksFile.inputStream().use { load(it) }
                }

                storePassword = properties["KEYSTORE_PASSWORD"] as String
                keyAlias = properties["KEYSTORE_ALIAS"] as String
                keyPassword = properties["KEYSTORE_ALIAS_PASSWORD"] as String
                storeFile = file(properties["KEYSTORE_FILE"] as String)
            }
        }
    }
    buildFeatures.buildConfig = true
    buildFeatures.compose = true
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro"
            )
            if (ksFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // Iteration build: everything the release build has except R8, which is ~83% of a
        // release build here (2m28s of 2m57s measured on a 12-core host) and is only worth its
        // time when cutting a release. Signed with the same key and the same applicationId, so
        // it installs over an installed release; unlike `debug` it keeps BuildConfig.DEBUG false,
        // so the fingerprint cache in PatchExecutor stays enabled and on-device behaviour matches
        // a release build.
        create("dev") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            matchingFallbacks += listOf("release")
        }
    }

    packaging {
        resources {
            merges += "META-INF/xposed/*"
//            excludes += "**"
        }
    }

    lint {
        checkReleaseBuilds = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    sourceSets {
        named("main") {
            val srcDirs = arrayOf(
                "../morphe-patches/extensions/shared/library/src/main/java",
                "../morphe-patches/extensions/shared-youtube/library/src/main/java",
                "../morphe-patches/extensions/youtube/src/main/java",
                "../morphe-patches/extensions/music/src/main/java",
                "../morphe-patches/extensions/reddit/src/main/java",
                "../morphe-patches-library/extension-library/src/main/java"
            )
            java.directories += srcDirs
            kotlin.directories += srcDirs

            proto {
                srcDirs(
                    "../morphe-patches/extensions/youtube/src/main/proto",
                    "../morphe-patches/extensions/shared-youtube/library/src/main/proto",
                )
            }
        }
    }
}

// Exclude Morphe-specific files that depend on protobuf/innertube/javascriptengine
// which are not available in the Xposed module build context.
tasks.withType<JavaCompile>().configureEach {
    exclude(
        "**/patches/HideRelatedVideosPatch.java",
        "**/patches/playback/quality/PrioritizeVideoQualityPatch.java",
        "**/OAuth2Preference.java",
        "**/SpoofVideoStreamsSignInPreference.java",
        "**/SpoofSignaturePatch.java",
    )
}
kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xno-param-assertions",
            "-Xno-receiver-assertions",
            "-Xno-call-assertions",
        )
        jvmTarget = JvmTarget.JVM_21
    }
}
tasks.withType<Test> {
    useJUnitPlatform()
    // DexKit ships desktop JNI binaries in src/test/jniLibs. Point the forked test JVM at them
    // so the fingerprint suite runs identically on a laptop and on CI.
    val nativeLibraries = layout.projectDirectory.dir(
        if (System.getProperty("os.name") == "Linux" &&
            System.getProperty("os.arch") in listOf("aarch64", "arm64")
        ) "src/test/jniLibs/linux-arm64" else "src/test/jniLibs"
    )
    systemProperty("java.library.path", nativeLibraries.asFile.absolutePath)
    inputs.files(fileTree(nativeLibraries)).withPropertyName("dexkitNativeLibraries")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    val fingerprintReport = layout.buildDirectory.file("reports/fingerprints/$name.json")
    systemProperty("fingerprints.report", fingerprintReport.get().asFile.absolutePath)
    // The fingerprint suite needs real APKs under app/binaries. The Android CI job has none, so it
    // must skip the suite rather than fail; the Fingerprint Gate workflow passes -Pfingerprints=true
    // with an APK, where a missing folder is an error instead of an empty pass.
    systemProperty("fingerprints.required", ((findProperty("fingerprints") as String?)?.toBoolean() ?: false).toString())
    inputs.files(fileTree("binaries")).withPropertyName("fingerprintApks")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.file(fingerprintReport)
}

dependencies {
//    implementation(libs.dexkit)

    // DexKit fork with instruction operand introspection
    // https://github.com/NexAlloy/DexKit/commit/59d5d332a1ac1bc543d1588b9c9f0377ea3c6ea5
    implementation(":dexkit-android@aar")
    implementation("com.google.flatbuffers:flatbuffers-java:23.5.26") // dexkit dependency
    implementation(libs.annotation)
    implementation(libs.gson)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(kotlin("test-junit5"))
    testImplementation(libs.junit.jupiter.params)
    testImplementation(libs.jadx.core)
    testImplementation(libs.slf4j.simple)
    // The fingerprint suite mirrors finder functions through KProperty references, so it needs
    // kotlin-reflect on the *test* runtime. It was only on the debug variant, which meant the suite
    // silently failed with KotlinReflectionNotSupportedError the moment it ran anywhere else.
    testImplementation(kotlin("reflect"))
    debugImplementation(kotlin("reflect"))
    compileOnly(libs.xposed)
    compileOnly(libs.libxposed.api)
    testImplementation(libs.xposed)
    testImplementation(libs.libxposed.api)
    implementation(libs.libxposed.service)
//    implementation(project(":extensions"))
    compileOnly(project(":stub"))
    implementation(libs.androidx.javascriptengine)
    implementation(libs.protobuf.javalite)
    implementation(libs.collections4)
    implementation("io.github.fastfilter.fastfilter_java:fastfilter:1.0.5")
    implementation(libs.hiddenapibypass)

    // Settings UI (HyperOS Miuix + Jetpack Compose).
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.activity)
    implementation(libs.miuix.ui)
    implementation(libs.miuix.icons)
    implementation(libs.miuix.preference)
}

protobuf {
    protoc {
        artifact = libs.protobuf.protoc.get().toString()
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                create("java") {
                    option("lite")
                }
            }
        }
    }
}

abstract class GenerateStringsTask @Inject constructor(
) : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val inputDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val assetsDirectory: DirectoryProperty

    private fun writeNode(builder: MarkupBuilder, node: Any?) {
        if (node !is NodeChild) return
        val attributes = node.attributes()
        builder.withGroovyBuilder {
            if (node.children().any()) {
                node.name()(attributes) {
                    node.children().forEach {
                        writeNode(builder, it)
                    }
                }
            } else {
                node.name()(attributes, node.text())
            }
        }
    }

    private fun readResources(inputFiles: List<File>): List<NodeChild> = buildList {
        val keys = mutableSetOf<String>()
        for (inputFile in inputFiles) {
            if (!inputFile.exists()) continue
            XmlSlurper().parse(inputFile).children().forEach {
                if (it !is NodeChild) return@forEach
                val key = it.attributes()["name"] as? String ?: return@forEach
                if (keys.add(key)) add(it)
            }
        }
    }

    private fun writeResources(resources: List<NodeChild>, output: File, translationsFile: String? = null) {
        output.parentFile.mkdirs()
        output.writer().use { writer ->
            val builder = MarkupBuilder(writer)
            builder.doubleQuotes = true
            builder.withGroovyBuilder {
                "resources" {
                    resources.forEach { writeNode(builder, it) }
                    if (translationsFile != null) {
                        "string"(mapOf("name" to "morphe_translations_file"), translationsFile)
                    }
                }
            }
        }
    }

    // Same Android string decoding as upstream TranslationsJson.resolve.
    private fun resolveString(text: String): String {
        val result = StringBuilder()
        var quoted = false
        var pendingSpace = false
        var index = 0
        while (index < text.length) {
            val char = text[index++]
            if (!quoted && (char == ' ' || char == '\n' || char == '\t' || char == '\r')) {
                pendingSpace = result.isNotEmpty()
                continue
            }
            if (pendingSpace) {
                result.append(' ')
                pendingSpace = false
            }
            when (char) {
                '"' -> quoted = !quoted
                '\\' -> if (index < text.length) {
                    when (val escaped = text[index++]) {
                        'n' -> result.append('\n')
                        't' -> result.append('\t')
                        'u' -> {
                            result.append(text.substring(index, index + 4).toInt(16).toChar())
                            index += 4
                        }
                        else -> result.append(escaped)
                    }
                }
                else -> result.append(char)
            }
        }
        return result.toString()
    }

    // Subdirectories within each variant that contain resource files.
    private val subDirs = listOf("shared", "shared-youtube", "youtube", "music", "reddit", "sponsorblock")

    // YouTube reads the injected settings labels directly from native preference XML.
    private val nativeSettingsLabels = setOf("morphe_settings_title", "morphe_settings_submenu_title")

    @get:Input
    abstract val locales: SetProperty<String>

    @TaskAction
    fun action() {
        val inputDir = inputDirectory.get().asFile
        val outputDir = outputDirectory.get().asFile
        val assetsDir = assetsDirectory.get().asFile
        val shipped = locales.get()
        fun resourceFiles(variant: String, filename: String): List<File> =
            subDirs.map { File(inputDir, "$variant/$it/$filename") }

        val defaultNames = readResources(resourceFiles("values", "strings.xml"))
            .mapTo(hashSetOf()) { it.attributes()["name"] as String }

        outputDir.deleteRecursively()
        assetsDir.deleteRecursively()
        assetsDir.mkdirs()

        runCatching {
            val variants = inputDir.listFiles().orEmpty()
                .filter(File::isDirectory)
                .map(File::getName)
                .toSortedSet()
            variants.forEach { variant ->
                val resVariant = if (variant == "values-vi-rVN") "values-vi" else variant
                val locale = variant.removePrefix("values-")
                // Translations are the single largest thing in this APK (~7.3MB compressed, 38%):
                // one ~88KB file per language, each read only by the patched app running in that
                // language. Skipping a locale costs those users English settings labels and saves
                // its whole file. "values" (the default language) is always written.
                if (variant != "values" && shipped.isNotEmpty() && locale !in shipped) return@forEach
                val genResDir = File(outputDir, resVariant).apply { mkdirs() }
                val stringFiles = resourceFiles(variant, "strings.xml")
                if (variant == "values") {
                    writeResources(readResources(stringFiles), File(genResDir, "strings.xml"), "")
                } else {
                    val strings = readResources(stringFiles)
                    val translations = strings
                        .filter { it.attributes()["name"] in defaultNames }
                        .associate { it.attributes()["name"] as String to resolveString(it.text()) }
                    File(assetsDir, "morphe/strings/$locale.json").apply {
                        parentFile.mkdirs()
                        writeText(JsonGenerator.Options().disableUnicodeEscaping().build().toJson(translations))
                    }
                    writeResources(
                        strings.filter { it.attributes()["name"] in nativeSettingsLabels },
                        File(genResDir, "strings.xml"),
                        locale,
                    )
                }

                // Merge arrays.xml from all subdirectories
                val arrayFiles = resourceFiles(variant, "arrays.xml")
                if (arrayFiles.any { it.exists() }) {
                    writeResources(readResources(arrayFiles), File(genResDir, "arrays.xml"))
                }
            }
        }.onFailure {
            System.err.println(it)
            throw it
        }
    }
}

abstract class CopyResourcesTask @Inject constructor() : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val inputDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun action() {
        val baseDir = inputDirectory.get().asFile
        val outputDir = outputDirectory.get().asFile
        outputDir.deleteRecursively()

        val resourcePaths = mapOf(
            "change-header/drawable" to null,
            "channelsearch/drawable" to null,
            "qualitybutton/drawable" to null,
            "settings/drawable" to null,
            "settings/menu" to null,
            "settings/layout" to listOf("morphe_settings_with_toolbar.xml"),
            "sponsorblock/drawable" to null,
            "sponsorblock/layout" to listOf("morphe_sb_skip_sponsor_button.xml"),
            "swipecontrols/drawable" to null,
            "copyvideolinkbutton/drawable" to null,
            "downloads/drawable" to null,
            "dearrowbutton/drawable" to null,
            "speedbutton/drawable" to null,
            "navigationbar/drawable" to null,
            "speed/drawable" to null,
        )

        for ((resourcePath, excludes) in resourcePaths) {
            val dir = resourcePath.substringAfter('/')
            val sourceDir = File(baseDir, resourcePath)
            val targetDir = File(outputDir, dir)
            sourceDir.listFiles()?.forEach { file ->
                if (excludes == null || !excludes.contains(file.name)) {
                    file.copyTo(File(targetDir, file.name), overwrite = true)
                }
            }
        }
    }
}

androidComponents {
    // `testReleaseUnitTest` only exists when the release variant opts in, and without it
    // `assembleRelease` compiles no test source at all: CI could publish an APK whose tests never
    // ran. Turning it on lets the one CI job verify the same variant it ships, instead of
    // compiling a second variant just to run tests. The cast is needed because the Kotlin DSL
    // types this lambda as VariantBuilder, which does not expose the unit-test flag.
    beforeVariants(selector().withBuildType("release")) { variant ->
        (variant as? com.android.build.api.variant.HasUnitTestBuilder)?.enableUnitTest = true
    }

    onVariants(selector().withBuildType("release")) { variant ->
        variant.packaging.resources.excludes.add("kotlin/**")
    }

    onVariants { variant ->
        val variantName = variant.name.uppercaseFirstChar()
        val strTask = project.tasks.register<GenerateStringsTask>("generateStrings$variantName") {
            inputDirectory.set(project.file("../morphe-patches/patches/src/main/resources/addresources"))
            locales.set(shippedLocales)
        }
        variant.sources.res?.addGeneratedSourceDirectory(
            strTask, GenerateStringsTask::outputDirectory
        )
        variant.sources.assets?.addGeneratedSourceDirectory(
            strTask, GenerateStringsTask::assetsDirectory
        )

        val resTask = project.tasks.register<CopyResourcesTask>("copyResources$variantName") {
            inputDirectory.set(project.file("../morphe-patches/patches/src/main/resources"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(
            resTask, CopyResourcesTask::outputDirectory
        )
    }
}
