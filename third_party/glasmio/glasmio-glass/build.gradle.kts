import java.util.Properties

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}

val resolvedSdkDir: File? = sequence {
    val localProps = rootProject.file("local.properties")
    if (localProps.isFile) {
        val props = Properties()
        localProps.inputStream().use(props::load)
        props.getProperty("sdk.dir")?.let { yield(File(it)) }
    }
    System.getenv("ANDROID_HOME")?.let { yield(File(it)) }
    System.getenv("ANDROID_SDK_ROOT")?.let { yield(File(it)) }
}.firstOrNull { it.isDirectory }

val installedNdkVersion: String? = resolvedSdkDir
    ?.let { File(it, "ndk") }
    ?.takeIf { it.isDirectory }
    ?.listFiles()
    ?.filter { it.isDirectory && File(it, "source.properties").isFile }
    ?.map { it.name }
    ?.filter { name -> name.substringBefore('.').toIntOrNull()?.let { it >= 27 } == true }
    ?.sortedWith(
        compareBy<String> { it.split('.').getOrNull(0)?.toIntOrNull() ?: 0 }
            .thenBy { it.split('.').getOrNull(1)?.toIntOrNull() ?: 0 }
            .thenBy { it.split('.').getOrNull(2)?.toIntOrNull() ?: 0 },
    )
    ?.firstOrNull()

android {
    namespace = "io.github.neoruaa.glasmio.glass"
    compileSdk = 37
    ndkVersion = installedNdkVersion ?: "27.2.12479018"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    defaultConfig {
        minSdk = 31
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    api(platform("androidx.compose:compose-bom:2026.09.00"))
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation:1.12.1")
    api("androidx.compose.material3:material3:1.4.0")
    api(project(":glasmio-core"))
    api(project(":glasmio-icons"))
    api("io.github.kyant0:shapes:1.2.1")
    testImplementation("junit:junit:4.13.2")
}
