# ForkAlloy

An LSPosed module that hooks installed Android apps at runtime and removes ads, telemetry and
privacy-hostile behaviour. Nothing is re-signed or repackaged: the module attaches to the target
app's process and rewrites behaviour in memory, so the host app keeps working, keeps updating and
keeps its own signature.

238 patches across 19 apps. The deepest sets are Instagram (42), YouTube (31), Zalo (29), TikTok
(28), Facebook (24) and Messenger (14) — including things most modules do not ship: Zalo call recording, bubble chat and ghost mode, Instagram ghost mode, TikTok ghost mode, and download buttons that know
about DASH, JXL and carousels.

- **Package** `io.github.hiwayoshihiro.forkalloy`
- **Min Android** 12 (API 31) — the settings app needs it
- **Target / compile** API 37
- **Framework** LSPosed / libxposed, module API 102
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

ForkAlloy does not ship a settings list, and it no longer ships one look. There are two whole UI
stacks, switchable at runtime in **Module → UI style**:

- **Miuix** (default) — HyperOS / Aster & KernelSU aesthetic on
  [Miuix](https://github.com/compose-miuix-ui/miuix), bundled with HarmonyOS Sans. Two home layouts:
  *Aster Panorama* (left vertical clock and dock rail under a full-bleed hero card) and
  *KernelSU Classic* (status dashboard plus bottom navigation). No shader work, so it holds a full
  120 Hz frame on the reference device.
- **Liquid Glass** — the iOS 27 recreation built on a vendored copy of
  [Glasmio](https://github.com/NEORUAA/Glasmio). A shared backdrop is recorded from the rendered
  page and bent through real-time shader refraction, so the bar, cards and sheets behave like
  physical glass instead of drawing a translucent rectangle. Costs GPU time; see the note below.

Both share the same patch list, the same remote store and the same search.

What is true for either style:

- **Apps** — segmented All / Installed filter, list or grid, real launcher icons, installed
  version, patch count per app, pull to refresh.
- **App page** — pinned header with a collapsing large title, an All / On / Off filter, and a patch
  menu. Each patch is a switch with its description. The App Details sheet reports the package,
  installed version, enabled count, dex loader and LSPosed connection, and links straight to the
  system app-info screen. The same screen is reachable as a standalone activity for deep links.
- **Materials** — Liquid Glass only: Standard, Regular Glass and Clear Glass applied live across the
  app, an Adaptive Glass playground you drag through light and shade, and samples of the four
  navigation materials.
- **Module** — UI style, home layout, font, accent, theme, surface material, performance mode
  (Auto / Quality / Lite), Adaptive Glass, Separate Search Button, HDR Effects, Reduce Transparency,
  hide the launcher icon, update check.
- **Search** — matches app names, package names, patch names and patch descriptions, then jumps into
  the app page with the matching patch highlighted.
- **Navigation** — iOS push/pop with interactive edge-swipe back under Liquid Glass, morphing header
  buttons, bottom sheets and the Liquid Glass tab bar with its lifted lens.

Glass is GPU work: every glass surface samples a recorded backdrop through a refraction shader. On a
1440×3200 120 Hz panel the measured cost of a scroll is p50 5 ms under Miuix and p50 14 ms under
Liquid Glass; the 120 Hz budget is 8.3 ms, so only Miuix holds a full frame there. Three ways down:

1. **Module → UI style → Miuix.** No shader work at all.
2. **Module → Performance mode → Lite.** Disables live blur, shaders and the wallpaper while
   keeping the Liquid Glass layout. Measured at p50 8 ms on the same device.
3. **Module → Reduce Transparency.** Flat opaque surfaces, same controls, no per-frame shader.

`Auto` picks Lite on its own for low-RAM devices and under Battery Saver. The wallpaper behind
Regular and Clear is generated once per light/dark appearance at display resolution and cached, not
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
forkalloy.versionCode=221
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
ForkAlloy 2.0.221 (…)
target : com.instagram.android 457.0.0.55.73 (386314341)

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
frame time on the same GPU. That is why Liquid Glass is a style you choose rather than the only
style, why Performance mode exists on top of it, and why the wallpaper is rasterized once per
appearance at display resolution instead of being re-recorded per frame.

**A report that flatters itself is worse than no report.** Counting a switched-off patch as applied
makes the one number everyone reads meaningless, so the report separates applied, enabled and total,
and lists the switched-off ones by name.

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
    ├── SettingsActivity.kt          # Liquid Glass shell: tabs, navigation, search, Materials
    ├── MiuixUiScreen.kt             # Miuix shell: Aster Panorama and KernelSU Classic layouts
    ├── ForkAlloyUiComponents.kt     # shared cards, rows and badges used by both shells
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
- **[NEORUAA / Glasmio](https://github.com/NEORUAA/Glasmio)** — the iOS 27 Liquid Glass recreation one
  of the two settings shells is built on, vendored under `third_party/glasmio` at upstream `7a2ef85`
  (Apache-2.0). Backdrop hosting, the navigation scaffold, grouped lists, Liquid Menus, bottom
  sheets, the floating navigation bar, the preference rows and the SF Symbols catalog are all
  Glasmio's.
- **[Miuix](https://github.com/compose-miuix-ui/miuix)** — the HyperOS / Miuix component set the
  default settings shell is built on, plus the display-cutout safe-area repair and overscroll
  behaviour adapted alongside it (Apache-2.0).
- **HarmonyOS Sans** — the bundled UI font. Huawei retains copyright; it is redistributed under the
  terms the HarmonyOS Sans release carries, not under this project's GPL.
- **[Kyant](https://github.com/Kyant0)** — `AndroidLiquidGlass` (the refraction math, backdrop
  capture and magnifier optics Glasmio adapts), and `Capsule` + `Shapes`, the continuous-corner
  primitives the glass is drawn with.
- **Calvin Liang** — [Reorderable](https://github.com/Calvin-LL/Reorderable), drag reordering.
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
