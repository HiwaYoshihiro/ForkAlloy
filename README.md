# ForkAlloy

An LSPosed module that hooks installed Android apps at runtime and removes ads, telemetry and
privacy-hostile behaviour. Nothing is re-signed or repackaged: the module attaches to the target
app's process and rewrites behaviour in memory, so the host app keeps working, keeps updating and
keeps its own signature.

245 registered patch entries across 27 app families (28 target packages; TikTok and TikTok Asia share 27 patches). The deepest sets are Instagram (42), YouTube (35), Zalo (29), TikTok (27), Facebook (24), Messenger (14), YT Music (9), Twitter/X (9), Spotify (9) and Gmail (7) — including features rarely shipped together in a single runtime module: Zalo call recording, bubble chat and ghost mode, Instagram ghost mode, download buttons supporting DASH, JXL and carousels, and unified `FLAG_SECURE` / URL-sanitizer hooks.

- **Package** `io.github.hiwayoshihiro.forkalloy`
- **Min Android** 12 (API 31) — the settings app needs it
- **Target / compile** API 37 / 37.2
- **Framework** LSPosed / libxposed, module API 102
- **Build** JDK 21, Android SDK Platform 37.2
- **License** GPL-3.0

## What it does

| Area | Applied to |
|---|---|
| Ad blocking | Zalo, YouTube, YT Music, Reddit, Google Photos, Discover, Instagram, Threads, Facebook, Messenger, X, TikTok, SoundCloud, Spotify, ChatGPT, Amazon Shopping, Pinterest, Speedtest, Proton VPN, AllTrails, Photomath, Strava, Gmail |
| Telemetry and analytics blocking | Zalo, YouTube, Instagram, Facebook, TikTok, Discover, Spotify, Pinterest, Speedtest, Shazam, Gmail |
| Ghost mode (no seen, typing, view-once, screenshot notice) | Zalo, Instagram, Facebook, Messenger, TikTok, Gboard |
| Downloads (video, audio, photo, stories, reels, voice notes) | Zalo, Instagram, Threads, Facebook, Messenger, YouTube, TikTok, X, SoundCloud, Canva |
| Time stamps on posts and stories | Instagram |
| Premium / upsell / player UX | X, TikTok, Proton VPN, SoundCloud, Spotify, ChatGPT, Netflix, Amazon Shopping, AllTrails, Photomath, Strava, Gmail |

## Install

1. Root the device and install [LSPosed](https://github.com/LSPosed/LSPosed), or use LSPatch for a
   non-root setup.
2. Install the module APK from the
   [releases page](https://github.com/HiwaYoshihiro/ForkAlloy/releases).
3. Enable the module in LSPosed Manager and pick the target apps.
4. Open **ForkAlloy**, tap an app, choose patches.
5. Force stop the target app so the hooks apply.

Per-app patch toggles live in the target app's shared preferences, written through the module's
settings provider. They survive updates of both the module and the target.

### Migrating from NexAlloy or SexAlloy

The application id changed, so ForkAlloy installs **alongside** the older module instead of
replacing it — which also means the two can run at once and fight over the same hooks. Uninstall or
disable the old one first, then re-select your patches; toggles do not carry across.

## The settings app

ForkAlloy uses [Glasmio](https://github.com/NEORUAA/Glasmio) for its Compose interface.
Home, Apps and Settings share one floating navigation bar. Tap the separate search button
to find an app or patch. Previous layout preferences no longer select a different interface.

Open **Settings → Wallpaper** to select a local image. Light and dark images save their
zoom, position, blur and dimming separately. Lite mode hides the wallpaper without deleting it.

What it includes:

- **Apps** — All / Installed / Available filters, list or 2-column grid, real launcher icons,
  installed version, patch count per app, persisted sort mode, direct app launch, and inline search.
  Combine app or package names with patch keywords in any order, e.g. `spotify playlist ads`.
  Results follow the selected app filter and sort order. Search also recognizes Vietnamese
  keywords with or without accents, including `quảng cáo`, `tải xuống`, `theo dõi`, `hình ảnh`,
  `thông báo`, `phụ đề` and `liên kết`.
- **App page** — title bar, patch counts, All / On / Off patch filter, inline
  patch search, bulk actions (Enable All / Disable All / Restore Defaults) with confirmation
  dialogs, App Details sheet, Preview Mode for uninstalled targets, inline root hook reports,
  and direct link to system App Info. Also reachable as a standalone activity for deep links.
- **Settings** — local wallpaper picker, Typography (HarmonyOS Sans or System), Theme,
  Accent Color, Rendering Mode (Auto / Lite / Full Quality), catalog layout, Installed First toggle,
  hide launcher icon, localized update checker (with toggle), and **Backup & Diagnostics** (lossless
  JSON config backup/restore, live `libxposed` scope & running target inspection, and root log viewer).
  Connect to LSPosed before exporting or importing preferences. The importer accepts up to
  4,194,304 characters and validates known preference entries before writing. If a write fails,
  it attempts to restore earlier values. A disconnected service can prevent rollback.
- **Localizations** — full manager parity for English, Vietnamese (`vi`), and Simplified Chinese (`zh-rCN`).

`Auto` picks Lite mode automatically on low-RAM devices and under Battery Saver, disabling the
wallpaper and reducing transparency to limit GPU work. UI preferences live
in the `forkalloy-ui` shared preferences file and never touch the module's remote patch store.

## Build

```bash
git clone --recurse-submodules https://github.com/HiwaYoshihiro/ForkAlloy.git
cd ForkAlloy

# optional, for a signed release build
keytool -genkeypair -v -keystore key.jks -alias forkalloy \
  -keyalg RSA -keysize 4096 -validity 10000

cat > signing.properties <<'EOF'
KEYSTORE_PASSWORD=yourpassword
KEYSTORE_ALIAS=forkalloy
KEYSTORE_ALIAS_PASSWORD=yourpassword
KEYSTORE_FILE=../key.jks
EOF

./gradlew assembleDev       # app/build/outputs/apk/dev/ (release flags without R8)
./gradlew assembleRelease   # app/build/outputs/apk/release/
```

Without `signing.properties` the release task still produces an APK, just unsigned — it will not
install.

`morphe-patches` and `morphe-patches-library` are submodules supplying shared extension code, and
`:morphe-protos` pre-compiles generated protobuf sources as a separate Gradle library module. A
plain `git clone` without `--recurse-submodules` will not configure.

## Versioning

`gradle.properties` holds the single source of truth:

```properties
forkalloy.versionCode=230
```

`versionName` is derived as `2.0.<versionCode>`. The in-app update checker compares `versionCode`
against the latest release, so the number only ever goes up.

To cut a release: **Actions → Release → Run workflow**. It bumps `versionCode`, builds signed,
verifies with `apksigner`, commits the bump, tags `2.0.<new>` and publishes the APK. Requires the
repository secrets `KEYSTORE_BASE64` (`base64 -w0 key.jks`), `KEYSTORE_PASSWORD` and
`KEYSTORE_ALIAS`.

Every push to `main` also runs **Android CI** (`testReleaseUnitTest assembleRelease`) and updates
the `ci-apk` branch with the release APK.

## Keeping fingerprints alive

Every patch finds its target by *fingerprint* — a DexKit query over the host app's dex looking for
strings, signatures or call shapes. When the host updates, a fingerprint can stop matching and the
patch does nothing.

The module reports this itself. After a target app starts, it writes
`/data/data/<target>/files/forkalloy-report.txt`:

```
ForkAlloy 2.0.230 (…)
target : com.instagram.android 458.0.0.58.163 (…)

applied: 39 / 39 enabled / 42 total
  ok       Hide ads
  …
  FAILED   Show a reel's exact time

switched off in ForkAlloy, so not applied (2):
  off      Hide boosted Reels
  off      Hide paid partnership Reels

why each patch aborted:
  Show a reel's exact time -> Reel captions are drawn by Compose in this build …

hook misses on this build:
  none
```

That file is the only usable diagnostics channel on a device where logcat is unavailable, so it
records *why* a patch aborted and which individual hooks failed inside patches that otherwise
applied.

The three numbers on the `applied:` line mean different things on purpose. `applied` counts patches
that ran and returned without throwing. `enabled` is that plus anything that failed. `total` is every
patch registered for the app. A patch switched off in the UI is listed as `off` and never counted as
applied — earlier builds folded it into the applied total, so a report could read `42 / 42` for a
build where most switches were off and nothing had run.

To check a whole fingerprint set before shipping:

**Actions → Fingerprint Gate → Run workflow** with a direct APK URL and a label. The job downloads
into `app/binaries/`, runs the suite and uploads `build/reports/fingerprints/*.json` with one entry
per fingerprint: `matched`, `unvalidated` or `failed`.

Locally:

```bash
mkdir -p app/binaries
cp /path/to/Zalo-<version>.apk app/binaries/com.zing.zalo-<version>.apk
./gradlew testReleaseUnitTest -Pfingerprints=true --tests 'io.github.nexalloy.FingerprintsKtTest'
cat app/build/reports/fingerprints/testReleaseUnitTest.json
```

Filenames must start with the target package name — that is how the runner picks the set.

When a fingerprint breaks, fix only the `Fingerprints.kt`. Nine times out of ten the app renamed a
method or moved a string; the patch logic is fine. Touch the patch body only when the data model
actually changed shape.

## Design notes

**Patches degrade, they do not abort.** `PatchExecutor.layer()` catches a failure per layer, so one
dead anchor costs only that layer. Where a patch has several independent surfaces — TikTok ghost
mode, X's link unwrapping, Facebook's affiliate hiding — each surface installs on its own and the
patch only fails when none of them land. A patch that reports success while doing nothing is worse
than one that fails loudly, so patches which cannot work call `error()` with the reason.

**Hook results are type-checked.** Handing a method a value it cannot accept throws inside the host
app, where it looks like the app crashed on its own. `setResultChecked` refuses a value the method
cannot take and leaves a line in the report instead.

**Nothing is hooked by obfuscated name when a shape will do.** Compose components are found by the
shape of their call rather than by source-information strings, because Meta and ByteDance delete
those on every rewrite.

**A report that flatters itself is worse than no report.** Counting a switched-off patch as applied
makes the one number everyone reads meaningless, so the report separates applied, enabled and total,
and lists the switched-off ones by name.

## Repository layout

```
app/src/main/java/io/github/nexalloy/
├── MainHook.kt              # libxposed entry point & lazy per-app patch dispatch
├── Helper.kt                # ScopedMemberDispatcher, scoped hooks, reflection helpers
├── PatchExecutor.kt         # runs patches, owns DexKit cache/lifecycle, layer() & hook telemetry
├── AppPatchInfo.kt          # lazy package -> patch array & allowedProcesses registry
├── common/UpdateChecker.kt  # GitHub release update check & semver tag parsing
├── morphe/                  # DexKit fingerprint DSL, YouTube, YT Music, Reddit, X, TikTok, Discover
├── revanced/                # Meta, Zalo, Photos, Strava, Photomath + shared WindowFlagSecureHook/UrlSanitizer
├── community/               # Spotify, ChatGPT, Netflix, Amazon, Pinterest, Canva, Speedtest, Shazam, Gboard
├── hoodles/morphe/          # AllTrails, Proton VPN
├── mrxsin/                  # Gmail
├── v4n1x/                   # SoundCloud
└── activity/                # Glasmio settings manager & libxposed service tools
    ├── SettingApplication.kt        # libxposed service listener, scope & API 102 target snapshot
    ├── SettingsActivity.kt          # main activity hosting Glasmio theme & lifecycle
    ├── ManagerScreen.kt             # Navigation, Apps, Patch Detail and Settings
    ├── Dashboard.kt                 # Glasmio home tiles and status
    ├── ManagerControls.kt           # Glasmio rows, sheets, alerts and search
    ├── GlassDock.kt                 # Glasmio navigation and search
    ├── CatalogSearch.kt             # normalized app and patch index, Vietnamese keywords
    ├── BackupAndDiagnostics.kt      # lossless JSON config backup/restore & root report collector
    ├── ManagerDiagnosticsSheet.kt     # Diagnostics sheet UI & inline root hook report card
    ├── ForkAlloyUiComponents.kt     # shared catalog sorting, icon/version caches & badges
    ├── AppPatchSettingsActivity.kt  # single-app entry for deep links
    ├── ForkAlloyGlassTheme.kt       # Glasmio theme & HarmonyOS Sans typography
    ├── GlassBackdrop.kt             # Local image wallpaper cache
    └── GlassPrefs.kt                # UI preferences, kept apart from patch toggles

app/src/test/java/io/github/nexalloy/
└── FingerprintsKtTest.kt    # multi-APK fingerprint gate (skips Meta compressed-DEX base APKs)

morphe-protos/               # compiled shared YouTube/Morphe protobuf messages (isolates Java compile from :app)
stub/                        # Android / framework compileOnly stubs
morphe-patches/              # submodule: ReVanced/Morphe extension sources
morphe-patches-library/      # submodule: shared extension library
docs/                        # attribution dossier, fingerprint audits, runtime reports
```

`DEVELOPMENT.md` documents patch conventions and how to port an upstream ReVanced fingerprint to
this project's DexKit matchers.

## Contributing

Open an issue with the target app version, the patch name, and the matching entry from
`forkalloy-report.txt`. Pull requests should include the regenerated fingerprint report.

## Credits

ForkAlloy is a fork of [gnadgnaoh/SexAlloy](https://github.com/gnadgnaoh/SexAlloy), itself a fork of
[NexAlloy/NexAlloy](https://github.com/NexAlloy/NexAlloy). Everything below is somebody else's work
that this project is built on.

**Module architecture and original patch set**
- **NexAlloy / ChsBuffer** — the module skeleton, the patch registry, the DexKit fingerprint layer
  and the original patch set this fork inherited.

**Zalo work**
- **gnadgnaoh** — SexAlloy, and the Zalo patch family that came with it.

**Upstream patches and extension code**
- **[ReVanced](https://github.com/ReVanced)** — the patch ideas and the extension APIs many patches
  call into.
- **[Morphe](https://morphe.software)** — the patch framework and the shared extension library
  consumed here as submodules.

**Settings UI**
- **[Glasmio](https://github.com/NEORUAA/Glasmio)** — navigation, Liquid Glass, controls,
  preferences and symbols (Apache-2.0).
- **[Aster](https://github.com/LyraVoid/Aster)** & **[KernelSU](https://github.com/tiann/KernelSU)** —
  inspiration for earlier versions of the manager.
- **HarmonyOS Sans** — the bundled UI font. Huawei retains copyright; it is redistributed under the
  terms the HarmonyOS Sans release carries, not under this project's GPL.
- **AndroidX / Google** — Compose, lifecycle and activity.

**Framework**
- **[LSPosed](https://github.com/LSPosed/LSPosed)** and **libxposed** — the hooking framework and the
  API this module compiles against.

**Fork maintenance**
- **HiwaYoshihiro** — the fork itself: new module identity, CI, the Miuix settings rebuild
  (Liquid Glass, Aster Panorama & KernelSU Classic layouts, HarmonyOS Sans, patch editor), and the fingerprint
  work for Instagram, Threads, Facebook, TikTok and X.

### A note on attribution

The Zalo download patch in this repository was written for SexAlloy on 2026-10-25. It was later
copied into an unrelated fork without credit. The evidence dossier — commit objects, byte
comparisons, APK marker tables, timestamps — is preserved at
[`docs/ATTRIBUTION.md`](docs/ATTRIBUTION.md). Credit is not optional here; it is the reason that
file exists.

## License

GPL-3.0. See [`LICENSE`](LICENSE). Forks inherit it.
