# ForkAlloy

[![Android CI](https://github.com/HiwaYoshihiro/ForkAlloy/actions/workflows/android.yml/badge.svg)](https://github.com/HiwaYoshihiro/ForkAlloy/actions/workflows/android.yml)
[![Latest release](https://img.shields.io/github/v/release/HiwaYoshihiro/ForkAlloy?label=APK)](https://github.com/HiwaYoshihiro/ForkAlloy/releases/latest)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

ForkAlloy is an Android app and LSPosed module for choosing how individual apps behave. You can adjust YouTube playback, clean up shared links, or customize what appears in a feed. The module applies your choices in memory when an app starts. The original APK keeps its signature and update channel.

**[Download the latest APK](https://github.com/HiwaYoshihiro/ForkAlloy/releases/latest)** · [Set up](#set-up) · [Troubleshooting](#troubleshooting) · [Build and test](#build-and-test) · [Report an issue](https://github.com/HiwaYoshihiro/ForkAlloy/issues/new)

<p align="center">
  <img src="docs/screenshots/home.png" alt="Home with module status and installed app count" width="30%">
  <img src="docs/screenshots/apps.png" alt="Apps with installed versions and patch counts" width="30%">
  <img src="docs/screenshots/search.png" alt="Searching YouTube captions finds the Auto captions patch" width="30%">
</p>

These screenshots show **Preview Mode** on Android 15. You can browse the catalog and search without LSPosed. Applying patches requires an active module.

## Set up

You need a rooted **Android 12 or newer** device with an ARM64 or ARMv7 processor and an active LSPosed installation that supports the modern libxposed API. The [module manifest](app/src/main/resources/META-INF/xposed/module.prop) declares API 101. The project builds against libxposed 102.

1. Install the ForkAlloy APK from [GitHub Releases](https://github.com/HiwaYoshihiro/ForkAlloy/releases). The package name is `io.github.hiwayoshihiro.forkalloy`.
2. In LSPosed Manager, enable **ForkAlloy** and select the apps you want it to run in. This selection is the module’s **scope**.
3. Open ForkAlloy and check the connection status on **Home**. Go to **Apps**, select an installed app, and review its patch switches.
4. Save any work in the affected app, then force stop and reopen it. Repeat this step whenever you change its patches.

> [!TIP]
> Start with one app and one change. If a feature behaves unexpectedly, switch that patch off and restart the app to isolate the cause.

### Updates and migration

Install a newer official APK over your current release, then restart the affected apps. ForkAlloy can check GitHub for new releases. You can turn off automatic checks in **Settings**.

If you used NexAlloy or SexAlloy, disable the previous module before enabling ForkAlloy. The modules have different package names and can load into the same process. Select your apps and patches again after migrating.

## Explore the manager

Use [Theme studio](docs/themes/README.md) to customize the floating dock, page backgrounds, fonts, music and Home shortcuts. Start with the [Dusk example](docs/themes/dusk.json).

| Task | Where to go |
| --- | --- |
| Find a patch | Use **Search** with an app name, package name, or feature. Try `YouTube captions` or `YouTube phụ đề`. Vietnamese search also accepts unaccented text. |
| Review enabled patches | Open an app under **Apps** and filter its patch list by **On** or **Off**. You can preview apps that aren’t installed. |
| Customize the interface | In **Settings**, choose a theme, accent color, and typeface. **Wallpaper** stores separate light and dark images with zoom, position, blur, and dimming controls. |
| Reduce rendering work | Choose **Settings → Rendering Mode → Lite**. This reduces transparency and hides your wallpaper without deleting it. |
| Back up settings | While connected to LSPosed, open **Settings → Backup & Diagnostics** and export a JSON backup. Restoring replaces the included preferences. Keep a current backup before importing another one. |

### Supported apps

The table covers 27 app families across 28 Android packages. TikTok and TikTok Asia share a patch set. Features vary by app and version.

| Category | Apps |
| --- | --- |
| Video and audio | YouTube, YouTube Music, Netflix, Spotify, SoundCloud, Shazam |
| Social and messaging | Instagram, Threads, Facebook, Messenger, Reddit, TikTok, X, Zalo, Pinterest |
| Google apps | Discover, Gboard, Gmail, Google Photos |
| Tools and services | Amazon Shopping, Canva, ChatGPT, Photomath, Proton VPN, Speedtest |
| Fitness and outdoors | AllTrails, Strava |

Another [48 packages](app/src/main/java/io/github/nexalloy/CommunityWindowApps.kt) have opt-in screen timeout and screen capture controls. Grok, Discord, CapCut and Shopee Vietnam also support limiting AppsFlyer events without a completion listener. CapCut and AliExpress can suppress explicit Firebase Analytics events. Twitch can suppress manual Crashlytics logs and non-fatal reports. These controls cover specific SDK calls. Other telemetry may still be sent.

Additional opt-in controls are available for WPS Office promotion cards, Claude screenshots, GitHub analytics and Copilot, Drive storage promotions and scanning, Translate suggestions, Maps sign-in prompts, CamScanner ad containers, Weibo feeds, WhatsApp typing indicators, Shopee updates, Auto Clicker analytics, Twitch crash reporting and Steam Store pages. Steam's options apply to the embedded store website. Support depends on the installed app version and the controls it uses.

Additional opt-in controls include [AliExpress, Apple Music and Calculator](app/src/main/java/io/github/nexalloy/community/ported/media/MediaPatches.kt), [Chrome, Google News and Home](app/src/main/java/io/github/nexalloy/community/ported/google/GooglePatches.kt), and [DeepSeek, Grok and Discord](app/src/main/java/io/github/nexalloy/community/ported/social/SocialPatches.kt). Bitwarden can use the system UI font. Xiaomi Calendar and Media Editor have controls for usage statistics and push registration respectively. View filters only affect matching Android views. Discord's external browser option applies to HTTP(S) links launched through Android Custom Tabs.

Claude can clear its embedded Sentry ingest DSN, Google Translate can keep Clearcut log events on its no-upload branch, and Twitch can disable Comscore audience and streaming measurement in addition to its crash-reporting controls. These options cover the named SDK methods in the inspected builds; they do not block unrelated telemetry.

See the [community patch coverage notes](docs/community-ports.md) for version limitations, partial ports and local checks.

The [Morphe community catalog](https://morphe-patches.software/#apps) was used to identify package names. ForkAlloy lists only the runtime controls it implements. Select individual packages in LSPosed and enable the controls you want. Keeping the screen awake increases battery use, especially on a launcher.

See the [app registry](app/src/main/java/io/github/nexalloy/AppPatchInfo.kt) for patch sets and the [scope list](app/src/main/resources/META-INF/xposed/scope.list) for exact package names. A target app update can move or remove the code a patch relies on. Check the specific behavior you use after updating.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| ForkAlloy stays in **Preview Mode** | Confirm that LSPosed is running and the module is enabled. Reopen ForkAlloy before editing settings. |
| A switch has no effect | Check the app’s package in LSPosed scope, then force stop and reopen that app. Verify the installed version in **Apps**. |
| An app crashes on launch | Remove that app from the module scope and restart it. Check for another module targeting the same feature before re-enabling patches. |
| No report appears | Launch the target app once. In **Settings → Backup & Diagnostics → Diagnostics & Hook Report**, check its process and scope. Reading private reports requires root access. |

Each target writes `forkalloy-report.txt` and `forkalloy-diagnostics.json` to its private `files/` directory. For example, **39 applied / 39 enabled / 42 total** means all 39 enabled patches initialized and three were switched off. A patch can still miss an optional feature or fail later during use. Check the failed patches, degraded layers, and hook misses alongside the actual symptom.

When [opening an issue](https://github.com/HiwaYoshihiro/ForkAlloy/issues/new), include the Android, LSPosed, ForkAlloy, and target app versions, the patch name, steps to reproduce, and the relevant report lines. Redact personal data and account identifiers. Keep APKs and full settings backups out of public reports.

## Build and test

Install **JDK 21** and **Android SDK Platform 37.2**. Set `ANDROID_HOME` to the SDK directory or configure `sdk.dir` in `local.properties`. Use the Gradle wrapper included in the repository.

```sh
git clone --recurse-submodules https://github.com/HiwaYoshihiro/ForkAlloy.git
cd ForkAlloy
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

On Windows, use `.\gradlew.bat` in place of `./gradlew`. For an existing checkout, run `git submodule update --init --recursive` to fetch the pinned Morphe sources.

| Gradle task | Purpose |
| --- | --- |
| `:app:assembleDebug` | Build the debug APK in `app/build/outputs/apk/debug/`. |
| `:app:assembleDev` | Exercise release runtime settings and fingerprint caching without R8. |
| `:app:assembleRelease` | Build the R8-optimized APK in `app/build/outputs/apk/release/`. |
| `:app:testReleaseUnitTest` | Run the release unit tests used by [Android CI](.github/workflows/android.yml). |

Dev and release builds are unsigned unless you supply a local `signing.properties` file. See the [signing configuration](app/build.gradle.kts) for the required keys. Android requires a matching signing certificate for in-place updates. Use a separate test device if your local build and installed release have different signatures.

### Verify app compatibility

A fingerprint describes a method, class, or field a patch needs. The fingerprint suite runs against locally supplied APKs. Without input APKs, the default unit test run skips this suite.

1. Put an original APK in `app/binaries/`. Start the filename with its package name, for example `com.google.android.youtube-21.49.127.apk`.
2. Run the suite with required inputs enabled.

   ```sh
   ./gradlew :app:testDebugUnitTest -Pfingerprints=true --tests io.github.nexalloy.FingerprintsKtTest
   ```

3. Inspect `app/build/reports/fingerprints/testDebugUnitTest.json`. Confirm the expected APK and version appear, then review matched members, skips, and failures. A base APK may omit code delivered in separate splits.
4. Verify the changed feature on a device. A successful match only confirms that the lookup resolved.

For a pull request, include the affected versions, a short summary of the test results, and the behavior you verified. See the [development guide](DEVELOPMENT.md) for patch conventions and the [release workflow](.github/workflows/release.yml) for versioning and publication.

## Credits and license

[HiwaYoshihiro](https://github.com/HiwaYoshihiro) maintains ForkAlloy, a fork of [gnadgnaoh/SexAlloy](https://github.com/gnadgnaoh/SexAlloy) based on [NexAlloy](https://github.com/NexAlloy/NexAlloy). Thanks to ChsBuffer and NexAlloy for the module architecture and original patches, and to gnadgnaoh for the Zalo work. See the [attribution record](docs/ATTRIBUTION.md).

- **Runtime** — [LSPosed](https://github.com/LSPosed/LSPosed), [libxposed](https://github.com/libxposed), and [DexKit](https://github.com/NexAlloy/DexKit).
- **Patches and extensions** — [ReVanced](https://github.com/ReVanced), [Morphe](https://morphe.software), and the [pinned extension sources](.gitmodules).
- **Manager** — AndroidX and Jetpack Compose, [Glasmio](https://github.com/NEORUAA/Glasmio) (Apache-2.0), and Huawei’s HarmonyOS Sans. The dock and tab behavior are adapted from [KernelSU](https://github.com/tiann/KernelSU/tree/6f02d30148555d8bed2ac4a2da8e8063013bfa59/manager/app/src/main/java/me/weishu/kernelsu/ui) (GPL-3.0). KernelSU credits the Apache-2.0 `IosLiquidGlassNavigationBar` example from [compose-miuix-ui](https://github.com/compose-miuix-ui/miuix). Earlier manager designs drew inspiration from [Aster](https://github.com/LyraVoid/Aster).

ForkAlloy is licensed under the [GNU General Public License v3.0](LICENSE). Third-party dependencies and bundled fonts retain their respective licenses.
