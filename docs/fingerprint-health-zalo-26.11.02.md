# Zalo fingerprint health — 26.11.02 (versionCode 261102901)

Static anchor check against `base.apk` from `/data/app/.../com.zing.zalo/base.apk`.
DEX scope: `classes.dex` … `classes6.dex` (54 MB, 53,593 classes, 437,925 string runs).

This is **not** a DexKit runtime match. It checks whether each fingerprint's literal
anchors still exist in the DEX. An anchor that is gone means the fingerprint cannot
match — the patch is dead. An anchor that is present is necessary but not sufficient;
the runtime gate still has to confirm it resolves to exactly one method.

## Summary

| | |
|---|---|
| Fingerprints with checkable anchors | 44 |
| All anchors present | 40 |
| At least one anchor missing | **4** |

## Dead anchors

| Fingerprint | Missing anchor | Patch that dies |
|---|---|---|
| `storyMenuBuilderFingerprint` | string `dataStoryViewFull` | **Download** |
| `feedAdsBindFingerprint` | string `zinstantMediaType` | **Hide feed Z Instant ads**, **Skip feed ads binding** |
| `seenAckSocketFingerprint` | string `ackMsgList` | **Block seen status** |
| `typingSocketFingerprint` | string `ackMsgList` | **Block typing status** |

### Chained failures

`storyMenuBuilderFingerprint` is read on the first line of the `Download` patch body,
and `menuItemFactoryFingerprint` / `menuItemClickFingerprint` are derived from it. So
the whole patch fails to apply — not just the story half. The feed and photo-viewfull
paths (`viewfullMenuFingerprint`, `feedJsonFingerprint`, `storyJsonFingerprint`) are
individually alive but unreachable, because one `patch {}` block resolves all of them.

`feedAdsLayoutHeightFingerprint` derives its class from `feedAdsBindFingerprint`, so
`Hide feed Z Instant ads` loses both fingerprints at once.

## Why Download broke

`com.zing.zalo.social.features.menu_feed.BottomSheetMenuView` still exists, but it no
longer has a menu-building method that returns `java.util.List`. The class now declares
only 14 methods: constructors plus coroutine lambdas (`create`, `invoke`,
`invokeSuspend`, `A1`, `J1`, `w`, `i`).

The bundle model narrowed too:

```
BottomSheetMenuBundleData                     still present
BottomSheetMenuBundleDataPhotoViewfull        still present
BottomSheetMenuBundleDataPrivacyQuickSetting  still present
BottomSheetMenuBundleDataStoryViewFull        GONE
```

A scan for any method taking `BottomSheetMenuBundleData` and returning `List` /
`Collection` produced **zero** candidates. The menu list is assembled somewhere else now,
through a different signature.

Resources the patch needs are all still present, so nothing else blocks it:

```
ic_bottom_sheet_menu_download            present
str_bottom_sheet_menu_photo_download     present
str_bottom_sheet_menu_video_download     present
ic_bottom_sheet_story_download           present
str_bottom_sheet_story_download_tittle   present
```

Re-anchoring Download needs actual reverse engineering: find where the bottom-sheet item
list is built in 26.11 and what type carries the story payload. Not a string swap.

## Likely leads

- `com.zing.zalocore.connection.socket.AckMsg` exists and is the obvious candidate to
  replace the `ackMsgList` string anchor for the two privacy sockets.
- `AdsNativeLayout` moved to `com.zing.zalo.shortvideo.ui.component.rv.item.AdsNativeLayout`
  — that fingerprint is alive, its `.AdsNativeLayout` suffix still resolves.
- A single leftover string `/BottomSheetMenuBundleDataStoryViewFull(context=` survives in
  the DEX but the class it names does not. Looks like a stale debug format string.

## Reproduction

```bash
# 1. pull the APK
adb pull /data/app/.../com.zing.zalo/base.apk

# 2. unpack dex
unzip base.apk 'classes*.dex' -d dex

# 3. grep the anchors
grep -c dataStoryViewFull dex/*.dex
```

For a real answer, run the runtime gate instead — it uses DexKit against the same APK
and reports `matched` / `unvalidated` / `failed` per fingerprint:

```
Actions → Fingerprint Gate → Run workflow
  apk_url       https://.../base.apk
  package_prefix com.zing.zalo
  label         26.11.02
```

That job needs the APK reachable over HTTP and runs on x86_64 Ubuntu, which is the only
place the desktop `libdexkit.so` loads. It cannot run on the phone: the arm64 build in
`libs/dexkit-android.aar` links against Android's bionic libc, not glibc.
