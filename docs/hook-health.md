# Hook health across the fleet

State of every registered app on the test device, module `2.0.221`, read from
`/data/data/<pkg>/files/forkalloy-report.txt`.

| App | Applied | Note |
| --- | --- | --- |
| Instagram 457.0.0.55.73 | 36 / 36 enabled / 42 total | 6 patches switched off by choice |
| Facebook 588.0.0.42.55 | 22 / 22 / 24 | 2 off by choice |
| Messenger 589.0.0.118.98 | 14 / 14 / 14 | clean after the 589 port |
| Zalo 26.11.02 | 29 / 29 / 29 | clean |
| YouTube 21.47.483 | 24 / 32 | **8 failures, 3 root causes** |
| YT Music | 9 / 9 / 9 | clean |
| Discover | 1 / 1 / 1 | clean |
| X | 9 / 9 / 9 | clean |
| Reddit | 3 / 3 / 3 | clean |
| SoundCloud | 3 / 3 / 3 | clean |
| Gmail | 1 / 1 / 1 | clean |
| Google Photos | 0 / 0 / 2 | both patches off by choice |
| Threads | 4 / 4 / 5 | 1 off by choice |

Only two apps actually fail. "Applied / enabled" is the number that matters — a patch switched off in
the UI is not a failure, and the report now says so instead of counting it as applied.

## YouTube — three root causes, eight failed patches

Failing because they depend on something else that failed, not because of their own code:

```
contextualMenuItemStyleMethod not found
  -> AI channel filter, Hide layout components, Hide ads,
     Downloads, Add to queue, Channel whitelist
pageKeyboardInsetsMethod not found
  -> Navigation bar -> Hide Shorts components
browserIdProtoBuilder not found
  -> Change start page
```

### 1. `contextualMenuItemStyleMethod` — fixed

`ContextualMenuItemBuilderFingerprint` ended with `resourceLiteral(DIMEN, "poster_art_width_default")`.
The resource still exists in 21.47, but the method no longer reads it: after the int helper at
instruction 67 there is no constant left that could match a dimension, so the last filter could never
match and the whole fingerprint failed.

The filter was dropped. The remaining chain matches exactly one method in all eight dex files:

```
classes6/avlg.smali
.method public final synthetic np(Lauvi;Ljava/lang/Object;)V

  62 invoke-static {p2}, Laoyo;->eZ(Lbjxe;)Ljava/lang/CharSequence;   filter 0
  63 move-result-object p1                                           filter 1
  64 iget-object v3, p0, Lavlg;->e:Landroid/view/View;                filter 2
  65 check-cast v3, Landroid/widget/TextView;                         filter 3
  66 invoke-virtual {v3, p1}, Landroid/widget/TextView;->setText(...) filter 4
  67 invoke-static {p2}, Laoyo;->fc(Lbjxe;)I                         filter 5
```

Dropping the last filter leaves `instructionMatches[0]`, `[2]` and `[5]` — the only indices any
caller reads — where they were.

### 2. `pageKeyboardInsetsMethod` — fixed

Two causes. `paramTypes` implies arity, so `(Rect)` could not match `(Rect, Z)` after 21.47 added the
edge-to-edge boolean. And the keyboard helper moved: it is now read after `Rect.bottom`, where the
old search looked for it before. Chain confirmed on `classes/pqs->b(Rect,Z)V`.

### 3. `contextualMenuItemMessageField` — surfaced after the above were fixed

`contextualMenuItemStyleMethod` resolves now. The next link in the same chain fails:

```
Add to queue -> contextualMenuItemMessageField not found: getInstructionMatches failed
```

It reads `ContextualMenuItemBuilderOnClickFingerprint`, which wants `onClick(View)` in the same class
as the builder with this exact run:

```
iget-object  p0, <field>:Ljava/lang/Object;   (immediately)
check-cast                                    (immediately)
invoke-static                                 (immediately)
move-result-object                            (immediately)
```

In `avlg`'s `onClick` on 21.47 the `iget-object` at instruction 13 is followed by
`new-instance v3, Lanne` — no `check-cast`. Searching all eight dex files for any `onClick` with one
object parameter that carries the complete four-instruction run returns **zero** methods, so the
shape is gone rather than moved.

### 4. `pivotBarRendererListBuilderMethod` — surfaced after the first two were fixed

Once `pageKeyboardInsetsMethod` resolved, the next thing Navigation bar needs failed:

```
Navigation bar -> pivotBarRendererListBuilderMethod not found: List is empty
```

`PivotBarRendererListFingerprint` anchors on `literal(45633821L)`, and `0x2b8511d` does not appear
anywhere in 21.47.483's eight dex files. The rest of that fingerprint's shape (one object parameter,
reads a field, calls a static returning an object, writes a field) matches 66 methods, so the anchor
has to be replaced with something narrower rather than guessed at. Not fixed.

### 5. `browserIdProtoBuilder` — not fixed

`BrowseIdFingerprint` requires `literal(512)` then `IPUT_OBJECT String`, and 21.47 no longer contains
that shape after `FEwhat_to_watch`. Searching the whole APK for the upstream 2.4.0 replacement
(`OR_INT_LIT16` + `IPUT` + `IPUT_OBJECT String`) found nothing either. Five methods read
`FEwhat_to_watch` followed by a `String` static call, and none of them carries the rest of the chain.

Picking one of five at random to keep `Change start page` green would mean hooking a method that is
not the browse-id builder. That is worse than a patch that fails loudly, so it stays failing until
the structure is re-derived from the dex.

## Messenger — fixed

Verified on the device with `2.0.222 (121c1059)` against Messenger 589.0.0.118.98: `applied: 14 / 14
enabled / 14 total`, nothing failed, no hook misses.

Two separate breaks, both from the same 589 rewrite:

1. `storyMenuBuilderFingerprint` matched `onClick` with one `View` parameter. 589 leaves only a
   `packed-switch` dispatcher under that name and moves the body to a static
   `A02(fragment, View, int)`. It is now found by the tag it logs, which occurs once in the APK.
2. `StorySave` read the row call, label lookup and icon from the twelve instructions after the
   `instance-of` chain. On 589 that call sits *above* the chain and the id and label constants are
   the other way round. It is now located by signature, and each constant is read through the
   register that consumes it.

The earlier analysis below was written against 588, before the device updated.

## Messenger — 588 analysis

The device updated Messenger to **589.0.0.118.98** while this was being worked on, so the earlier
smali walk (done on 588) no longer described the installed app.

On 589 the string is still there — one occurrence in `classes14/X/ajy.smali` — but the method around
it changed shape:

```
588:  .method public onClick(Landroid/view/View;)V
589:  .method public static A02(LX/ajy;Landroid/view/View;I)V
```

`storyMenuBuilderFingerprint` matches on `name = "onClick"` and one `View` parameter, so it no longer
matches anything. That much is a one-line fix.

The rest is not: `StorySave` reads the `id`, `label`, `labelOf`, `icon` and `addItem` instructions from
the twelve instructions after the `instance-of` chain, and on 589 that run is not there any more — the
chain is one type long and is followed by unrelated code. Walking it by hand:

```
isOwn        1028  invoke-virtual LX/Yij;->A1z()Z                    ok
menuFactory  1026  invoke-static LX/RQz;->A01(Context)               ok
ownFlag        --  iget-boolean LX/Yij;->A12:Z                        ok, same class
firstTest    1242  instance-of MontageViewerFragment                  ok
controller   1240  invoke-static LX/Yij;->A16(LX/Yij;)V               ok
chain        [MontageViewerFragment]                                  one type
consts       --  (none in the following 12 instructions)              MISSING
```

So the menu-item data is built somewhere else in 589 and `StorySave` needs re-deriving, not patching.
Recorded rather than guessed.

## Earlier attempt on 588

```
Save any story -> Fingerprint storyOwnCheckFingerprint not found:
                  j24: No result found for query
```

`StorySave` parses the `onClick(View)` handler that reads `toolbar_click_menu_button`. Walking that
parse by hand over Messenger 588's smali, every step resolves:

```
tag           616   const-string "toolbar_click_menu_button"
isOwn         627   invoke-virtual {v6}, LX/Nhc;->A1w()Z
menuFactory   625   invoke-static LX/UsF;->A01(Context)   (searched back from isOwn)
ownFlag       632   iget-boolean LX/Nhc;->A11:Z           (same class as isOwn)
firstTest     736   instance-of LX/NiU
controller    732   invoke-static LX/Nhc;->A0p(LX/Nhc;)    (searched back from firstTest)
instance-of chain     NiU, OP8, OP7
consts        742   const 0x7f0b0636   (id)
              743   const 0x7f1434b4   (label)
labelOf       744   invoke-static LX/Fv4;->A0m(Fragment,I)String
icon          746   sget-object LX/1i4;->A2i
addItem       747   invoke-static LX/Nhc;->A0d(1i4, Nhc, U34, String, I)   5 params
```

and the tag appears in exactly one method in the whole APK. So the parse should not fail, which leaves
the failure somewhere this reasoning cannot reach — most likely the descriptor cache: `getDexMethod`
throws `FingerprintNotFoundException(key, failure)` where `failure` is whatever the resolver threw,
and a cached descriptor from an earlier dex would produce exactly "No result found for query" when
the class it names is gone.

Resolving that needs the module running against Messenger, which needs an APK on the device. It is
one patch on one app, so it is not blocking anything else.
