# Moving to morphe-patches 2.4.0

Status: **not done.** `main` stays on `morphe-patches` `0bf33df` (1.49.0-dev.4) and
`morphe-patches-library` `d360188` (2.0.2-dev.1). This file records what the jump actually costs so
nobody re-derives it.

The attempted bump is commit `6b3232c3`, reverted in `3bbaf4bd`. Upstream moved from 2026-10-24 to
2026-11-28, and it is not a fast-forward: the `nexalloy` branch was rewritten, so the old pin is no
longer an ancestor of the new tip (`ceaf273`). The diff between the two is 2561 files.

## What is fine

- All 151 `app.morphe.extension.*` imports still resolve. `ResourceUtils` and the innertube protobufs
  moved from the per-app trees into `shared-youtube` and `morphe-patches-library`, but the class and
  message names are unchanged.
- The five files excluded from compilation on purpose still exist upstream.
- Every `sourceSets` directory and both proto directories still exist.

## What breaks

`./gradlew :app:compileDebugKotlin` against the new pins fails with **26 errors across 12 files**,
all in the YouTube glue:

| File | Errors | Cause |
| --- | --- | --- |
| `morphe/youtube/video/quality/RememberVideoQualityPatch.kt` | 5 | `cpn`, `userSelectedQualityIndex` params added; `Optional` generic tightened |
| `morphe/youtube/interaction/channelsearch/ChannelSearchPatch.kt` | 5 | `getSearchHint` removed; search call now needs `channelId`, `query`, `Activity` |
| `morphe/youtube/misc/playercontrols/LegacyPlayerControlsPatch.kt` | 4 | `allowModernPlayerLayoutFlags` gone from `insertLiteralOverride` |
| `morphe/youtube/layout/flyout/FlyoutPatch.kt` | 2 | `resetVideoMarkedAsForKids`, `onCommentsLoaded` removed |
| `morphe/youtube/layout/buttons/action/HideVideoActionButtonsPatch.kt` | 2 | `onLazilyConvertedElementLoaded`, `onSingleColumnWatchNextResultsLoaded` removed |
| `morphe/youtube/interaction/downloads/DownloadsPatch.kt` | 2 | `setPlayerHeaders` removed; `saveStoryboards` param added |
| `morphe/youtube/video/information/VideoInformationPatch.kt` | 1 | `VideoQualityProxy` must now implement `patch_getFormatIds()` |
| `morphe/youtube/misc/fix/videoactionbar/RestoreOldVideoActionBarPatch.kt` | 1 | `getVideoActionBarAppVersionOverride` removed |
| `morphe/youtube/layout/buttons/navigation/NavigationBarPatch.kt` | 1 | `setKeyboardMarginRemoved` removed |
| `morphe/youtube/interaction/swipecontrols/SwipeControlsPatch.kt` | 1 | `hookActivity` removed |
| `morphe/shared/misc/litho/relayout/LithoRelayoutPatch.kt` | 1 | `LithoViewInterface` gained abstract `patch_getComponentTree()` |
| `morphe/shared/misc/litho/filter/LithoFilterPatch.kt` | 1 | `setProtoBuffer` removed |

Java compilation never ran, so there may be more behind these.

## A second blocker found later

The bump also breaks resource compilation, independent of any Kotlin:

```
app/build/generated/res/generateStringsDebug/values-zh-rCN/strings.xml:2525:2:
Multiple substitutions specified in non-positional format of string resource
string/morphe_ghost_play_history_subtitle_size
```

`GenerateStringsTask` copies the extensions' translated strings into the module, and 2.4.0 ships a
`zh-rCN` translation of that string with several `%s`-style placeholders that AAPT2 refuses without
positional indices (`%1$s`). The string does not exist in 1.49.0-dev.4, so this only appears after
the bump. Any port will have to either fix the translation upstream or skip it in the strings task.


## Why this is a port, not a bump

Three of these cannot be fixed by renaming a call:

1. **`LithoFilterPatch.setProtoBuffer` is gone.** Upstream dropped the "hand the raw protobuf buffer
   to the extension" path entirely and now filters through
   `isFiltered(ContextInterface, element, …)`. The code here that hooks
   `ProtobufBufferReferenceFingerprint` and pushes a `ByteBuffer` into the extension has no upstream
   equivalent; it needs rewriting against the new filter entry point.

2. **`DownloadsPatch.setPlayerHeaders` is gone.** The download path here primes the player headers
   through it. Upstream now exposes `downloadVideo`, `downloadVideoWithoutAppButton`,
   `offlinePlaylistEndpointOnClick` and nothing for headers.

3. **`LithoViewInterface.patch_getComponentTree()` is abstract, and upstream satisfies it by
   injecting a field-getter straight into the host class's bytecode**
   (`addPatchInterface(EXTENSION_LITHO_VIEW_INTERFACE, "patch_getComponentTree", treeField)` in
   `patches/.../litho/relayout/LithoRelayoutPatch.kt`). This repository implements the interface with
   a Kotlin proxy object instead, so it has to either reproduce that bytecode injection or return
   `null` and lose the async-relayout path.

## The blocker that decides it

YouTube is not installed on the test device — only Instagram, Facebook and Zalo are. The 26 errors are
all in YouTube glue, so a port could be compile-checked but **not** verified. Every previous
migration in this repository was signed off against `forkalloy-report.txt` on a real build of the
target app, and a patch that reports success while doing nothing is the exact failure this project
tries to avoid. Porting 31 YouTube patches blind would be guessing, not building.

## If it is picked up

1. Branch off `3bbaf4bd`, re-apply `6b3232c3`.
2. Install YouTube on the device and capture a baseline report first
   (`/data/data/com.google.android.youtube/files/forkalloy-report.txt`), so the port has something to
   compare against.
3. Work file by file, bottom-up: the two litho files first, because everything else builds on them.
4. Re-run `:app:compileDebugKotlin` after each file — the first pass had 26 errors but Java compile
   had not started, so the true count is unknown.
5. Verify with the fingerprint gate (`Actions -> Fingerprint Gate`) and a real device report, not just
   a green build.

## Reproducing the build locally

The exact failure was produced without Android Studio:

```bash
sdkmanager --channel=3 "platforms;android-37.0" "build-tools;37.0.0" \
  "ndk;27.2.12479018" "cmake;3.22.1"
ln -s $ANDROID_HOME/platforms/android-37.0 $ANDROID_HOME/platforms/android-37
printf 'sdk.dir=%s\n' "$ANDROID_HOME" > local.properties
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-arm64 ./gradlew :app:compileDebugKotlin
```

`compileSdk = 37` wants a directory named `android-37`, but the SDK package installs as
`android-37.0`; the symlink is required.
