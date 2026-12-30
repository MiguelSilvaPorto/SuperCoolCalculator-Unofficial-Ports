# A storage that cannot bring a server down

This is the design study and the before/after measurements for
task 79, “A storage that cannot bring a server down”.

## What was slow

The item vault kept its contents in a plain list of `(ItemKey, count)` entries. The hash index
answered one lookup quickly, but the public storage path still walked every slot:

- one count / extract / insert at 30,000 kinds cost 0.7 / 3 / 7.6 ms even though the hash index
  took 0.0002 ms;
- at 1,000 kinds with NBT, count took 7.97 ms, extract 4.97 ms, insert 14.19 ms, list 35.53 ms
  and one transfer pass took 10.08 ms; importing one stack needed 8 passes;
- removing a kind used `content.remove(entry)`, a linear list search and shift;
- `splitStore` tried candidate ranges and compressed each candidate repeatedly; a vault with 500
  NBT kinds (13-gene tags) froze for 13,398 ms, and 50,000 kinds were quadratic;
- a large item vault wrote all of its contents into the chunk NBT. 1.7.10's `RegionFile`
  silently gives up on a chunk above roughly 1 MiB compressed, so the contents could disappear
  at the next load;
- foreign chests were scanned once per item or per slot, and a redstone pulse beside a cable
  dropped the cached network view and rescanned it.

## Where a large vault's contents should live

Three places were considered:

| Place | What it is good at | Why it is not enough for a large vault |
| --- | --- | --- |
| Chunk NBT | One file, one save path, no extra bookkeeping; survives ordinary chest-sized contents | One chunk has a hard compressed limit in 1.7.10 (`RegionFile` drops a chunk above about 1 MiB). Saving 50,000 kinds rewrites the whole chunk every autosave. |
| `WorldSavedData` | Lives in the world directory, has a save hook, easy to look up | All vaults share one file and one rewrite: a damaged file loses every vault, and saving one vault rewrites all of them. There is no per-vault last-good copy. |
| Per-world file per vault | One file per vault under `<world>/scc_vault/<id>.dat`; only the changed vault is written; a damaged file affects only that vault; one last-good backup per vault | Needs a safe write order, a claim table so copies cannot share a file, and a decision for a crash between the file save and the chunk save. Those are handled below. |

The per-vault file was chosen for large item, fluid and energy vaults, through the same shared code in
`TileEntityVaultStorage`. Small vaults stay in the chunk, so ordinary storage has no extra file. A store of any kind
moves to its own file when it has more than 512 kinds, when its compressed tag is larger than 8 KiB, or when all
vaults of the chunk together would hold more than 256 KiB in it. The chunk then keeps only a reference, `storeId`
and `storeVersion`. (The first limit was 60 KiB per vault: 18 such vaults in one chunk pass 1 MB, and the game then
does not save the chunk at all and says nothing.) A vault that fits inline again after its contents shrink returns
to the chunk; its old file is not deleted and is left for the clean-up.

### Files that never change

```
<world>/scc_vault/<id>.<version>.dat    one complete version, never changed again
<world>/scc_vault/<id>.<version>.keep   somebody else than the chunk of the vault refers to this version
<world>/scc_vault/<id>.<version>.tmp    being written, never read
<world>/scc_vault/old/                  put away by the clean-up, still found when asked for
```

A file starts with an uncompressed header (owner, id, version); the contents follow as compressed NBT with the check
sum of gzip. A save writes `.tmp`, flushes it to the disk and renames it. An unchanged vault writes nothing. The
first design kept one main file and one backup and moved them around. Two saves without a saved chunk then left no
file with the contents the chunk meant, and an item and a placed block shared one file. With versions that never
change, whatever the disk refers to after a crash is there as it was.

Rules:

- **Loading** takes exactly the version asked for. Only when that file is gone or broken it takes the nearest older
  one, then the nearest newer one, writes an error into the log and tells the operators. A file held by another
  program is asked again after a few seconds. When there is nothing to load, the vault refuses all work, keeps the
  reference and changes nothing.
- **Without a world** (the game reads a tile entity before it gives it a world) the reference is only remembered and
  written back; the file is looked for in `validate()`.
- **An id belongs to one place**, a position in a dimension, written into its files. A placed item, a copied area or
  a carried block reads the contents and takes a new id with its next save. So two vaults never write under one id,
  whether they are loaded together or not. The version number is never used twice.
- **Old versions** are deleted during play only when the region file itself refers to a newer one (a queued chunk may
  still get lost). Two versions behind that one stay. A version with a `.keep` always stays: it was given to a dropped
  item, or to anybody who called `writeToNBT` without saving a chunk.
- **A write that fails** is tried three times. Then the contents go into the chunk after all, up to 640 KiB for all
  vaults of the chunk. Beyond that they wait in memory and are tried again, at first after 5 seconds and at most
  after 5 minutes, and once more when the server stops. The operators get a message at most every 10 minutes.
- **Breaking** writes the new version synchronously before the item can name it; the item carries the reference.
  If no file can be written, the contents are split over several items as before, so nothing is lost and no item
  names a file that is not on the disk. Chunk saves that cannot write the file of a store too large for the chunk
  keep its contents in memory and retry in the background; saving a chunk or picking up such an item waits for
  that thread.
- **Clean-up** (`VaultContentCleaner`): after a start one file per second is looked at. It goes to `scc_vault/old`
  when it is at least 30 days old, no vault loaded since the start has its id, the saved chunk of its place does not
  refer to it, and no item can: an item counts as gone 30 days after it was placed. Files of the first format have
  no owner place; their version is read from their NBT and they go only when no saved chunk, item or data file of
  the world mentions their id, and stay when that cannot be read. When any of this cannot be told, the file stays,
  so the file of an item that burned stays for ever. A file in `scc_vault/old` is still found if something asks
  for it after all. `/scc status` shows the numbers.

### What a player loses at worst in a crash

The same as with a chest: what was changed since the chunk and the player were last saved (the game saves every 45
seconds). If only one of the two was saved, items that moved between them are missing or there twice, as with a
chest. Nothing older is lost, and no vault is locked. `VaultFileRandomTest` checks this with 1,000 random games
over item, fluid and energy vaults, including failed writes, clean-up, old-format files and connector passes.

It can be worse in these cases:

| Case | What happens |
| --- | --- |
| The folder cannot be written, the vaults of one chunk hold more than 640 KiB, and the server crashes before it works again | The vault goes back to its last written version; the operators were told before. |
| A version on the disk is damaged from outside | The nearest version, with a message. |
| The disk ignores the flush and the power fails | The last seconds, as with the region files of the game. |

A chunk save and breaking write the file of a changed vault on the server thread, because the chunk or the item may
not reach the disk first. For 50,000 kinds with large NBT this still takes some hundred milliseconds in which the
vault changed.

## Keyed storage and operation counts

`ItemKey` is immutable with the hash computed once; `equals` checks hash, item and damage before
comparing NBT. Live equal keys share one weakly held instance; once nothing holds a key the weak
table drops it, so kind churn cannot leak.

`BulkStorage` gained optional keyed methods (`isKeyed`, `countKey`, `containsKey`, `insertKey`,
`extractKey`, `visitKeys`, `contentVersion`, `roomKey`). `VaultItemStore` answers all of them from
its `HashMap` index and swaps the last entry into a removed slot, so removal is O(1). Slot order is
not part of any contract; the keyed tests and connector difference path do not rely on it.
`StorageLogic`, `NetworkView`, `ConnectorInventory`/`KeyedNetworkInventory`, the Interface engine,
the Transfer engine, Breaking's trial storage and the collector go through the keyed path when
the storage offers it. Foreign chests, drawers and barrels keep the bounded slot scan.

## Shared stock snapshot and turns

Every `NetworkView` owns one mutable `LinkedHashMap` wrapped once in
`Collections.unmodifiableMap`, plus a rising `version`. Every reader (terminal, monitor,
availability, order trigger, transfer with crafting, requester) receives that same object.

- A keyed source remembers its `contentVersion`. A mutation made through the view is applied as a delta only when it
  raised the version by exactly one; otherwise something else changed the storage too, and it is read again.
- Foreign storages are read in passes, in the order of the connectors, with 256 slots and 2 ms per `list()` call. At
  the start of every pass each connector is asked again what stands in front of it, so a chest placed later, a chest
  whose chunk was loaded again and the decision of the filter per slot are never older than one pass. A running pass
  is always finished before a connector change starts another one; changes meanwhile are seen by the one after, and
  a slot of a connector that is gone or filtered out is not offered from the running pass. All connectors of a pass
  share one set of counted slots, so two connectors on one storage never count it twice.
- `NetworkCache` only drops a view when a network node or connector-relevant block changes. A
  redstone block beside a cable has no tile entity and is not a network site, so a redstone pulse
  keeps the view and its hits/misses counters unchanged (covered by a counted test).

## Time budgets and turns in machines

- **Item Collector:** sweeps at most 64 entities and 1.5 ms per tick, rotating its cursor; if more
  entities remain it runs again next tick. A kind that no storage takes is
  not asked for again in the same sweep and does not stand in the way of the others; after 16 refused kinds
  the network counts as full for this sweep.
- **Interface:** `InterfaceNetwork.inventories(view)` builds the network inventory list once per
  view (cached weakly) instead of rebuilding it on every pipe slot question. Keyed templates run
  through `visitKeys`/`extractKey` without slot scans; non-keyed windows keep the 32-slot window and
  256-slot insert budget.
- **Requester:** six rows are visited in a rotated order under a 1 ms budget; if the budget ends
  early, the next check is one tick later. It reads the shared stock once per check and caches
  whether the view has a terminal.
- **Transfer Calculator:** the non-keyed path keeps the 256 network slot-read budget and cursor.
  The keyed import path plans against `roomKey` with per-storage reservations and commits in one
  `applyDifference` per storage, so importing one stack takes one pass regardless of the number
  of kinds and never calls `getPrototype`.
- **Breaking Calculator:** work runs under a 10 ms deadline (small batches finish in one tick;
  after 16 blocks a paused/loaded machine carries the rest); blocks left in the operation budget
  are carried to the next tick (`pendingBlocks()`), at most one operation and without adding one, while the cached plan and trial storage avoid
  rescanning the network. Trial storage forwards keyed operations so a large keyed network is not
  scanned per block.
- **Controller and batteries:** controller lists, recount by power factor and upgrade surveys
  are cached per `NetworkView`; battery entries are built once per view/world/dimension and read
  live stored/capacity/flow afterwards. One machine's tick does not rescan the network for the
  next machine.
- **50,000 kinds:** saving and loading are linear; `splitStore` serializes each row once and
  partitions with one streaming compression pass instead of recompressing candidate ranges,
  accepting a part only while its flushed compressed size stays under the packet limit minus a
  margin for the gzip/header block. The tile's update packet contains settings and fill only, not
  the contents.

## Before and after measurements

Before values are from the archived benchmark (`scratchpad/peso/a.txt`, `c.txt` and the task
summary). After values are from the hand-started benchmark:

```
cd versions/1.7.10
./gradlew -q storageBenchmark
```

The benchmark uses 30,000 plain kinds, 1,000 NBT kinds (the same 13-gene shape that froze the old
split) and 50,000 NBT kinds for save/load/split. It is a `JavaExec` task, not part of the normal
test run. The machine was also running the game, so times are representative, not absolute.

| Case | Before | After (benchmark) |
| --- | --- | --- |
| 30,000 plain kinds, count | 0.7 ms | 0.0044 ms |
| 30,000 plain kinds, extract | 3 ms | 0.0054 ms |
| 30,000 plain kinds, insert | 7.6 ms | 0.0035 ms |
| 30,000 plain kinds, hash lookup | 0.0002 ms | 0.000063 ms |
| 30,000 plain kinds, list | rebuilt/scanned | 0.0034 ms (shared snapshot) |
| 1,000 NBT kinds, count / extract / insert | 7.97 / 4.97 / 14.19 ms | 0.0016 / 0.0160 / 0.0137 ms |
| 1,000 NBT kinds, list | 35.53 ms | 0.0002 ms (shared snapshot) |
| 1,000 NBT kinds, transfer import | 8 passes, 10.08 ms per pass | 1 pass |
| Split 500 NBT kinds (13 genes) | 13,398 ms (2 parts) | split 1,000 NBT kinds in 61 ms (6 parts) |
| 50,000 NBT kinds, save + load | quadratic / chunk risk | 435 ms |
| 50,000 NBT kinds, splitStore | quadratic | 1,620 ms (283 parts, ~40 MB raw, 13-gene tags) |

Measured output of the after run:

```
kinds=30000 nbt=no count=0,0044ms extract=0,0054ms insert=0,0035ms hash=0,000063ms list=0,0034ms saveNBT=43,51ms gz=95KB splitParts=0 split=0ms passesToImportOneStack=1
kinds=1000 nbt=yes count=0,0016ms extract=0,0160ms insert=0,0137ms hash=0,000065ms list=0,0002ms saveNBT=1,07ms gz=81KB splitParts=6 split=61ms passesToImportOneStack=1
50,000 NBT kinds save+load=435ms splitParts=283 split=1620ms loadedTypes=50000
```

The 50,000-kind split time is dominated by the deliberately heavy 13-gene NBT benchmark; normal
items are much smaller. It is linear in the NBT bytes and no longer tries candidate splits, so
even this worst shape finishes in seconds rather than freezing. A vault is only split when no file can be written;
otherwise breaking takes a snapshot and one item, below 50 ms (`breakingFiftyThousandKindsDoesNotStopTheServer`).
