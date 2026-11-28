# The twelve dead Compose fingerprints

Threads 7, Instagram 5. This is what happened to them and what was done.

## What they were anchored on

Every one used a **Compose source-information string** — the compiler-emitted
`package.Class (File.kt:123)` text that Compose embeds so stack traces are readable.

```kotlin
usingStrings("feed.post.ui.PaidPartnershipLabel (PaidPartnershipLabel.kt:")
usingStrings("...PostActionMenuSheet.<anonymous> (PostActionMenuSheet.kt:")
usingStrings("ClipsItemsNetworkCallback_onSuccess")
```

That was a good anchor while it lasted: a string is stable across obfuscation and
unique enough to pin one method.

## Why it stopped working

Meta removed them. All of them.

```bash
$ grep -c '([A-Za-z]+\.kt:[0-9]*)' <every dex in Instagram 457 and Threads 457>
0
```

Zero Compose source-information strings in either app. Not renamed — deleted, along
with the naming scheme, in one build.

The class names went too. Everything Compose-adjacent is R8'd to two- and
three-letter names:

```
PostActionMenuSheet        -> not present
MediaActionMenuSheet       -> not present
MediaViewerTopBar          -> not present
BdsListCell                -> not present
PaidPartnershipLabel       -> not present
SponsoredLabelInHeader     -> not present
```

Only 7,251 of Threads' 143,351 classes keep a readable `com.instagram.*` name — the
ones protected by ProGuard keep rules. The composables are not among them.

Two Threads strings survive with a matching stem and neither carries the coroutine
frame the fingerprint needs:

```
PostActionMenuSheet.onAskMetaAIClick
PostActionMenuSheetDestination
```

Threads is a single base.apk with no code splits, so nothing is hiding in a split.
Instagram's splits (`split_heliumiab`, `split_heliumcore`, 162 MB together) contain
native libraries only — zero dex entries.

### Why re-anchoring is not a string swap

To find an obfuscated composable you need something other than a name or a string:

- its position in the Compose call tree
- the shape and order of its captured parameters
- the semantics key it attaches

Each of those is a different fingerprinting model from everything else in this
repository, and each is more brittle than a string was — a Compose compiler update
can move a composable without the host app changing at all.

## What was actually done: layer isolation

The useful discovery was not about Compose at all.

`executePatches` catches failures **per patch**, not per fingerprint:

```kotlin
runCatching { hook.run(this) }.onFailure { failedPatches.add(hook) }
```

So the first dead fingerprint inside a `patch { }` block aborts every layer declared
after it, and the whole patch is reported failed — even when the layers that matter
had already landed.

Added `PatchExecutor.layer(label) { }`, which applies a layer, logs a miss, and
carries on. Then applied it where the loss is degradation, not a hole.

### Threads Hide ads — recovered

| Layer | Anchor | Status |
|---|---|---|
| fetch | `onFetchSponsoredContent` | resolves |
| deliver | `onSponsoredContentDelivered` | resolves |
| label: paid partnership | Compose string | gone |
| label: ad metadata | Compose string | gone |
| label: sponsored header | Compose string | gone |
| spool injector | class name | resolves |
| permalink | class name + string | resolves |

Fetch and deliver are the actual ad block. The three dead layers hid a label on
content that had already been fetched — with fetching stopped there is nothing left
to label. The patch was being reported as failed while doing its job.

### Threads Save videos — degraded, kept

Post menu, media menu and row icons all lost their Compose anchors. The video-viewer
path is anchored on a plain method shape and still resolves. The patch now reports
whether a usable entry point exists rather than aborting at the first dead one, so
"save from the viewer" survives.

### Instagram show a post's exact time — degraded, kept

Comment header lost its anchor. The feed footer still works, so post times keep
working and only comment times are gone.

### Instagram Reels ad filter — not recoverable

`reelsPageCallbackFingerprint` is the patch's only anchor. Two ad patches
(`HideOrganicPromotedReelsPatch`) depend on it, so all three fail together.

### Instagram reel exact time — not recoverable

Both anchors gone, and the patch needs the caption column's constructor signature to
build the replacement row.

Both now fail with a message that says what happened, instead of a raw fingerprint
error.

## Score

| | |
|---|---|
| Recovered by isolation | 2 patches (Threads Hide ads, Threads Save videos) |
| Degraded but functional | 1 patch (Instagram post time) |
| Still broken, now with a clear message | 2 patches + 2 dependents |
| Genuinely re-anchored | 0 — not possible without structural Compose RE |

## Fetching the missing APKs

Five supported apps are not installed on the device, so their 55 fingerprints have
never been checked: YouTube (44), YT Music (6), AllTrails (1), Strava (2),
Photomath (2).

APKMirror is readable for metadata but the download itself is gated: the file URL
carries a session token minted after a 15-second ad-block check, and a plain HTTP
request to the tokenized URL returns the HTML page again rather than the binary.
A browser session is required, and the browser tool cannot hand a downloaded file
back to the shell. `--recurse-submodules`-style fetching is not an option here.

To close that gap, either install the five apps on the device, or place the APKs in
`app/binaries/` manually and run the fingerprint gate.

## Nothing here is runtime-verified

`assembleDebug` compiling is the only evidence so far. That proves the Kotlin is
valid, not that any hook lands. Static presence is necessary and not sufficient.
