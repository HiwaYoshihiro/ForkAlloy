# Zalo feature-gate verification

Two patches were added on top of the existing Zalo set and checked against the build installed on
the test device — Zalo 26.11.02 (`261102901`), module `2.0.221 (3361177b)`.

## What the report says

```
ForkAlloy 2.0.221 (3361177b)
target : com.zing.zalo 26.11.02 (261102901)

applied: 29 / 29 enabled / 29 total
  ok       Enable bubble chat
  ok       Enable Zalo Cloud
  …

hook misses on this build:
  none
```

29 of 29, no failures, no hook misses. That only proves the fingerprints resolved and the hooks
installed — it says nothing about whether the features appear, which is why everything below was
checked by hand.

## Enable Zalo Cloud

Gate: `zalo_cloud@zcloud_basic@enable`, read through `Lxfl;->f(String,int)I` and compared to `1`.

Verified by opening **Me → zCloud**:

- The Cloud management screen renders: a storage chart, a "Stored data" breakdown with
  *My Documents*, *Text message backup* and *Media messages*, each with its own size.
- The account's real quota loads: **116,3 MB / 500 MB**, with *Text message backup* at 2,6 MB.

The quota is served by Zalo, not by the client. This patch removes the client-side block in front of
the screen; it does not change what the server allows to be stored.

## Enable bubble chat

Gate: `features@bubble_chat@hide_entry_point`, read through `Lbth;->W(String)I` and compared to `1`.

Verified by opening **Me → Settings → Messages**: a **Bubble chat** row is present between
*Filter conversations* and *Suggest stickers while typing*, with `itemBubbleChat` as its view id.

Tapping the row produced no visible navigation on this build. Two possible reasons, neither
confirmed: the entry point needs the overlay permission before it can present anything, or the
floating window itself is gated further downstream by the server. The row existing is the part this
patch is responsible for, and that part is confirmed.

## No regressions

No Zalo crash in `/data/system/dropbox` after the install, and the process stayed alive through the
whole check.

## Reproducing

```bash
am force-stop com.zing.zalo
monkey -p com.zing.zalo -c android.intent.category.LAUNCHER 1
cat /data/data/com.zing.zalo/files/forkalloy-report.txt   # via /proc/1/root on this device
```

Then **Me → zCloud** for the storage screen and **Me → Settings → Messages** for the bubble chat row.
