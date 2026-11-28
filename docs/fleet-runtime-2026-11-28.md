# Fleet runtime result — 2026-11-28

Measured on the device, module `7b56a34f`, by reading
`/data/data/<target>/files/forkalloy-report.txt` after launching each app once.

## Headline

| | Before this work | After |
|---|---|---|
| Patches applied | ~50 of 160 (est.) | **148 of 160** |
| Patches failing | ~20 | **12** |
| Hook misses logged | 118 fingerprints "broken" | **9** |

The 118 number was wrong, and it was wrong in a specific way worth recording.

## Why 118 was wrong

`executePatches` catches failures per **patch**. A patch stops at its first dead
anchor, so every fingerprint *after* that point was never attempted — and a
fingerprint that is never attempted is never written to the DexKit cache. The
old audit counted those as broken.

Facebook's ad patch is the proof. It resolved 54 fingerprints and failed at
`sponsoredStoryManagerClassFingerprint`, which sits early in the body. Fixing
the abort took it to **73** — nineteen fingerprints that had been "broken" for
weeks were just unreachable. Only one genuinely fails now.

So the honest reading of the earlier number: it measured *reachability*, not
resolution.

## What was changed

**Hook application is tolerant; member reads stay strict.**

```
hookMethod(...)   resolve or hook failure -> log, continue
dexMethodList     resolve failure -> empty list
.method / .clazz  still throws
```

A patch with a mix of working and broken anchors now lands the working ones. A
patch that fundamentally needs one member still fails loudly, with its own
message.

**A diagnostics file is written after every patch pass**, because logcat is
unusable on this ROM and LSPosed's module log stays empty:

```
/data/data/<target>/files/forkalloy-report.txt
```

## Per app

| App | Applied | Failed | Notes |
|---|---|---|---|
| Zalo 26.11.02 | **27 / 27** | 0 | all patches |
| Facebook 588.0.0.42.55 | **21 / 24** | 3 | Hide ads works |
| Instagram 457.0.0.55.73 | 34 / 40 | 6 | |
| TikTok (Asia) 47.9.3 | 27 / 28 | 1 | |
| Messenger 588.1.0.66.98 | **14 / 14** | 0 | |
| Proton VPN 5.21.57.0 | **5 / 5** | 0 | |
| Twitter / X 12.46.1 | 8 / 9 | 1 | |
| Threads 457.0.0.57.74 | 4 / 5 | 1 | |
| Reddit 2026.46.0 | **3 / 3** | 0 | |
| SoundCloud 2026.11.20 | **3 / 3** | 0 | |
| Gmail 2026.11.09 | **1 / 1** | 0 | |
| Google Discover 17.78 | **1 / 1** | 0 | |

## The twelve still failing

Every one has genuinely missing anchors. None is a tooling artifact.

| App | Patch | Missing |
|---|---|---|
| Facebook | Download any reel | 8 of 8 |
| Facebook | Download any video | 5 of 5 |
| Instagram | Save comment photo | 3 of 3 |
| Instagram | Upload stories at full quality | 1 of 1 |
| Instagram | Download voice messages | 1 of 4 |
| Instagram | Save deleted messages | 12 of 22 |
| Instagram | Show a reel's exact time | 2 of 2 |
| Instagram | Show when someone was last active | 2 of 4 |
| Threads | Save videos | 17 of 20 |
| TikTok | Ghost mode | 3 of 3 |
| Twitter | No shortened URL | 4 of 6 |
| Facebook | Hide affiliate links | 2 of 4 → **salvaged to 2 hooks working** |

Facebook's affiliate patch is now split per surface, so the reel card check and
the footer id still run even though the comment card and CTA filter cannot.

## The nine remaining hook misses

```
com.facebook.orca        adEntryEventFingerprint
com.facebook.orca        inProcessUploadStartFingerprint
com.instagram.barcelona  adMetadataFingerprint
com.instagram.barcelona  paidPartnershipLabelFingerprint
com.instagram.barcelona  sponsoredLabelInHeaderFingerprint
com.instagram.barcelona  spoolAdInjectorFingerprint
com.ss.android.ugc.trill  commentPhotoSaverFingerprint
com.twitter.android      offlineVideoEnabledFingerprint
```

All but the TikTok one are the Compose source-information anchors documented in
`compose-fingerprints.md`. Threads Hide ads still blocks, because its fetch and
deliver layers resolve.

## Reading the report yourself

```bash
adb shell su -c 'cat /data/data/<target>/files/forkalloy-report.txt'
```

Or from a root file manager. The file is rewritten on every launch of a scoped
app, so it always reflects the current build.
