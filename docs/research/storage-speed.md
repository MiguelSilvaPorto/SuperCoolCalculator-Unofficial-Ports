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

The per-vault file was chosen for large item vaults. Small vaults stay inline in the chunk NBT,
so ordinary storage has no extra file cost. A store moves to its own file when it has more than
512 kinds or its wrapped compressed tag exceeds 60 KiB. The decision is made on write; the chunk
keeps only a reference (`storeId` and `storeVersion`) once the file exists.

### File layout and safe write

```
<world>/scc_vault/<uuid>.dat       newest complete copy
<world>/scc_vault/<uuid>.dat.bak   previous complete copy (last good)
<world>/scc_vault/<uuid>.dat.tmp   temporary file while writing (never read)
```

The root NBT contains `format` (1), `id`, `version` (the vault's content version) and `store`.
Writing an external store does:

1. Serialize the new store to memory and compress it.
2. Write and flush `*.dat.tmp`, calling `FileDescriptor.sync()` when the file system supports it.
3. If a non-empty main file exists, move it to `*.dat.bak` (replacing the older backup).
4. Atomically move `*.dat.tmp` to `*.dat`, falling back to a replace move where atomic move is not
   supported.
5. Mark the in-memory store version as saved.

The file is written **only** when `contentVersion()` differs from the saved version. An unchanged
vault costs no I/O on autosave and does not create a new backup. The old single-file drop item
format still works: a vault dropped before this change splits its compressed store into parts of
at most 28,000 compressed bytes, so it still fits a 1.7.10 item packet. A dropped large vault now
becomes one reference item (`storeId`, `storeUsed`, optional `storeDamaged`), not hundreds of parts.

### Crash between the two saves

`storeVersion` is written into the chunk tag as well as into the file. On load the chunk's
version tells the vault which save commit the world actually reached:

| Crash point | Files on disk | Chunk on disk | What load does |
| --- | --- | --- | --- |
| While writing `.tmp` | Main and backup untouched; `.tmp` partial | Old version (or inline store) | Ignores `.tmp`; loads main (old good), or inline store if it was a migration. |
| After moving main to `.bak`, before moving `.tmp` to main | Main missing, backup old good, `.tmp` complete or partial | Old version | Loads the backup (old good), copies it back to main, ignores `.tmp`. The uncommitted new save is lost, exactly like a chest whose chunk did not save. |
| After moving `.tmp` to main, before the chunk is committed | Main new, backup old | Old `storeVersion` | Main is newer than the chunk references; loads the backup matching the old version and puts the backup back at main. The uncommitted newer file is rolled back just like an uncommitted chest save, which prevents items moved between the old chest and the newer vault from existing in both. |
| After the chunk is committed | Main new, backup old | New `storeVersion` | Loads main; backup stays as the last-good copy for the next save. |
| First migration from an inline chunk store | External file written, chunk still inline until its save | Inline store | Until the chunk saves, the inline store is still the authoritative copy. A crash leaves that old chunk intact and the external file is an unreferenced orphan; the next load migrates again without loss. Once the chunk carries the reference, the store is external. |
| Main cut off or unreadable, backup good | Damaged main, good backup | Matching or older | Loads the backup and repairs main; logs the recovery. |
| Both copies damaged | Damaged main/backup | Any | The tile reports `damaged()` / `storeDamaged()`, `itemStore().isDamaged()`, refuses every insert/extract (returns zero), and saves only the damaged marker. Neither file is deleted or overwritten and no exception escapes. |

`FileDescriptor.sync()` is best effort and directories are not fsynced (Java/Windows do not expose
that portably). On a file system that ignores fsync the last few milliseconds of a save can still
be lost on power loss, the same limit Minecraft's own region files have.

### One owner per content id (no shared vaults)

`VaultContentClaims` keeps a weak map from world to content id → live tile. A copied chunk tag,
world edit, creative pick-block or backup item can create a second tile pointing at the same id:

- the first live owner keeps the id;
- a second live owner at any position gets a fresh UUID and a copy of the valid store file;
- `invalidate()` and `onChunkUnload()` release the claim, so a broken and placed vault (and a tier
  upgrade) follows the same id;
- a damaged reference stays damaged and is never overwritten by the second owner's copy.

Creative pick-block calls `flushForDrop()` first and returns a reference item without emptying the
original vault. Placing the copy while the original is alive therefore clones the file; breaking
the original releases the claim so placing it follows the original id.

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

- A keyed source remembers its `contentVersion`. A change recomputes that source and applies only
  the differences to the shared map; a mutation made through the view is applied directly as a
  delta.
- A foreign source is walked in slices of at most 64 slots under a 256-slot and 2 ms wall budget
  per `list()` call; the cursor advances in turns until the storage has been checked. The first
  listing builds the snapshot once so callers see the existing network immediately; later
  refreshes and a mutation through the view use the budgeted walk.
- `NetworkCache` only drops a view when a network node or connector-relevant block changes. A
  redstone block beside a cable has no tile entity and is not a network site, so a redstone pulse
  keeps the view and its hits/misses counters unchanged (covered by a counted test).

## Time budgets and turns in machines

- **Item Collector:** sweeps at most 64 entities and 1.5 ms per tick, rotating its cursor; if more
  entities remain it runs again next tick. When the network accepts nothing it stops asking for
  the rest of the sweep, so a full network is not asked once per item on the floor.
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
  are carried to the next tick (`pendingBlocks()`), while the cached plan and trial storage avoid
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
even this worst shape finishes in seconds rather than freezing.
