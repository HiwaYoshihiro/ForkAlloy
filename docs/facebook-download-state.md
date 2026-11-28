# Facebook download patches — what is left

Facebook 588.0.0.42.55. Both download patches still fail, but not for the reason the
cache suggested, so this records the actual shape.

## Download a reel

The More-sheet builder changed signature. It used to take a list and append rows to it:

```
void  builder(Store, PlayerOrigin, String id, List row)
```

In 588 it takes no list and returns the finished row:

```
X/0Zsz  builder(X/0AHh store, String id, Function0, boolean)
```

Two consequences:

- The fingerprint demanded `returnType = "void"`, so it matched **zero** methods and threw
  before anything else ran. Fixed — the builder is now matched on static + naming
  `fds_control_clear_mode`.
- The patch body still asserts `listAt >= 0` for a `java.util.List` parameter. There is no
  list parameter any more, so it now throws `"More sheet builder parameters moved"`.

**What re-anchoring needs:** stop treating the builder as a list mutator. It constructs and
returns one row, so the hook has to wrap the returned `X/0Zsz` — copy it with our own
download row, or return a prebuilt one when the caller asks for the reel menu. That is a
patch-body rewrite, not a predicate change.

Everything the patch needs to *build* a row is still present and now resolves: the row
constructor, the icon wrapper, the download icon field, and the three video source fields.

## Download any video

Same class of problem, not yet traced to a single predicate.

## What this pass did deliver

- `reelMoreSheetBuilderFingerprint` no longer pins `void`
- `reelRowConstructorFingerprint` no longer walks DexStream instruction order — the builder
  allocates with `new-instance` and calls `<init>` with `invoke-direct/range`, and
  `DexStream.of` gives up entirely when its opcode tally disagrees with DexKit's invoke
  list, which killed the patch rather than one fingerprint

Facebook went from 21/24 patches applying to 22/24 in this pass.
