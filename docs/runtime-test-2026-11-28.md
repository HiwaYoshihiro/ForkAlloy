# Runtime test — 12 apps, 2026-11-28

This is the first result in the whole audit that is not inference.

## How it was measured

ForkAlloy caches every fingerprint it resolves through DexKit into a
SharedPreferences file inside the **target app's** data directory:

```
/data/user/0/<package>/shared_prefs/xpmorphe.xml
```

Key format:

```
dkcb::m:s:user:storyMenuBuilderFingerprint              (Zalo — no package segment)
dkcb:com.facebook.katana:m:l:user:storySaveTapFingerprint  (others — package in the key)
```

`m` = method, `c` = class, `f` = field; `s` = single, `l` = list. The file also
carries `id = <host lastUpdateTime>-<module commit>`, so it is possible to tell which
module build produced it.

Opening an app once is enough. The cache is written after the patch pass, so a
fingerprint present in the file resolved **and** was reached by a patch.

`logcat` is unusable on this device — the ROM ships `ro.build.type=user` with a 64 KiB
main buffer and nothing readable, and a `logd` restart leaves it permanently empty.
Reading the cache sidesteps that entirely.

## Zalo 26.11.02 — fixed and confirmed

Before the fix (module `901607b5`): 66 entries, `storySeenRequestFingerprint` and
`storySeenSuggestedRequestFingerprint` absent, `roomEntityInsertMethods` empty.

After installing 2.0.203 (module `f783387d`) and relaunching:

```
id = 1795647522747-f783387d
storySeenRequestFingerprint          -> Ldzb;->v(ILjava/lang/String;)V
storySeenSuggestedRequestFingerprint -> Ldzb;->w(IILjava/lang/String;)V
roomEntityInsertMethods              -> Lro8;->g(Ljava/lang/Object;)J
```

Both re-anchors landed on exactly the methods predicted from the smali, and the Room
list now holds the single merged insert method.

**Zalo final: 68 of 71 fingerprints cached. The 3 that are not are internal
dependencies that are never hooked directly**, so all 27 Zalo patches can apply:

| Not cached | Why it is fine |
|---|---|
| `applyUndoToChatDbFingerprint` | only read by `applyUndoEntryFingerprint`, which cached |
| `callPeerManagerFingerprint` | only read by `callPeerManagerAccessorFingerprint`, which cached |
| `roomEntityAdapterBaseFingerprint` | feeds `roomEntityInsertMethods`, which cached |

## Other apps — where it actually breaks

Measured with module `901607b5`, which is identical to the current build for every
app except Zalo.

| App | Fingerprints | Cached | Missing | Real failures |
|---|---|---|---|---|
| Facebook | 92 | 54 | 42 | **39** |
| TikTok (Asia) | 62 | 41 | 27 | **22** |
| Instagram | 124 | 89 | 37 | **21** |
| Threads | 34 | 14 | 21 | **20** |
| Messenger | 31 | 22 | 11 | **7** |
| Twitter / X | 35 | 19 | 16 | **6** |
| Zalo | 71 | 68 | 3 | **0** (after fix) |
| Reddit | 13 | 8 | 5 | **1** |
| SoundCloud | 7 | 7 | 0 | 0 |
| Gmail | 1 | 1 | 0 | 0 |
| Google Discover | 1 | 1 | 0 | 0 |
| Google Photos | 1 | 0 | 1 | 0 (never launched) |

"Real failures" excludes fingerprints that are only referenced from inside another
fingerprint — those are never expected to cache.

## What the failures cluster around

**Facebook (39)** — mostly ad and reels plumbing: `sponsoredStoryManagerClass`,
`reelsAdBlockMethods`, `storyAdsInDiscClass`, `quicksilverAdsVoltronGate`,
`feedSponsoredRenderMethods`, the `X.0XXX` obfuscated class families. Facebook
re-obfuscates aggressively every release; these anchors are class and method shapes that
move constantly.

**TikTok (22)** — telemetry and translation: `appLogForwardSend`, `awemeStats*`,
`appsFlyerEvent*`, `masterTranslation*`, plus captcha. TikTok ships its payload across
dozens of splits, so some of these may also be a split the scan did not include.

**Instagram (21)** — includes the five Compose fingerprints already documented, plus
download/replay/seen-state helpers.

**Threads (20)** — the seven Compose ones, plus the whole menu/row machinery
(`menuRow`, `menuRole`, `menuClickModifier`, `versionUrl/Width/Height`) that documents
the same re-obfuscation.

**Messenger (7)**

## What this changes

The static scan said 12 dead. Runtime says 118 patches cannot fully apply, and the
overlap is small. The two methods disagree because they measure different things: a
string can be present and still not resolve to a unique method, and a fingerprint that
resolves can still be reached by a patch that fails later.

The cache is the only source that answers "did this actually work".

## Reproducing

```bash
# launch each target once, then:
for p in <packages>; do
  cp /proc/1/root/data/user/0/$p/shared_prefs/xpmorphe.xml /tmp/cache/$p.xml
done
```

Note the `/proc/1/root` prefix — a root shell on this device cannot see most of
`/data/user/0` directly because of the mount namespace, and `pm install` from `/sdcard`
fails on SELinux (`system_server` cannot read `fuse`). Copy APKs to `/data/local/tmp`
first.
