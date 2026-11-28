# ForkAlloy

An LSPosed module that hooks installed Android apps at runtime and removes ads, telemetry, and
privacy-hostile behaviour — plus a set of Zalo-specific patches (download, call recording, ghost
mode, ad blocking) that most modules do not ship.

No APK is re-signed or modified. The module attaches to the target app's process and rewrites
behaviour in memory, so the host app keeps working, keeps updating, and keeps its signature.

- **Package** `io.github.hiwayoshihiro.forkalloy`
- **Min Android** 8.1 (API 27)
- **Framework** LSPosed / libxposed API 101
- **License** GPL-3.0

## Lineage

ForkAlloy is a fork of [`gnadgnaoh/SexAlloy`](https://github.com/gnadgnaoh/SexAlloy), which is
itself a fork of [`NexAlloy/NexAlloy`](https://github.com/NexAlloy/NexAlloy). Upstream patch
sources are ReVanced and Morphe.

The Zalo download patch in this repository was written for SexAlloy on 2026-10-25. It was later
copied into an unrelated fork without credit. The full evidence dossier — commit objects, byte
comparisons, APK marker tables, timestamps — is preserved at
[`docs/ATTRIBUTION.md`](docs/ATTRIBUTION.md).

## Supported apps

| App | Package |
|---|---|
| Zalo | `com.zing.zalo` |
| YouTube | `com.google.android.youtube` |
| YT Music | `com.google.android.apps.youtube.music` |
| Reddit | `com.reddit.frontpage` |
| Google Photos | `com.google.android.apps.photos` |
| Photomath | `com.microblink.photomath` |
| Instagram | `com.instagram.android` |
| Threads | `com.instagram.barcelona` |
| Strava | `com.strava` |
| AllTrails | `com.alltrails.alltrails` |
| Proton VPN | `ch.protonvpn.android` |
| SoundCloud | `com.soundcloud.android` |
| Facebook | `com.facebook.katana` |
| Messenger | `com.facebook.orca` |
| Google Discover | `com.google.android.googlequicksearchbox` |
| Twitter / X | `com.twitter.android` |
| Gmail | `com.google.android.gm` |
| TikTok | `com.zhiliaoapp.musically` |
| TikTok (Asia) | `com.ss.android.ugc.trill` |

## Zalo patches

27 patches, defined in
[`revanced/zalo/ZaloHook.kt`](app/src/main/java/io/github/nexalloy/revanced/zalo/ZaloHook.kt).

**Ads and tracking**

- Hide feed Z Instant ads
- Hide message Z Instant ads
- Skip feed ad binding
- Filter feed ads
- Hide story ads
- Hide short video ads
- Disable sponsored placements
- Disable Adtima ad requests
- Disable Adtima video ad requests
- Disable ad tracking
- Disable Adtima offline ads and tracking
- Opt out of Adtima ad tracking
- Remove Adtima Google networks

**Telemetry**

- Disable Crashlytics
- Disable analytics database
- Disable Firebase Analytics
- Disable advertising ID

**Privacy**

- Block seen status
- Block typing status
- See online status while hidden
- View recalled messages
- View stories anonymously

**Media**

- Download photos, videos and story media (JXL-aware, original quality)
- Prefer original photo quality
- Keep expired media accessible
- Enable Drive photo backup

**Calls**

- Auto-record calls

## Install

1. Root the device and install [LSPosed](https://github.com/LSPosed/LSPosed), or use LSPatch for a
   non-root setup.
2. Install the module APK from the
   [releases page](https://github.com/HiwaYoshihiro/ForkAlloy/releases).
3. Enable the module in LSPosed Manager.
4. Open **ForkAlloy** from the launcher, pick the target app, and select the patches you want.
5. Force stop the target app so the hook applies.

Settings live in the module's own activity. Per-app patch toggles are stored under
`/data/data/<target>/shared_prefs` via the module's settings provider.

### Migrating from NexAlloy or SexAlloy

The application id changed to `io.github.hiwayoshihiro.forkalloy`, so ForkAlloy installs
**alongside** the older module instead of replacing it. That also means the two can run at once and
fight over the same hooks. Uninstall or disable the old module first, then re-select your patch
toggles in ForkAlloy — settings do not carry across.

## Build

Requirements: JDK 17, Android SDK Platform 37, NDK not needed.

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

Submodules `morphe-patches` and `morphe-patches-library` supply shared extension code. A plain
`git clone` without `--recurse-submodules` will not configure.

## Versioning

`gradle.properties` holds the single source of truth:

```properties
forkalloy.versionCode=200
```

`versionName` is derived as `2.0.<versionCode>`. The update checker inside the app polls
`HiwaYoshihiro/ForkAlloy` releases and compares `versionCode`, so the number must only ever go up.

To cut a release: **Actions → Release → Run workflow**. It bumps `versionCode`, commits, tags
`2.0.<new>`, builds signed, verifies the signature with `apksigner`, and publishes the APK.

Requires one repository secret, `KEYSTORE_BASE64` (`base64 -w0 key.jks`), plus
`KEYSTORE_PASSWORD` and `KEYSTORE_ALIAS`.

## Keeping fingerprints alive

Every patch locates its target by *fingerprint* — a DexKit query over the host app's dex files
looking for specific strings, signatures, or call patterns. When the host app updates, a
fingerprint can stop matching and the patch silently does nothing.

The repository ships a gate for that:

**Actions → Fingerprint Gate → Run workflow**, with a direct URL to the APK and its version label.
The job downloads the APK into `app/binaries/`, runs the fingerprint test suite against it, and
uploads `build/reports/fingerprints/*.json` with one entry per fingerprint: `matched`,
`unvalidated`, or `failed`.

To run it locally:

```bash
mkdir -p app/binaries
cp /path/to/Zalo-<version>.apk app/binaries/com.zing.zalo-<version>.apk
./gradlew testDebugUnitTest --tests 'io.github.nexalloy.FingerprintsKtTest'
cat app/build/reports/fingerprints/testDebugUnitTest.json
```

Filenames must start with the target package name — that is how the runner picks the fingerprint
set.

When a fingerprint breaks, edit only the relevant `Fingerprints.kt` first. Nine times out of ten
the app renamed a method or a string; the patch logic itself is fine. Only touch the patch body
when the app's data model actually changed shape.

## Repository layout

```
app/src/main/java/io/github/nexalloy/
├── MainHook.kt              # libxposed entry point
├── PatchExecutor.kt         # runs patches, owns DexKit lifecycle
├── AppPatchInfo.kt          # package -> patch array registry
├── morphe/                  # DexKit fingerprint DSL + compat layer
├── revanced/zalo/           # 27 Zalo patches, 10 Fingerprints.kt sets
└── activity/                # settings UI

app/src/test/java/io/github/nexalloy/
└── FingerprintsKtTest.kt    # fingerprint gate

morphe-patches/              # submodule: ReVanced/Morphe extension sources
morphe-patches-library/      # submodule: shared extension library
docs/ATTRIBUTION.md          # Zalo download code provenance dossier
```

`DEVELOPMENT.md` documents the patch conventions and how to port an upstream ReVanced fingerprint
to this project's DexKit matchers.

## Contributing

Open an issue with the target app version, the patch name, and the fingerprint report entry that
failed. A logcat around the hook failure helps. Pull requests should include the regenerated
fingerprint report.

## Credits

NexAlloy / ChsBuffer for the module architecture and the original patch set. gnadgnaoh for
SexAlloy and the Zalo work. ReVanced and Morphe for the upstream patches and extension code.
LSPosed and libxposed for the framework.

## License

GPL-3.0. See [`LICENSE`](LICENSE).
