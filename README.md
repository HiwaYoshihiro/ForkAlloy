# ForkAlloy

An LSPosed module that hooks installed Android apps at runtime and removes ads, telemetry and
privacy-hostile behaviour. Nothing is re-signed or repackaged: the module attaches to the target
app's process and rewrites behaviour in memory, so the host app keeps working, keeps updating and
keeps its own signature.

208 patches across 18 apps. The deepest sets are Instagram (42), YouTube (31), TikTok (28), Zalo
(27), Facebook (24) and Messenger (14) — including things most modules do not ship: Zalo call
recording and ghost mode, Instagram ghost mode, TikTok ghost mode, and download buttons that know
about DASH, JXL and carousels.

- **Package** `io.github.hiwayoshihiro.forkalloy`
- **Min Android** 12 (API 31) — the settings app needs it
- **Target / compile** API 37
- **Framework** LSPosed / libxposed, module API 101
- **Build** JDK 21, Android SDK Platform 37, NDK 27.2 + CMake 3.22.1
- **License** GPL-3.0 (the vendored Glasmio copy keeps its own Apache-2.0)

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

## The settings app

ForkAlloy does not ship a settings list. It ships a full iOS 27 Liquid Glass application, built on a
vendored copy of [Glasmio](https://github.com/NEORUAA/Glasmio): a shared backdrop is recorded from
the rendered page, then bent through real-time shader refraction, so the bar, cards and sheets behave
like physical glass instead of drawing a translucent rectangle.

- **Four tabs plus search** — Apps, Materials, Module, About, and a floating Search orb that can
  detach into its own glass button.
- **Apps** — segmented All / Installed filter, list or 2–3 column grid, real launcher icons, installed
  version, patch count per app, pull to refresh.
- **App page** — pinned glass header, collapsing large title with progressive blur, an All / On / Off
  filter, and a patch menu built as a Liquid Menu. Each patch is a switch with its description. The
  App Details sheet reports the package, installed version, enabled count, dex loader and LSPosed
  connection, and links straight to the system app-info screen.
- **Materials** — Standard, Regular Glass and Clear Glass applied live across the app, an Adaptive
  Glass playground you drag through light and shade, and samples of the four navigation materials.
- **Module** — theme, surface material, Adaptive Glass, Separate Search Button, HDR Effects, Reduce
  Transparency, hide the launcher icon, update check.
- **Search** — matches app names, package names, patch names and patch descriptions, then jumps into
  the app page with the matching patch highlighted.
- **Navigation** — iOS push/pop with interactive edge-swipe back, morphing header buttons, bottom
  sheets, and the Liquid Glass tab bar with its lifted lens.

Glass is GPU work: every glass surface samples a recorded backdrop through a refraction shader. The
default **Standard** surface keeps the canvas flat and only uses glass for the navigation bar and the
hero card. If the animations stutter on a weaker GPU, **Module → Reduce Transparency** replaces live
blur and refraction with flat opaque surfaces — the layout and every control stay exactly the same.
The wallpaper behind Regular and Clear is generated once per light/dark appearance and cached, not
redrawn per frame.

UI preferences are separate from patch toggles. They live in the `forkalloy-ui` shared preferences
file and never touch the module's patch store.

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

`glasmio-glass` compiles `liquid_menu_sdf.cpp` through CMake, so the build needs an NDK 27 or newer
and CMake 3.22.1:

```bash
sdkmanager "ndk;27.2.12479018" "cmake;3.22.1"
```

`glasmio-glass/build.gradle.kts` scans `$ANDROID_HOME/ndk` and uses the highest installed 27+ NDK, so
an existing newer NDK is fine; the pinned 27.2.12479018 is only the fallback.

`morphe-patches` and `morphe-patches-library` are submodules supplying shared extension code. A
plain `git clone` without `--recurse-submodules` will not configure. Glasmio is **not** a submodule:
it is vendored under `third_party/glasmio` so the UI can be fixed in-tree.

## Versioning

`gradle.properties` holds the single source of truth:

```properties
forkalloy.versionCode=217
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
ForkAlloy 2.0.217 (…)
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

**The UI is a dependency, not a skin.** Glasmio is vendored, pinned and built from source in this
repository. A Compose or Material bump cannot silently change how the glass looks, and a rendering
bug can be fixed here instead of waiting for an upstream release.

**Glass has a floor.** The expensive part of the UI is not the layout, it is recording the backdrop
and running refraction over it. Anything that increases the number of live glass surfaces increases
frame time on the same GPU, so the default surface keeps glass on the bar and the hero card and
everything else opaque. The Reduce Transparency switch is the supported way to give a slow device the
same app with none of the per-frame shader work.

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
└── activity/                # settings app
    ├── SettingsActivity.kt          # tabs, navigation, search, Materials studio
    ├── PatchEditorScreen.kt         # per-app patch list, sheets, menus
    ├── AppPatchSettingsActivity.kt  # single-app entry for deep links
    ├── ForkAlloyGlassTheme.kt       # theme tokens and the icon resolver
    ├── GlassBackdrop.kt             # generated silk wallpaper, cached per appearance
    └── GlassPrefs.kt                # UI preferences, kept apart from patch toggles

app/src/test/java/io/github/nexalloy/
└── FingerprintsKtTest.kt    # fingerprint gate

third_party/glasmio/         # vendored Glasmio (upstream 7a2ef85, Apache-2.0)
├── glasmio-core/            # theme, typography, spacing, safe area
├── glasmio-glass/           # backdrop capture, refraction, liquid menus (native SDF kernel)
├── glasmio-ui/              # grouped lists, sheets, menus, switches
├── glasmio-scaffold/        # navigation scaffold, header motion, floating search
├── glasmio-preference/      # preference row built on the glass surfaces
└── glasmio-icons/           # SF Symbols resolver and bundled artwork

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
- **[NEORUAA / Glasmio](https://github.com/NEORUAA/Glasmio)** — the iOS 27 Liquid Glass recreation the
  whole settings app is built on, vendored under `third_party/glasmio` at upstream `7a2ef85`
  (Apache-2.0). Backdrop hosting, the navigation scaffold, grouped lists, Liquid Menus, bottom
  sheets, the floating navigation bar, the preference rows and the SF Symbols catalog are all
  Glasmio's.
- **[Kyant](https://github.com/Kyant0)** — `AndroidLiquidGlass` (the refraction math, backdrop
  capture and magnifier optics Glasmio adapts), and `Capsule` + `Shapes`, the continuous-corner
  primitives the glass is drawn with.
- **Calvin Liang** — [Reorderable](https://github.com/Calvin-LL/Reorderable), drag reordering.
- **Miuix** — display-cutout safe-area repair and overscroll behaviour.
- **AndroidX / Google** — Compose, Material, lifecycle, activity, and the vector icon fallbacks.

Glasmio's own notices — including the Apache-2.0 text and the per-file attributions — ship with the
code at
[`third_party/glasmio/THIRD_PARTY_NOTICES.md`](third_party/glasmio/THIRD_PARTY_NOTICES.md) and
[`third_party/glasmio/licenses/`](third_party/glasmio/licenses/). Apple's iOS 27 design library is a
visual reference only; no Apple fonts are bundled, and the Apple-owned artwork Glasmio ships in its
demo is not redistributed here.

**Framework**
- **[LSPosed](https://github.com/LSPosed/LSPosed)** and **libxposed** — the hooking framework and the
  API this module compiles against.

**Iconography**
- Apple's SF Symbols codepoints, as catalogued by Glasmio. The font itself is not distributed here.

**Fork maintenance**
- **HiwaYoshihiro** — the fork itself: new module identity, CI, the Glasmio settings rebuild
  (navigation architecture, Materials studio, silk wallpaper, patch editor), and the fingerprint work
  for Instagram, Threads, Facebook, TikTok and X.

### A note on attribution

The Zalo download patch in this repository was written for SexAlloy on 2026-10-25. It was later
copied into an unrelated fork without credit. The evidence dossier — commit objects, byte
comparisons, APK marker tables, timestamps — is preserved at
[`docs/ATTRIBUTION.md`](docs/ATTRIBUTION.md). Credit is not optional here; it is the reason that
file exists.

## License

GPL-3.0. See [`LICENSE`](LICENSE). Forks inherit it. The vendored `third_party/glasmio` tree remains
Apache-2.0, with its notices preserved.
