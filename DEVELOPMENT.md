# Development Guide

## Project Structure

- **`:app`** — LSPosed entry point ([MainHook.kt](app/src/main/java/io/github/nexalloy/MainHook.kt)), [PatchExecutor.kt](app/src/main/java/io/github/nexalloy/PatchExecutor.kt), [Helper.kt](app/src/main/java/io/github/nexalloy/Helper.kt) (`ScopedMemberDispatcher`), patch sets, and the Miuix settings manager under `activity/`.
- **`:morphe-protos`** — pre-compiles the generated YouTube/Morphe protobuf Java sources as a cached library module so incremental `:app` Kotlin changes skip compiling ~170+ proto classes.
- **`:stub`** — compile-only Android/framework API stubs.
- **`morphe-patches` & `morphe-patches-library`** — git submodules supplying upstream extension sources.

## Build and verification

Pick the variant that matches what you are testing — release is dominated by R8 minification, while `dev` matches release runtime flags without R8:

| Command | Use for |
| --- | --- |
| `./gradlew assembleDebug` | UI/layout iteration (`BuildConfig.DEBUG = true`, fingerprint cache disabled). |
| `./gradlew assembleDev` | On-device runtime testing matching release behavior (`BuildConfig.DEBUG = false`, same `applicationId`, skips R8). |
| `./gradlew assembleRelease` | Final R8-minified APK (`android.resourceLocaleFilters` + resource shrinker). Signed only when `signing.properties` exists. |
| `./gradlew testReleaseUnitTest` | Unit tests + performance/UI catalog tests (run with `-Pfingerprints=true` when validating APKs in `app/binaries/`). |
| `./gradlew :app:lintRelease` | Release lint verified against `app/lint-baseline.xml`. |

Build knobs via `-P`:

- `-PcommitHash=<sha> -PcommitDate=<epoch>` — CI passes git metadata directly; local builds read `.git/` files without spawning external `git` processes (Gradle configuration cache compatible).
- `-Pforkalloy.locales=<csv|all>` — controls injected extension locales and `localeFilters` (`defaultShippedLocales` ships the 18 default extension locales alongside manager UI locales `en`, `vi`, `zh-rCN`; pass `-Pforkalloy.locales=all` to include all translations).
- `-Pfingerprints=true` — requires APKs in `app/binaries/` so `FingerprintsKtTest` fails if no APKs are found instead of skipping.

### Shared Hook Utilities

- **`WindowFlagSecureHook`** ([WindowFlagSecureHook.kt](app/src/main/java/io/github/nexalloy/revanced/shared/screencapture/WindowFlagSecureHook.kt)) — shared screenshot/`FLAG_SECURE` unblocker across Instagram, Facebook, Messenger, and TikTok.
- **`UrlSanitizer`** ([UrlSanitizer.kt](app/src/main/java/io/github/nexalloy/revanced/shared/tracking/UrlSanitizer.kt)) — shared tracking parameter stripper for Meta apps.
- **`compareAppVersions`** ([Utils.kt](app/src/main/java/io/github/nexalloy/morphe/Utils.kt)) — numeric dot-separated version comparison for Play Service and Reddit version checks.

### Fingerprint suite

`io.github.nexalloy.FingerprintsKtTest` validates every `Fingerprints.kt` against real APKs placed in `app/binaries/` (including four-part `.Release` version strings via numeric extraction in `ApkContext.kt`). Meta Superpack base APKs containing `assets/secondary-program-dex-jars/` (`.xzs` compressed `CLASS_LOADER` DEX) are skipped automatically by `FilePathArgumentsProvider.kt`.

```bash
mkdir -p app/binaries/com.google.android.youtube
cp youtube.apk app/binaries/com.google.android.youtube/com.google.android.youtube-21.49.127-1561319606.apk
./gradlew testReleaseUnitTest -Pfingerprints=true --tests 'io.github.nexalloy.FingerprintsKtTest'
```

The filename prefix picks the target fingerprint suite (`FingerprintTestReport.appFor`); see [FingerprintTestReport.kt](app/src/test/java/io/github/nexalloy/FingerprintTestReport.kt) for all 18 supported prefixes.

Getting the base APK from a rooted device:

```bash
adb shell pm path com.google.android.youtube | head -1
adb pull /data/app/…/base.apk youtube.apk
```

### CI

- `android.yml` — on push/PR to `main`: runs `testReleaseUnitTest assembleRelease` in one invocation, uploads artifacts, and publishes signed builds to `ci-apk`.
- `lint.yml` — weekly and `workflow_dispatch`: runs `./gradlew lintRelease` against `app/lint-baseline.xml`.
- `release.yml` / `release-from-ci.yml` — bumps `forkalloy.versionCode`, signs and publishes GitHub releases (`2.0.<versionCode>`).
- `fingerprint.yml` — manual gate (`workflow_dispatch`): fetches an APK URL, runs `FingerprintsKtTest -Pfingerprints=true`, and uploads the JSON report.

### Patch Organization and Conventions

Patches adhere to a specific structure:

```text
📦your.patches.app.category
 ├ Fingerprints.kt
 └ SomePatch.kt
```

-   **Project-specific patches:** [app/src/main/java/io/github/nexalloy/morphe](app/src/main/java/io/github/nexalloy/morphe) (alongside `revanced/`, `community/`, `hoodles/`, `mrxsin/`, and `v4n1x/`)
-   **Upstream patches:** [morphe-patches/patches/src/main/kotlin/app/morphe/patches](morphe-patches/patches/src/main/kotlin/app/morphe/patches)

Upstream patches are included via Git submodule for reference and to utilize shared extension code. They are not modified within this project.

### Example: Patch Implementation (Contoso App)

#### Add Contoso to module scope

- `app/src/main/AndroidManifest.xml`: Query package for module settings
- `app/src/main/res/values/arrays.xml`: Xposed scope recommendation
- `README.md`

#### `Fingerprints.kt`
```kotlin
package io.github.nexalloy.morphe.contoso.misc.unlock.plus

import io.github.nexalloy.morphe.AccessFlags
import io.github.nexalloy.morphe.fingerprint
import org.luckypray.dexkit.query.enums.StringMatchType

val isPlusUnlockedFingerprint = fingerprint {
    returns("Z")
    strings("genius")
}
```

#### `UnlockPlusPatch.kt`
```kotlin
package io.github.nexalloy.morphe.contoso.misc.unlock.plus

import static de.robv.android.xposed.XC_MethodReplacement.returnConstant
import io.github.nexalloy.morphe.patch

val UnlockPlus = patch(name = "Unlock Plus") {
    ::isPlusUnlockedFingerprint.hookMethod(returnConstant(true))
}
```

#### `ContosoHook.kt`
```kotlin
package io.github.nexalloy.morphe.contoso

import io.github.nexalloy.morphe.contoso.misc.unlock.plus.UnlockPlus

val ContosoPatches = arrayOf(UnlockPlus)
```

#### `AppPatchInfo.kt`
```kotlin
import io.github.nexalloy.morphe.contoso.ContosoPatches

val appPatchConfigurations = listOf(
    // ...
    AppPatchInfo("Contoso", "com.contoso.app", ContosoPatches)
)

```

### Porting Upstream Patches

The [FingerprintCompat.kt](app/src/main/java/io/github/nexalloy/morphe/FingerprintCompat.kt) utility assists in translating Morphe/ReVanced Patcher API calls to DexKit Matchers. While simple fingerprints can often be directly copied, consider the following translation patterns for complex cases:

1.  **Literal Mapping:**
    If an upstream patch defines a literal within the patch file (e.g., `aLiteral = resourceMappings["id", "aLiteral"]`) for use in a fingerprint, convert it to a getter property in the corresponding `Fingerprints.kt` file.

    *From (Upstream):*
    ```kotlin
    // In ***Patch.kt beside the Fingerprints.kt
    // val aLiteral = resourceMappings["id", "aLiteral"]
    fingerprint { literal { aLiteral } }
    ```

    *To (This Project's Fingerprints.kt):*
    ```kotlin
    val aLiteral get() = resourceMappings["id", "aLiteral"] // Defined in Fingerprints.kt
    fingerprint { literal { aLiteral } }
    ```

2.  **Custom Class and Method Matchers:**

    *From (Upstream):*
    ```kotlin
    fingerprint {
        custom { method, classDef ->
            method.name == "onCreate" && classDef.endsWith("/MusicActivity;")
        }
    }
    ```

    *To (This Project):*
    ```kotlin
    fingerprint {
        methodMatcher { name = "onCreate" }
        classMatcher { className(".MusicActivity", StringMatchType.EndsWith) }
    }
    ```

3.  **Instruction-based Method Reference:**

    *From (Upstream):*
    ```kotlin
    fun indexOfTranslationInstruction(method: Method) =
        method.indexOfFirstInstructionReversed {
            getReference<MethodReference>()?.name == "setTranslationY"
        }

    val motionEventFingerprint = fingerprint {
        custom { method, _ ->
            indexOfTranslationInstruction(method) >= 0
        }
    }
    ```

    *To (This Project):*
    ```kotlin
    val motionEventFingerprint = fingerprint {
        methodMatcher { addInvoke { name = "setTranslationY" } }
    }
    ```

4.  **Matching Specific Class Types or Defining Classes:**
    When an upstream `custom` block primarily checks `classDef.type` (the type of the matched class) or `method.definingClass` (the class defining the matched method), this translates to a `classMatcher` in this project. The `classMatcher` directly specifies the target class descriptor.

    *From (Upstream Example):*
    ```kotlin
    // Upstream: Using custom to check classDef.type
    fingerprint {
        custom { _, classDef ->
            classDef.type == "Lcom/example/SomeClass;"
        }
        // other matchers...
    }

    // Upstream: Using custom to check method.definingClass
    fingerprint {
        custom { method, _ ->
            method.definingClass == "Lcom/example/AnotherClass;"
        }
        // other method matchers...
    }
    ```
    *To (This Project's Fingerprints.kt Example):*
    ```kotlin
    // This Project: Using classMatcher for classDef.type
    fingerprint {
        classMatcher { descriptor = "Lcom/example/SomeClass;" }
        // methodMatcher { ... } // if needed for method properties
    }

    // This Project: Using classMatcher for method.definingClass
    fingerprint {
        // Targets methods within Lcom/example/AnotherClass;
        classMatcher { descriptor = "Lcom/example/AnotherClass;" }
        methodMatcher {
            // specific method properties, e.g., name = "targetMethod"
        }
    }
    ```
5.  **Porting Complex `custom` Logic or Chained Lookups with Direct Finders:**
    For intricate upstream fingerprints with complex `custom` logic or chained lookups not easily mapped to standard matchers, this project uses direct finder functions (e.g., `findMethodDirect`, `findClassDirect`) from `FingerprintCompat.kt`. This approach combines DexKit's efficient initial filtering with the power of Kotlin's collection processing for subsequent, more granular refinement.

    *From (Upstream Example with complex `custom` logic):*
    ```kotlin
    internal val complexCustomFingerprint = fingerprint {
        returns("Lcom/example/ReturnType;")
        custom { method, _ ->
            method.name.startsWith("get") &&
            method.parameterTypes.size == 1 &&
            method.parameterTypes.first() == "Lcom/example/ParameterType;" &&
            method.definingClass == "Lcom/example/HostClass;"
            // ... potentially more complex conditions
        }
    }
    ```
    *To (This Project using `findMethodDirect`):*
    ```kotlin
    val complexCustomFingerprint = findMethodDirect {
        // Initial, broader filtering with DexKit matchers
        findMethod {
            matcher {
                returns("Lcom/example/ReturnType;")
                declaredClass { descriptor = "Lcom/example/HostClass;" }
                // Other simple matchers convertible from the original custom block
            }
        }
        // Refine results using Kotlin's collection functions for complex logic
        .filter { methodData -> methodData.name.startsWith("get") }
        .single { methodData -> // Assuming a unique result after all filters
            methodData.paramTypes.size == 1 &&
            methodData.paramTypes.firstOrNull()?.descriptor == "Lcom/example/ParameterType;"
            // ... other Kotlin-based checks
        }
    }
    ```
    This allows leveraging DexKit for initial efficient filtering, then applying precise Kotlin logic to the narrowed-down candidates.

### Extension Modules

As per ReVanced Patcher documentation:
> Instead of involving many abstract changes in one patch or writing entire methods or classes in a patch, you can write code in extensions.

This project shares extension code with the upstream project, located at `./morphe-patches/extensions` (backed by `./morphe-patches-library`). Upstream organizes extensions into separate modules (e.g., `./morphe-patches/extensions/<appAlias>/src/main/java/app/morphe/extension/<appAlias>`). Modifications to shared extensions and other code under `morphe-patches` or `morphe-patches-library` are not allowed; adapt integration hooks in `app/` instead.

## Unit Testing

Refer to [FingerprintsKtTest.kt](app/src/test/java/io/github/nexalloy/FingerprintsKtTest.kt) for testing examples.

For running tests, place necessary APKs into the `./app/binaries/` directory. APK filenames should be prefixed with their respective package names (e.g., `com.example.app-1.0.0.apk`).
