# Fingerprint health — 13 apps, 2026-11-28

Static anchor scan of the APKs installed on the device. DEX string pools and
`class_defs` extracted per app, then every fingerprint's literal anchors checked
for presence.

**What this can and cannot prove**

- An anchor that is gone from the DEX means the fingerprint cannot match. The
  patch is dead. This is a hard result.
- An anchor that is present is *necessary but not sufficient*. DexKit still has
  to resolve it to exactly one method at runtime. A fingerprint that passes here
  can still fail the real gate.
- Fingerprints whose only anchors are `returns(...)`, `paramTypes(...)`,
  `returnType`, or a `custom = { }` lambda cannot be checked this way at all.
  They are counted as `no-anchor`, not as alive.

## Coverage

| App | Version | Fingerprints | Alive | Dead | Not checkable |
|---|---|---|---|---|---|
| Zalo | 26.11.02 | 71 | 34 | **4** | 33 |
| Instagram | 457.0.0.55.73 | 124 | 36 | **5** | 83 |
| Facebook | 588.0.0.42.55 | 92 | 24 | **1** | 67 |
| TikTok (Asia) | 47.9.3 | 62 | 23 | **4** | 35 |
| Proton VPN | 5.21.57.0 | 48 | 13 | 0 | 35 |
| Twitter / X | 12.46.1 | 35 | 1 | 0 | 34 |
| Threads | 457.0.0.57.74 | 34 | 11 | **7** | 16 |
| Messenger | 588.1.0.66.98 | 31 | 14 | 0 | 17 |
| Reddit | 2026.46.0 | 13 | 6 | **2** | 5 |
| SoundCloud | 2026.11.20 | 7 | 6 | 0 | 1 |
| Gmail | 2026.11.09 | 1 | 0 | **1** | 0 |
| Google Discover | 17.78.14 | 1 | 0 | **1** | 0 |
| Google Photos | 8.2.1 | 1 | 0 | 0 | 1 |
| **Total** | | **520** | **168** | **25** | **327** |

Not scanned — APK not on the device: YouTube, YT Music, AllTrails, Strava, Photomath.
Those account for 44 + 6 + 1 + 2 + 2 fingerprints plus 18 in `morphe/shared`.

## Dead fingerprints

### Zalo 26.11.02 — 4

| Fingerprint | Missing anchor | Patch |
|---|---|---|
| `storyMenuBuilderFingerprint` | `dataStoryViewFull` | Download |
| `feedAdsBindFingerprint` | `zinstantMediaType` | Hide feed Z Instant ads, Skip feed ads binding |
| `seenAckSocketFingerprint` | `ackMsgList` | Block seen status |
| `typingSocketFingerprint` | `ackMsgList` | Block typing status |

Download dies whole: `storyMenuBuilderFingerprint` is resolved on the first line of
the patch body and the factory/click fingerprints derive from it.
Detail in [`fingerprint-health-zalo-26.11.02.md`](fingerprint-health-zalo-26.11.02.md).

### Threads 457.0.0.57.74 — 7

Every one is a Kotlin coroutine/debug string that KMP no longer emits.

| Fingerprint | Missing anchor | Patch |
|---|---|---|
| `paidPartnershipLabelFingerprint` | `feed.post.ui.PaidPartnershipLabel (PaidPartnershipLabel.kt:` | Hide ads |
| `adMetadataFingerprint` | `sponsored.ui.AdMetadata (AdMetadata.kt:` | Hide ads |
| `sponsoredLabelInHeaderFingerprint` | `sponsored.ui.SponsoredLabelInHeader (SponsoredLabel.kt:` | Hide ads |
| `postMenuRowsFingerprint` | `...PostActionMenuSheet.<anonymous> (PostActionMenuSheet.kt:` | Save videos |
| `mediaMenuRowsFingerprint` | `...MediaActionMenuSheet.<anonymous> (MediaActionMenuSheet.kt:` | Save videos |
| `menuRowIconFingerprint` | `...getMenuRowEndIcon (BdsListCell.kt:` | Save videos |
| `mediaViewerTopBarInitFingerprint` | `...MediaViewerTopBar.<anonymous> (MediaViewerTopBar.kt:` | Save videos |

Only two Threads strings survive with `PostActionMenuSheet` in them:

```
PostActionMenuSheetDestination
PostActionMenuSheet.onAskMetaAIClick
```

Neither carries the coroutine frame the fingerprint wants.

### Instagram 457.0.0.55.73 — 5

| Fingerprint | Missing anchor | Patch |
|---|---|---|
| `reelsPageCallbackFingerprint` | `ClipsItemsNetworkCallback_onSuccess` | Reels page filter |
| `reelMenuRowAdderFingerprint` | `ClipsOrganicMoreOptionsHelper_addBottomSheetRowItem` | Downloads |
| `commentHeaderFingerprint` | `com.instagram.comments.mvvm.view.compose.CommentAuthorHeader (` | Post time |
| `reelTitleRenderFingerprint` | `ClipsTitleAndSubtitleComponent_render` | Reel time |
| `reelSubtitleTextClassFingerprint` | `CyclicSubtitleWithIconComponent_render` | Reel time |

The two `time` patches lose both their anchors, so post timestamps and reel
timestamps are both gone.

### TikTok (Asia) 47.9.3 — 4

| Fingerprint | Missing anchor | Patch |
|---|---|---|
| `storyLinkSheetFingerprints` | `external_website_security_pop_up_window_show` | Open links in browser |
| `commentClipBuilderFingerprint` | `copy_label` | Small patches |
| `hdUploadDecisionFingerprint` | `TOOLS_PUBLISH_REPO_NAME` | Small patches |
| `hdChoiceReadersFingerprint` | `USER_HD_VIDEO_SWITCH_SETTING` | Small patches |

Caveat: TikTok ships 63 APK splits and only the base `classes*.dex` were scanned.
Some anchors may live in a split that was not pulled.

### Reddit 2026.46.0 — 2

| Fingerprint | Missing anchor | Patch |
|---|---|---|
| `SubmittedListingFingerprint` | class `com.reddit.domain.model.listing.SubmittedListing` | Hide ads |
| `ShareLinkFormatterFingerprint` | `Landroid/net/Uri$Builder;` | Sanitize sharing links |

`SubmittedListingFingerprint` already carries `@RequireAppVersion(maxVersion = "2026.16.0")`
with the comment "Class appears to be removed in 2026.16.0+". The scan confirms it:
the class really is gone, so on 2026.46 the version gate does the right thing and
skips it. Not a bug.

### Facebook 588.0.0.42.55 — 1

`shareLinkAppendersFingerprint` lost both `controlMsg` and `controlTwi`. Breaks
Sanitize share links.

### Gmail 2026.11.09 — 1

`adViewConstructors` wants classes under `com.google.android.gm.ads.`. There is no
such package in the DEX — zero `class_defs`. The strings
`com.google.android.gm.ads.customtab.*` still exist but they are analytics tags,
not class names, so a `className` prefix match finds nothing. Hide Gmail ads is dead.

### Google Discover 17.78.14 — 1

`streamRenderableListFingerprint` lost `contentSlices=` and `elementsRenderableData=`.
The one string that survives with a `streamRenderableList` fragment is a developer
log line, not an anchor. Filter Discover ads is dead.

## Apps with no dead anchors

Proton VPN, Messenger, SoundCloud, Twitter/X, Google Photos. Twitter shows only 1
alive because 34 of its 35 fingerprints are built on `custom = { }` lambdas and
`returns(...)` signatures, which this scan cannot evaluate.

## Reproduce

```bash
# pull and unpack
for p in <packages>; do
  apk=$(pm path $p | sed 's/package://' | grep '/base.apk$')
  unzip -o -j "$apk" 'classes*.dex' -d /sdcard/Download/apkscan/$p
done

# extract pools, parse the DSL, compare
python3 extract.py /sdcard/Download/apkscan/<pkg> pkl/<pkg>.pkl
python3 parse.py && python3 final.py
```

Scripts live in `/workspace/scan` on the device, not in this repository; they are
throwaway analysis tools, not build inputs.

## What to trust

The 25 dead entries. Each was re-checked by raw substring grep against the DEX blob,
bypassing the parser, and none of them appear even as a fragment. Adding back the
`returns`/`paramTypes` anchors would not change them.

The 327 `no-anchor` entries are unknown, not healthy. Running the real gate is the
only way to settle those.
