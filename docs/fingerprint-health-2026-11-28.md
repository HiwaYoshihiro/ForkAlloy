# Fingerprint health — 13 apps, 2026-11-28 (revised)

Second pass. The first pass over-reported dead fingerprints; this file replaces it.

## What was wrong with the first pass

The static scanner had three systematic false positives:

1. **Class anchors on framework types.** `Reddit/ShareLinkFormatterFingerprint` filters on
   `Landroid/net/Uri$Builder;->clearQuery()`. `Uri$Builder` is a platform class, so it is
   never in the app's `class_defs`. The scan called it missing; it is not.
2. **`smali` / `methodCall` filters generally.** These are instruction references, not
   strings or class definitions. Every fingerprint using them was misjudged.
3. **List-returning fingerprints.** `Facebook/shareLinkAppendersFingerprint` builds its
   result with `listOfNotNull(...)` over four independent sub-queries. One sub-query
   failing drops one appender, it does not kill the fingerprint. The scan called it dead.
4. **Split APKs.** TikTok ships 59 non-config splits. Four anchors live in
   `split_df_a_dex.apk`, which the first scan did not read. All four are present.

## Corrected status

| App | Fingerprints | Alive | Fixed by this work | Genuinely broken |
|---|---|---|---|---|
| Zalo 26.11.02 | 71 | 34 | **4** | 0 |
| Instagram 457.0.0.55.73 | 124 | 36 | 0 | **5** |
| Threads 457.0.0.57.74 | 34 | 11 | 0 | **7** |
| Facebook 588.0.0.42.55 | 92 | 24 | 0 | 0 (one appender of four degraded) |
| TikTok 47.9.3 | 62 | 27 | 0 | 0 |
| Proton VPN 5.21.57.0 | 48 | 13 | 0 | 0 |
| Twitter / X 12.46.1 | 35 | 1 | 0 | 0 |
| Messenger 588.1.0.66.98 | 31 | 14 | 0 | 0 |
| Reddit 2026.46.0 | 13 | 6 | 0 | 0 (one already version-gated) |
| SoundCloud 2026.11.20 | 7 | 6 | 0 | 0 |
| Gmail 2026.11.09 | 1 | 0 | **1** | 0 |
| Google Discover 17.78.14 | 1 | 0 | **1** | 0 |
| Google Photos 8.2.1 | 1 | 0 | 0 | 0 (cannot evaluate) |

Six fingerprints repaired, twelve genuinely broken, the rest either healthy, unevaluable,
or misreported by the first scan.

## The six repairs

### Zalo — 4 (detail in `fingerprint-health-zalo-26.11.02.md`)

| Fingerprint | New anchor |
|---|---|
| `menuItemFactoryFingerprint` | static, 10 params, Drawable, non-void → `Laf2.a(...)Lbf2;` |
| `storyMenuBuilderFingerprint` | factory caller, returns List, 1 param → `Le9x.O(Lze2;)` |
| `feedAdsBindFingerprint` | `FeedItemZInstantAds`, void, 4 params → `c(qd9,int,ur5,int)` |
| `seenAckSocketFingerprint` | void, 5 params, List first → `Lkqv.e(List,Z,int,int,r8n)` |
| `typingSocketFingerprint` | same class → `Lkqv.f(String,int,Z,Z)` |

### Gmail — package move

`com.google.android.gm.ads` no longer exists. The views moved to
`com.google.android.apps.gmail.libraries.ads`. Nine View subclasses there still declare
`<init>(Context, AttributeSet)`, so the hook list is intact:

```
AdBadgeView                     LogoStackView
BasicAdTeaserItemView           AppInstallButtonChipAdTeaserItemView
EuSingleImageAdTeaserItemView   ImageCarouselAdTeaserItemView
RichButtonChipAdTeaserItemView  VideoAdTeaserItemView
AdFormfillView
```

### Google Discover — string prefix

The model class survives as `Lcphk` and still declares `a()Ljava/util/List;`. Only the
toString fragments changed: they are now prefixed with `", "`.

```
was: contentSlices=                now: ", contentSlices="
was: elementsRenderableData=       now: ", elementsRenderableData="
```

All three strings live in exactly one class, so the match is still unique.

## The twelve that are genuinely broken

Every one is a **Compose source-information string**, and Meta has removed them from the
entire app.

```
$ grep -c '([A-Za-z]+\.kt:[0-9]*)' → 0 matches across all Instagram and Threads dex
```

This is not one renamed string per fingerprint. The anchoring *technique* is gone.

### Threads — 7

| Fingerprint | Anchored on | Patch |
|---|---|---|
| `paidPartnershipLabelFingerprint` | `feed.post.ui.PaidPartnershipLabel (PaidPartnershipLabel.kt:` | Hide ads |
| `adMetadataFingerprint` | `sponsored.ui.AdMetadata (AdMetadata.kt:` | Hide ads |
| `sponsoredLabelInHeaderFingerprint` | `sponsored.ui.SponsoredLabelInHeader (SponsoredLabel.kt:` | Hide ads |
| `postMenuRowsFingerprint` | `...PostActionMenuSheet.<anonymous> (PostActionMenuSheet.kt:` | Save videos |
| `mediaMenuRowsFingerprint` | `...MediaActionMenuSheet.<anonymous> (...` | Save videos |
| `menuRowIconFingerprint` | `...getMenuRowEndIcon (BdsListCell.kt:` | Save videos |
| `mediaViewerTopBarInitFingerprint` | `...MediaViewerTopBar.<anonymous> (...` | Save videos |

Threads ships as a single base.apk with no code splits, so nothing is hiding elsewhere.

Two fragments survive with a matching stem, and neither carries what the fingerprint needs:

```
PostActionMenuSheet.onAskMetaAIClick
PostActionMenuSheetDestination
```

### Instagram — 5

| Fingerprint | Anchored on | Patch |
|---|---|---|
| `reelsPageCallbackFingerprint` | `ClipsItemsNetworkCallback_onSuccess` | Reels ad filter |
| `reelMenuRowAdderFingerprint` | `ClipsOrganicMoreOptionsHelper_addBottomSheetRowItem` | Downloads |
| `commentHeaderFingerprint` | `...CommentAuthorHeader (` | Post time |
| `reelTitleRenderFingerprint` | `ClipsTitleAndSubtitleComponent_render` | Reel time |
| `reelSubtitleTextClassFingerprint` | `CyclicSubtitleWithIconComponent_render` | Reel time |

The `time` patches lose both their anchors, so post timestamps and reel timestamps are
both affected.

`ClipsOrganicMoreOptionsHelper` does survive as a string, and Meta emits
`android_purge_26_q3_ClipsOrganicMoreOptionsActionUtil_*` markers — so there is a lead for
that one. The other four have no surviving trace.

### What a real fix requires

Not a string swap. For each one you have to locate the composable by something structural:
its position in the Compose call tree, the shape of its captures, or the semantics it
attaches. That is a different class of work from everything in this repository today, and
it is fragile to the next release in a way string anchors are not.

## Reproduce

```bash
for p in <packages>; do
  apk=$(pm path $p | sed 's/package://' | grep '/base.apk$')
  unzip -o -j "$apk" 'classes*.dex' -d /sdcard/Download/apkscan/$p
  # TikTok: also pull split_df_a_dex.apk — four anchors live there
done

python3 extract.py <dexdir> pkl/<pkg>.pkl
python3 parse.py && python3 final.py
```

For anything the scan calls dead, confirm by hand before believing it. The scanner lives in
`/workspace/scan` on the device and is analysis tooling, not a build input.

## Nothing here is runtime-verified

Static presence is necessary, not sufficient. The only proof that a fingerprint works is
DexKit resolving it to exactly one method at runtime, on a device, with LSPosed active.
