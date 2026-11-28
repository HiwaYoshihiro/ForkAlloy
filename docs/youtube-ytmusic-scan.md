# YouTube and YT Music — first scan

The last gap in the fingerprint audit. Both APKs fetched from APKMirror.

| App | Version | Dex strings | Classes | Fingerprints |
|---|---|---|---|---|
| YouTube | 21.47.483 | 287,316 | 56,168 | 388 |
| YT Music | 9.47.52 | 127,092 | 37,488 | 16 |
| YouTube shared set | — | (same pool) | — | 90 |

## Result

**One real break across 494 fingerprints.**

```
UserWasInShortsListenerFingerprint   (Shorts: no resume)
  was: "ShortsStartup SetUserWasInShortsListener"
  now: "SetUserWasInShortsListener"
```

YouTube dropped the `ShortsStartup ` prefix from the log line. The bare listener
name is still unique in the dex and still sits in the same method as the
`Boolean.booleanValue()` call the fingerprint walks, so the fix is one string.

Applied in `morphe/youtube/layout/shortsnoresume/Fingerprints.kt`.

## Everything else the scan called dead was the scan's fault

Five YouTube fingerprints were reported dead. Four were alive:

| Fingerprint | Reported missing | Reality |
|---|---|---|
| `OfflineVideoEndpointFingerprint` | `Unsupported Offline Video Action: ` | prefix match; `...: %s` exists |
| `MessageDigestImageUrlParentFingerprint` | `@#&=*+-_.,:!?()/~'%;$` | STARTS_WITH match |
| `VideoStreamingDataToStringFingerprint` | `PlaybackStartDescriptor:` | exact string is present; parser bled the string from a neighbouring fingerprint |
| `PlaybackStartDescriptorToStringFingerprint` | `PlaybackStartDescriptor:` | STARTS_WITH match |

Three scanner defects, all now understood:

1. **`StringComparisonType.CONTAINS` / `STARTS_WITH` / `ENDS_WITH`** were not recognised —
   the matcher only looked for the mixed-case Kotlin enum names.
2. **Parentheses inside string literals** broke the body matcher:
   `"VideoStreamingData(itags="` has an unmatched `(`, so the object body ran past its
   own end and swallowed the next fingerprint's strings.
3. **Framework and parameter types** counted as class anchors — `Landroid/view/View;`,
   `Ljava/lang/String;`, and lambda parameter names like `this`.

That is the same class of error as the earlier Reddit/Gmail/TikTok false positives. The
static scanner is a screening tool, not an oracle: every "dead" verdict has to be
confirmed against the fingerprint source and the raw pool before acting on it.

## What the numbers actually mean now

Across all 15 apps reachable on this device:

| Verdict | Count |
|---|---|
| Alive (all declared anchors present) | 241 |
| Genuinely broken, not fixable statically | 12 |
| No verifiable anchor (custom lambdas, type-only) | 749 |

The 749 are not healthy. They are unknown. Most of YouTube's 388 fall here: Litho and
Cronet fingerprints key off instruction sequences and `custom` lambdas, which a string
and class-def scan cannot evaluate at all.

## Still unscanned

AllTrails (1), Strava (2), Photomath (2) — 5 fingerprints between them. APKMirror's
search returns unrelated apps for these three; they are not in its catalogue under the
expected slugs. Low value, and the device does not have them installed.

## Fetching APKs from APKMirror — how it works

Worth recording, because it took a few attempts:

1. The release page's download button carries a minted `?key=` parameter, produced after
   APKMirror's 15-second ad-block gate runs in a browser.
2. Clicking it lands on `/download/?key=...`, whose only useful content is a link to
   `/wp-content/themes/APKMirror/download.php?id=...&key=...`.
3. **That final URL can be fetched with plain curl** — no cookies, no referer, just a
   browser user-agent. It returns the binary directly.

The token URL is single-use-ish and time-limited; take it from a live page, not from an
old transcript.

## Not runtime-verified

`assembleDebug` compiling is the only evidence. Static presence of an anchor is
necessary, not sufficient.
