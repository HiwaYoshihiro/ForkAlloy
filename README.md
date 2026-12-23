# ForkAlloy

[![Android CI](https://github.com/HiwaYoshihiro/ForkAlloy/actions/workflows/android.yml/badge.svg)](https://github.com/HiwaYoshihiro/ForkAlloy/actions/workflows/android.yml)
[![Latest release](https://img.shields.io/github/v/release/HiwaYoshihiro/ForkAlloy?label=APK)](https://github.com/HiwaYoshihiro/ForkAlloy/releases/latest)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)

Runtime LSPosed module that patches Android apps in memory—original APKs, signatures, and updates stay untouched.

<p align="center">
  <img src="docs/screenshots/home.png" alt="Home" width="30%">
  <img src="docs/screenshots/apps.png" alt="Apps" width="30%">
  <img src="docs/screenshots/search.png" alt="Search" width="30%">
</p>

## Features

- In-memory DexKit/Xposed patching with no APK repackaging
- Per-app toggles, atomic binary cache, and hook diagnostics
- In-app updates with SHA-256 verification and root/system install
- Customizable manager UI with theme import/export

## Requirements

- Root + LSPosed (libxposed API 101+)
- Android 12+ (`arm64-v8a` / `armeabi-v7a`)

## Usage

1. Install the latest APK from [Releases](https://github.com/HiwaYoshihiro/ForkAlloy/releases).
2. Enable **ForkAlloy** in LSPosed Manager and select target apps in scope.
3. Toggle patches in **ForkAlloy**, then restart the target app.

## Build

```sh
git clone --recurse-submodules https://github.com/HiwaYoshihiro/ForkAlloy.git
cd ForkAlloy
./gradlew :app:assembleRelease :app:testReleaseUnitTest
```

See [DEVELOPMENT.md](DEVELOPMENT.md) for build variants and fingerprint testing.

## License

Licensed under [GPL-3.0](LICENSE). Credits in [ATTRIBUTION.md](docs/ATTRIBUTION.md).
