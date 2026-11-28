# Zalo fingerprint health — 26.11.02 (versionCode 261102901)

> **Resolved.** All four dead anchors below have been re-anchored in
> `revanced/zalo/{download,ads,privacy}/Fingerprints.kt`. None of the replacements
> use string literals — they are derived from structure R8 does not rename. See
> "Resolution" at the end of this file.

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


## Resolution

| Was | Now anchored on | Why it survives |
|---|---|---|
| `storyMenuBuilderFingerprint` | `Le9x.O(ze2) -> List` | derived from the menu factory, not from a string |
| `menuItemFactoryFingerprint` | static, 10 params, Drawable, non-void | one match in 255,381 methods |
| `feedAdsBindFingerprint` | `FeedItemZInstantAds.c(qd9,int,ur5,int)` | class name is not obfuscated; only 4-param void method in it |
| `seenAckSocketFingerprint` | `kqv.e(List,Z,int,int,r8n)` | uses `"seen"` + `"data"` and a List-first 5-param void shape |
| `typingSocketFingerprint` | `kqv.f(String,int,Z,Z)` | same class as the seen sender, one match |

### Why inverting the Download chain works

The old chain was builder-first: find the story menu by the string `dataStoryViewFull`,
then derive the factory from the builder's invokes. The string is gone with the bundle
model, so the whole chain collapsed.

The new chain is factory-first. The factory's *shape* is unique app-wide and carries no
names:

```
static, 10 parameters, one of them android.graphics.drawable.Drawable, non-void return
-> Laf2.a(af2,int,int,String,String,Z,Drawable,String,z29,int)bf2
```

From there the builder is "a method returning `java.util.List`, one parameter, that
invokes the factory". Exactly one method in the app matches: `Le9x.O(ze2) -> List`.

Confirmed as the story sheet by its resource references:

```
ic_bottom_sheet_story_download
str_bottom_sheet_story_download_tittle
ic_bottom_sheet_story_add_archive
str_story_delete_this_story
str_story_privacy_share_all
```

`ze2` carries a `Context` field, which is what `ZaloModel.valueOfType(data, Context::class.java)`
walks for.

### Menu ids still collide

The patch writes its item id as `20056`. Zalo's own rows in this menu use `0x1e0` (480) as a
defaults mask and ids up to `0x10`. No overlap, so `MENU_ITEM_ID` is still safe — but if Zalo
ever jumps past 20056 the Download row would collide silently.

### Verification performed

Every fingerprint was simulated against all 255,381 unique methods from the 53,593 classes
of Zalo 26.11.02. All seven resolve to exactly one method:

```
1 menuItemFactory        -> 1   Laf2.a(...)Lbf2;
2 storyMenuBuilder       -> 1   Le9x.O(Lze2;)Ljava/util/List;
3 menuItemClick          -> 1   BottomSheetMenuView.V6(Lbf2;)V
4 seenAckSocket          -> 1   Lkqv.e(Ljava/util/List;ZIILr8n;)V
5 typingSocket           -> 1   Lkqv.f(Ljava/lang/String;IZZ)V
6 feedAdsBind            -> 1   FeedItemZInstantAds.c(Lqd9;ILur5;I)V
7 feedAdsLayoutHeight    -> 1   FeedItemZInstantAds.getZInstantLayoutHeight()I
```

`viewfullMenuFingerprint` was left untouched and re-checked: it still matches
`BottomSheetMenuView.j5(Landroid/os/Bundle;)V`, which contains both
`EXTRA_BUNDLE_DATA` and `hiddenAreaHeight` and both native media ids `0x17` and `0x1c`.

### Not verified

Runtime resolution. Static uniqueness is not the same as DexKit resolving to one method
at runtime, and the hook semantics were not re-tested. A device with Zalo 26.11.02 and
LSPosed is required.

`assembleDebug` compiles clean with these changes (Android CI, commit `cd790a11`).
