pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        flatDir {
            dirs("libs")
        }
        google()
        mavenCentral()
        maven(url = "https://api.xposed.info")
    }
}

plugins {
    id("com.android.settings") version ("9.4.1")
}

android {
    compileSdk = 37
    minSdk = 31
}

rootProject.name = "NexAlloy"
include(":app")
include(":stub")
include(":glasmio-core")
include(":glasmio-icons")
include(":glasmio-glass")
include(":glasmio-ui")
include(":glasmio-scaffold")
include(":glasmio-preference")
project(":glasmio-core").projectDir = file("third_party/glasmio/glasmio-core")
project(":glasmio-icons").projectDir = file("third_party/glasmio/glasmio-icons")
project(":glasmio-glass").projectDir = file("third_party/glasmio/glasmio-glass")
project(":glasmio-ui").projectDir = file("third_party/glasmio/glasmio-ui")
project(":glasmio-scaffold").projectDir = file("third_party/glasmio/glasmio-scaffold")
project(":glasmio-preference").projectDir = file("third_party/glasmio/glasmio-preference")
