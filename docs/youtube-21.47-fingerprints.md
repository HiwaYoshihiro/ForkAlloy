# YouTube 21.47 — what the fingerprint repair was checked against

Fixes to fingerprints tend to be reported as "should work now". This file records the evidence
instead, so the next person can repeat the check in minutes rather than guess.

Target: YouTube **21.47.483** (`1561317016`), the build installed on the test device.

## The report that started it

Module `2.0.221 (135ec704)` on that build:

```
applied: 24 / 32

  Navigation bar -> Fingerprint pageKeyboardInsetsMethod not found: NoSuchElementException: List is empty.
  Hide Shorts components -> Depended hook Navigation bar failed.
  Change start page -> Fingerprint browserIdProtoBuilder not found: NoSuchElementException: List is empty.
```

Eight failed patches, two root fingerprints.

## Why `pageKeyboardInsetsMethod` died

DexKit's `paramTypes` implies the parameter count — `paramTypes(["Landroid/graphics/Rect;"])` matches
exactly one `Rect`, not `(Rect, Z)`. YouTube 21.47 added the edge-to-edge boolean, so the old
declaration could not match anything and the lookup surfaced as `NoSuchElementException: List is
empty` from the derived fingerprint, not from the one that was actually wrong.

Second cause, in the same place: the old code searched for the keyboard-height helper *between*
`onCheckIsTextEditor` and `Rect.bottom`. 21.47 reads it after `Rect.bottom`, so that sublist is empty
even once the owning fingerprint matches.

## Evidence from the dex

`baksmali` the base APK, then locate the bottom-margin method:

```
classes/pqs.smali
.method private final b(Landroid/graphics/Rect;Z)V
```

Exactly one method in all eight dex files has that signature together with `findFocus` and
`onCheckIsTextEditor`. Instruction indices, labels and `.line` directives excluded:

```
 53  invoke-virtual {v10}, Landroid/view/View;->findFocus()Landroid/view/View;   <- filter 0
 56  invoke-virtual {v10}, Landroid/view/View;->onCheckIsTextEditor()Z           <- filter 1, +3
108  iget v2, v1, Landroid/graphics/Rect;->bottom:I                             <- filter 2
113  invoke-static {v2}, Lakml;->A(Landroid/view/View;)I                         <- filter 3, +5
114  move-result v2                                                              <- filter 4, +1
123  invoke-direct {v0, v2, v9, v7}, Lafzj;-><init>(II[B)V                       <- the constructor
```

Every distance fits the filter windows that were written (`MatchAfterWithin(5)`,
`MatchAfterWithin(10)`, then `MatchAfterImmediately`), and the constructor the second derived
fingerprint looks for is the first `<init>(II[B)V` after the helper. Note there is an earlier
`<init>(II[B)V` at index 47, which is why the search starts from the helper rather than from the top
of the method.

## Reproducing the check

```bash
unzip -o -q YouTube-21.47.483.apk -d yt
for f in yt/classes*.dex; do
  java -jar baksmali.jar d "$f" -o sm/$(basename "$f" .dex)
done
```

Then, for a `(Rect, Z)V` method containing `findFocus`, read the instruction list in order and
confirm each filter lands within its window. A fingerprint is only as good as that arithmetic; the
build does not have to be installed to check it.

## What is still broken

- **`contextualMenuItemStyleMethod`** indexes `ContextualMenuItemBuilderFingerprint.instructionMatches[5]`.
  Upstream 2.4.0 deleted that fingerprint and rebuilt the flyout around different ones, so this is a
  design change, not an index shift. Takes `Flyout`, `Hide layout components` and `AI channel filter`
  with it.
- **`browserIdProtoBuilder`** reads `BrowseIdFingerprint.instructionMatches[1]`. Upstream's replacement
  chain ends with `OR_INT_LIT16` + `IPUT` + `IPUT_OBJECT String`, and 21.47 sets a different has-bit
  (`0x400` where older builds used `0x200`). Searching 21.47 for that exact chain found no method, so
  the replacement is not a literal port either. `Change start page` depends on it.

Both need the flyout and start-page structures re-derived from the 21.47 dex; neither is a one-line
edit, and neither could be verified without a device run.
