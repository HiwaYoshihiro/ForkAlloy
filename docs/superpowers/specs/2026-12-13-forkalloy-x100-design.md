# ForkAlloy x100 Architecture & Upgrade Design

Date: 2026-12-13
Baseline commit: `379c9c5b` (`main`), `morphe-patches` `882946816` (`v2.6.0-dev.7`), `morphe-patches-library` `341dcfb` (`v2.3.4`)

## Intent & Scope

Transform ForkAlloy across all four layers into a fast-building, release-safe, debuggable, and resilient LSPosed module covering 28 target apps without disrupting the CI release key (`433d28ee`) or modifying upstream submodules directly.

### Non-Goals
- Do not modify files inside git submodules (`morphe-patches`, `morphe-patches-library`); consume their clean `origin/nexalloy` revisions.
- Do not overwrite the user's release-signed install on `c35212cb` (`io.github.hiwayoshihiro.forkalloy`) with unsigned/debug APKs.
- Do not rewrite ~500 working per-app patches off the existing `PatchExecutor` / `FingerprintCompat` DSL all at once.

---

## Wave 1: Build Speed, R8 Safety, Asset Alignment, CI & Repo Hygiene

### Goals
Cut incremental and release/R8 build latency, eliminate R8 stripping hazards, recover `lint` enforcement, stop shipping unreachable assets, and remove repo/CI clutter.

### Design
1. **Gradle Module Decoupling**:
   - Extract `:morphe-extensions` (`com.android.library`, owns `com.google.protobuf` + `morphe-patches` & `morphe-patches-library` extensions, `compileOnly(project(":stub"))`, **no** `kotlin-compose`). Confirmed zero `*.R` imports in upstream extensions. Enables parallel build and skips recompiling 26 `.proto` packages + ~150 Java extension classes during normal `:app` edits.
   - Align `:stub` Java compatibility explicitly to `JavaVersion.VERSION_21` and remove stale commented paths (`stub/build.gradle.kts`, `settings.gradle.kts` legacy repo/dependencies cleanup).
   - Separate `:patches` (`com.android.library`, **no** `kotlin-compose`, holds 28 patch packages + engine + `DexSource`/`AppPatchInfo` + patch resources) vs `:app` (Android application, `kotlin-compose`, Miuix UI, `MainHook`, `AndroidManifest.xml`, `scope.list`) if clean; pass build metadata via immutable `ForkAlloyBuildMeta` rather than reverse-depending on `:app`'s `BuildConfig`.
2. **Task & Daemon Build Speed**:
   - Annotate `GenerateStringsTask` and `CopyResourcesTask` with `@CacheableTask` and proper `@PathSensitive(PathSensitivity.RELATIVE)` inputs so Gradle build cache hits cleanly across branches/variants.
   - Sync `androidResources.localeFilters` dynamically with `shippedLocales` (derived mapping `vi-rVN -> vi`, `in-rID -> in`, etc.) so every bundled translation JSON is actually resolvable via `R.string.morphe_translations_file` (eliminating ~1.64 MB of dead unresolvable assets if slimmed, or making all selected locales actually work).
   - Tune `gradle.properties`: `-Xmx6144m -XX:+UseParallelGC` on this 12-core / 16 GB host, `org.gradle.vfs.watch=true`, `kotlin.incremental.useClasspathSnapshot=true`.
   - Pass `inputs.property("fingerprintsRequired", ...)` on `Test` tasks; drop leftover `debugImplementation(kotlin("reflect"))` (`8405bf59`).
3. **R8 & ProGuard Correctness (`app/proguard-rules.pro`)**:
   - Replace `-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }` (retaining 27k+ unused protobuf/innertube seeds) with `-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }` so `RawMessageInfo` reflection stays intact while R8 shrinks unused proto messages/builders.
   - Scope `(Context, AttributeSet)`, zero-arg `Drawable`, and zero-arg `Fragment` keep rules strictly to `app.morphe.extension.**`.
   - Remove `-assumenosideeffects class app.morphe.extension.shared.settings.* { public <init>(...); }`.
   - Keep `Utils.getPatchesReleaseVersion()` and all `app.morphe.extension.** { public static boolean isPatchIncluded(); }`.
   - Audit and verify `isShrinkResources = true` (protecting dynamically looked-up resources via `res/raw/keep.xml`).
4. **Lint, CI & Repo Cleanup**:
   - Delete duplicate overriding `lint { checkReleaseBuilds = false }` block and merge duplicate `packaging` blocks; fix `NewApi` (`MorpheCreditsDialog` or safe guard) / `DuplicateCreateDexKit`.
   - Remove dead `.github/android.yml` & `.github/release.yml` outside `.github/workflows/`.
   - Fix `.github/workflows/release.yml` (`testReleaseUnitTest`, pass `-PcommitHash`/`-PcommitDate`, handle `ci-apk` sync) and `.github/workflows/fingerprint.yml` (`testReleaseUnitTest`).
   - Archive/prune `19.4 MB` `docs/evidence/` media clutter (`demo-2026-10-25.mp4` + old PNGs) and refresh `README.md`, `DEVELOPMENT.md`, and `.github/ISSUE_TEMPLATE/*`.

---

## Wave 2: Core Hook & DexKit Engine Reliability

### Goals
Eliminate multi-process contention, cold-start UI/Chromium penalties, cache collisions/poisoning, background-thread UI crashes, and silent hook misses.

### Design
1. **Process-Role Gating (`MainHook.kt`, `AppPatchInfo.kt`)**:
   - Add `allowedProcesses` / `hookMainProcessOnly` metadata (default: main process `processName == param.packageName` only, with explicit secondary-process opt-in where needed). Prevents `:push` / `:webview` / `:remote` child processes from running duplicate DexKit scans, overwriting `forkalloy-report.txt`, and racing on preferences.
2. **Cold-Start & UI Overlay Safety (`PatchExecutor.kt`, `InitializationProgress.kt`)**:
   - Replace eager `WebView(activity).destroy()` in `ExtensionResourceHook` with a lazy one-shot `WebView` constructor hook (`after`) that re-injects `addModuleAssets()` only when a host process actually instantiates a `WebView`, saving Chromium startup memory/CPU on normal launches.
   - Harden `InitializationProgress`: keep `Dialog` UI safely off-exception-crash (`Throwable` catch on `Choreographer.releaseInstance()` fallback, zero crash on missing hidden APIs, synchronized `closed` checks around `dialog.show()`/`dismiss()`, initialize safely only when needed).
   - Wire `HiddenApiBypass.addHiddenApiExemptions("L")` defensively where needed on supported API levels.
3. **Thread-Safe Versioned Cache & Bridge Lifecycle (`SharedPrefCache`, `PatchExecutor.kt`)**:
   - Back `SharedPrefCache` with `ConcurrentHashMap<String, String>` and track per-key dirty updates/removals (removing destructive `edit.clear()` + full rewrite).
   - Key cache ID with `"${hostPackageInfo.longVersionCode}-${hostPackageInfo.lastUpdateTime}-${moduleMeta.versionCode}-${moduleMeta.patchVersion}-${moduleMeta.commitHash}-${moduleApkStamp}"` and do not write XML under debug builds when cache is disabled.
   - Disambiguate fingerprint cache keys to eliminate `KProperty0.name` / anonymous `Fingerprint` collisions; keep `DexKitCacheBridge.idleTimeoutMillis = 30_000L` during patch execution.
   - Record negative cache (`"miss:*"`) **only** for deterministic `NoResultException` / `NonUniqueResultException`, never for transient bridge-closed or context exceptions.
   - Install a process-wide delegating cache wrapper in `DexKitCacheBridge.init` so multiple `PatchExecutor` executions never crash on `"can only be called once"`.
   - Replace `FacebookAdHelpers.kt` dead `XSharedPreferences` and `ScreenAnswer.kt` / `StorySaveNumbers.kt` standalone `DexKitBridge.create` threads with cached executor queries.
4. **Hook Isolation & Honest Diagnostics (`Helper.kt`, `PatchExecutor.kt`)**:
   - Isolate each binding inside `ScopedMemberDispatcher` with `runCatching` and run `afterHookedMethod` in reverse order (`lastIndex downTo 0`).
   - Route `Fingerprint.hookMethod`, `dexMethodList`, `layer(...)` failures, and DexKit telemetry (`cacheHits`, `cacheMisses`, `scanDurationMs`) directly into `hookMisses`, `degradedLayers`, and structured `forkalloy-report.json` + `forkalloy-report.txt`.
   - Fix `ExtensionClassLoading.kt` hook registration guards (`runCatching`), removing dead `SDK_INT >= Q` branches under `minSdk 31`, and check `androidx.fragment.app.FragmentFactory` compatibility where needed.

---

## Wave 3: Manager UI, `XposedService` Scope/Diagnostics, Backup & Polish

### Goals
Turn ForkAlloy Manager into an honest, resilient, LSPosed-aware control center with zero state loss, config portability, and complete i18n/accessibility polish.

### Design
1. **`XposedService` Live Scope & Framework Integration (`SettingApplication.kt`, `MiuixUiScreen.kt`)**:
   - Expose `frameworkName`, `frameworkVersion`, `apiVersion`, `scope`, `runningTargets`, and actions (`requestScope`, `removeScope`) via `SettingApplication`.
   - Show true module health on Home (Active + X/28 in-scope + Y running vs Needs Scope Setup), per-app `In Scope` / `Running` badges, and a one-tap **Request LSPosed Scope** button on out-of-scope installed apps.
   - Add a **Launch App** button on installed app detail screens.
2. **Diagnostics Dashboard & Config Backup/Restore**:
   - Add an in-app **Diagnostics & Logs** sheet/view inspecting `XposedService` targets, installed app versions vs module metadata, optional rooted one-tap fetch of `/data/data/<pkg>/files/forkalloy-report.txt` (`su` check with graceful fallback), and Share/Copy diagnostics report.
   - Add **Backup & Restore Configuration (JSON via SAF)**: export/import remote preferences (`xposed.getRemotePreferences(pkg)`) across all 28 apps plus `GlassPrefs` UI preferences with validation summary.
3. **Lifecycle, Preview Mode & Search/Detail Fixes**:
   - Migrate `subRoute`, `modifiedPackages`, sheet/dialog states in `ForkAlloyMiuixRoot` to `rememberSaveable`.
   - Fix un-dismissible pending restart banner in `MiuixPatchDetailScreen`.
   - Enforce honest **Preview Mode** (`service == null`): show preview notice and disable/guard mutating toggles instead of faking `"Changes saved"`.
   - Expose `"Disable auto update check"` (`disable_auto_check_update`) in `MiuixSettingsTab`, respect it in `UpdateChecker.autoCheckUpdate()`, remove Activity leak (`Utils.setContext`), and localize update dialogs.
   - Pin search bar in `MiuixAppsTab`, remove silent 30-item truncation, respect `Installed` filter & `gridLayout` during search, persist `catalogSort` (`InstalledFirst`/`Alphabetical`/`MostPatches`), allow inspecting all patches regardless of description length, fix `highlightPatch` scroll timing & visual highlight, and fix `AppPatchSettingsActivity` packageName matching.
4. **Aster Wallpaper, Performance, Accessibility & Parity**:
   - Include `widthPx`/`heightPx`/`lowMemory` in `ForkAlloyWallpaper` & `ForkAlloyBlurredWallpaper` `produceState` keys; mark custom cropped bitmaps properly; fix `.fillMaxHeight(1.28f)` range issue; eliminate theme-change window flash; keep `AppIconCache`/`ForkAlloyWallpaperCache` across transient `TRIM_MEMORY_UI_HIDDEN`; hide Panorama-only Rendering Mode when Classic is active; replace blocking frame-by-frame rail `.layout` measurement jitter; add `Role.Switch`, 48dp touch targets, `displayCutout` & `ime` insets; translate missing `xp_strings.xml` + hardcoded labels across `en` / `vi` / `zh-rCN`.

---

## Wave 4: Upstream `morphe-patches` (`v2.6.0-dev.11`) & 28-App Hardening

### Goals
Sync upstream fixes/features cleanly, resolve fragile heuristics and perf hotspots across the 28-app fleet, and expand automated test verification.

### Design
1. **Submodule Upgrade**: Advance `morphe-patches` -> `6aa589f2d` (`v2.6.0-dev.11`) and `morphe-patches-library` -> `d29c803` (`v2.4.1`). Update `DownloadsPatch.inAppDownloadButtonOnClick`, `SettingsPatch` / `NavigationBarPatch`, and `CopyResourcesTask` / `GenerateStringsTask` inputs; port top YouTube (`Ambient` perf, `Captions` OOM, search filter bar, `Hide status bar 21.49+`, `Disable vertical swiping`, `Hide You button`, `DeArrow` unblur, background playback fix) and YouTube Music (`Casting`, `RememberShuffleState`, `AlbumShuffle`) / Reddit improvements.
2. **Cross-Suite Hardening**:
   - Fix Instagram tracking regex stripping non-tracking query params and unify link sanitization via a shared URL-preserving helper.
   - Unify duplicated screenshot unlock (`FLAG_SECURE`) logic across Meta/TikTok patches.
   - Cache reflected `Field` lookups in `SpotifyPatches` (`ConcurrentHashMap<Class<*>, Field>`).
   - Fix lexicographic version string comparison in `morphe/reddit/misc/version/VersionCheckPatch.kt`.
3. **Test Suite Expansion**:
   - Generalize `FingerprintsKtTest.kt` & `FingerprintTestReport.kt` beyond the 4 legacy packages (`youtube`, `music`, `reddit`, `zalo`) and support all `Fingerprint` / `*Fingerprints.kt` sources cleanly.
   - Verify against all device-pulled APKs from `c35212cb` (`YouTube`, `YT Music`, `Instagram`, `Threads`, `Messenger`, `Gmail`, `Twitter`, `Gboard`).
   - Add fast always-on JVM unit tests for `SharedPrefCache`, `ScopedMemberDispatcher`, `UpdateChecker`, `VersionCompare`, `SanitizeTracking`, and `GlassPrefs`/config backup serialization.
