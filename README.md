# ForkAlloy

An LSPosed module that hooks installed Android apps at runtime and removes ads, telemetry and
privacy-hostile behaviour. Nothing is re-signed or repackaged: the module attaches to the target
app's process and rewrites behaviour in memory, so the host app keeps working, keeps updating and
keeps its own signature.

208 patches across 18 apps. The deepest sets are Instagram (42), YouTube (32), TikTok (28), Zalo
(27), Facebook (24) and Messenger (14) — including things most modules do not ship: Zalo call
recording and ghost mode, Instagram ghost mode, TikTok ghost mode, and download buttons that know
about DASH, JXL and carousels.

- **Package** `io.github.hiwayoshihiro.forkalloy`
- **Min Android** 12 (API 31) — the settings UI needs it
- **Target / compile** API 37
- **Framework** LSPosed / libxposed API 101
- **Build** JDK 21, Android SDK Platform 37, no NDK
- **License** GPL-3.0

## What it does

| Area | Applied to |
|---|---|
| Ad blocking | Zalo, YouTube, YT Music, Reddit, Google Photos, Discover, Instagram, Threads, Facebook, Messenger, X, TikTok, SoundCloud, Proton VPN, AllTrails, Photomath, Strava, Gmail |
| Telemetry and analytics blocking | Zalo, YouTube, Instagram, Facebook, TikTok, Discover |
| Ghost mode (no seen, typing, view-once, screenshot notice) | Zalo, Instagram, Facebook, TikTok |
| Downloads (video, audio, photo, stories, reels, voice notes) | Zalo, Instagram, Threads, Facebook, YouTube, TikTok, X, SoundCloud |
| Time stamps on posts and stories | Instagram |
| Premium / upsell removal | X, TikTok, Proton VPN, SoundCloud |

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

./gradlew assembleDebug     # app/build/outputs/apk/debug/
./gradlew assembleRelease   # app/build/outputs/apk/release/
```

Without `signing.properties` the release task still produces an APK, just unsigned — it will not
install.

`morphe-patches` and `morphe-patches-library` are submodules supplying shared extension code. A
plain `git clone` without `--recurse-submodules` will not configure.

## Versioning

`gradle.properties` holds the single source of truth:

```properties
forkalloy.versionCode=214
```

`versionName` is derived as `2.0.<versionCode>`. The in-app update checker compares `versionCode`
against the latest release, so the number only ever goes up.

To cut a release: **Actions → Release → Run workflow**. It bumps `versionCode`, builds signed,
verifies with `apksigner`, commits the bump, tags `2.0.<new>` and publishes the APK. Requires the
repository secrets `KEYSTORE_BASE64` (`base64 -w0 key.jks`), `KEYSTORE_PASSWORD` and
`KEYSTORE_ALIAS`.

Every push to `main` also runs **Android CI**, which builds debug and release and uploads both.

## Keeping fingerprints alive

Every patch finds its target by *fingerprint* — a DexKit query over the host app's dex looking for
strings, signatures or call shapes. When the host updates, a fingerprint can stop matching and the
patch does nothing.

The module reports this itself. After a target app starts, it writes
`/data/data/<target>/files/forkalloy-report.txt`:

```
ForkAlloy 2.0.214 (…)
target : com.instagram.android 457.0.0.55.73 (386314341)

applied: 41 / 42
  FAILED  Show a reel's exact time

why each patch aborted:
  Show a reel's exact time -> Reel captions are drawn by Compose in this build …

hook misses on this build:
  none
```

That file is the only usable diagnostics channel on a device where logcat is unavailable, so it
records *why* a patch aborted and which individual hooks failed inside patches that otherwise
applied.

To check a whole fingerprint set before shipping:

**Actions → Fingerprint Gate → Run workflow** with a direct APK URL and a label. The job downloads
into `app/binaries/`, runs the suite and uploads `build/reports/fingerprints/*.json` with one entry
per fingerprint: `matched`, `unvalidated` or `failed`.

Locally:

```bash
mkdir -p app/binaries
cp /path/to/Zalo-<version>.apk app/binaries/com.zing.zalo-<version>.apk
./gradlew testDebugUnitTest --tests 'io.github.nexalloy.FingerprintsKtTest'
cat app/build/reports/fingerprints/testDebugUnitTest.json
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

## Repository layout

```
app/src/main/java/io/github/nexalloy/
├── MainHook.kt              # libxposed entry point
├── PatchExecutor.kt         # runs patches, owns DexKit lifecycle, layer() and hook failures
├── AppPatchInfo.kt          # package -> patch array registry
├── morphe/                  # DexKit fingerprint DSL, YouTube, YT Music, Reddit, X, TikTok, Discover
├── revanced/                # Instagram, Threads, Facebook, Messenger, Zalo, Photos, Strava, Photomath
├── hoodles/morphe/          # AllTrails, Proton VPN
├── mrxsin/                  # Gmail
├── v4n1x/                   # SoundCloud
└── activity/                # settings UI (Compose + Glasmio)

app/src/test/java/io/github/nexalloy/
└── FingerprintsKtTest.kt    # fingerprint gate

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
- **[NEORUAA / Glasmio](https://github.com/NEORUAA/Glasmio)** — the iOS 27 Liquid Glass Compose
  recreation the whole settings screen is built on. Backdrop hosting, grouped lists, the floating
  navigation bar and the SF Symbols catalog are all Glasmio's.
- **kyant** — `capsule` and `shapes`, the continuous-corner primitives Glasmio draws with.

**Framework**
- **[LSPosed](https://github.com/LSPosed/LSPosed)** and **libxposed** — the hooking framework and the
  API this module compiles against.

**Iconography**
- Apple's SF Symbols codepoints, as catalogued by Glasmio. The font itself is not distributed here.

**Fork maintenance**
- **HiwaYoshihiro** — the fork itself: new module identity, CI, the Glasmio settings rebuild, and the
  fingerprint work for Instagram, Threads, Facebook, TikTok and X.

### A note on attribution

The Zalo download patch in this repository was written for SexAlloy on 2026-10-25. It was later
copied into an unrelated fork without credit. The evidence dossier — commit objects, byte
comparisons, APK marker tables, timestamps — is preserved at
[`docs/ATTRIBUTION.md`](docs/ATTRIBUTION.md). Credit is not optional here; it is the reason that
file exists.

## License

GPL-3.0. See [`LICENSE`](LICENSE). Forks inherit it.
