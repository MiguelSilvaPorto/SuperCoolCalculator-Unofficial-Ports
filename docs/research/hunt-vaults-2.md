# Second hunt of the vault files

Merged `agent/omp/storage-speed` into this worktree (clean auto-merge, no conflicts).
New probes live in `VaultSecondHuntTest` (vault) and `NetworkSecondHuntTest` (storage); every failing
probe is kept as an `@Disabled` test whose reason starts `HOLE hunt-vaults-2`. The existing suites pass.

## 1. Broken vault naming a file — holds
The old sequence (vault written v0, changed, disk fails after the probe, vault broken) now either
writes the file synchronously or `referenceForDrop` returns null and `dropStacks` splits inline.
`VaultFileSafetyTest` plus `breakingWhileTheDiskCannotBeWrittenDropsEverythingInline`,
`breakingALargeFluidVaultWhileTheDiskFailsDropsEveryPartInline` and
`breakingAFileBackedVaultAfterItsFileWasPutAwayStillGivesTheContents` pass, with no item naming a missing file.

## 2. Fluid and energy vaults in files — holds
The shared `TileEntityVaultStorage` path now moves fluid and energy stores out of the chunk.
`fluidVaultWith1600NbtKindsLeavesTheChunkAndReloads`,
`oldInlineFluidAndEnergyVaultsMigrateAndComeBackInline`,
`fileBackedFluidAndEnergyVaultsUpgradeKeepingContents`,
`fluidAndEnergyVaultsInTwoDimensionsDoNotShareFiles`,
`fluidAndEnergyItemCopiesStayIndependent` and `comparatorAndPipeInTheSameTickDoNotLoseOrDouble` pass,
as do the two-dimension and emptied-inline cases of `VaultFileStorageTest`/`VaultFileRandomTest`.

## 3. Old-format nearest version — hole remains
`VaultContentFiles.load` (`VaultContentFiles.java:282-306`) checks exact new-format files and all
new-format older/newer candidates before calling `first()` for old-format files. Sequence: an old-format
world has `id.dat` version 7 (and `.dat.bak` 6) referenced by a saved chunk `storeVersion 7`; the
upgraded server changes the vault, writes new-format `id.<T>.dat` (T > 7), then crashes before the
chunk is saved. On restart `load(id, 7)` finds no new-format `id.7.dat`, sees T as "newer", and loads
it instead of the exact old `id.dat` 7 (or old 6 when 7 is not requested), silently replacing saved
contents. `oldFormatExactVersionBeatsANewerNewFormatFile` and
`oldFormatNearestOlderBeatsANewerNewFormatFile` fail (got 1000, expected 7/6).
Smallest repair: consider old-format versions during candidate selection, or check old-format exact
and older candidates before new-format newer ones.

## 4. Foreign pass under connector changes — hole remains
The first probe passes (`theFirstReportProbeWithAFilterChangeEveryTurnStillReachesTheLastSlot`), and a
second connector does not reset the pass, but `NetworkView.java:709-727,1037-1065,1195-1210` still
advances the cursor over slots that were hidden or not read and stores null. With 4096 slots a pass is
exactly 16 calls; a filter that shows the last slot every other call (or a flow that reads every other
call) always reads slot 4095 on the hidden/EXPORT call, clears the entries, and starts the next pass in
the same phase. The item is never shown although the connector shows/reads it every other call; the
two `aFilterThatShows...` / `aFlowThatReads...` disabled probes fail. Smallest repair: keep raw slot
state independent of visibility (filter when updating entries, not when reading the slot), so a
visibility change can re-add previously hidden slots without re-reading the storage.

## 5. Cleaner — partially holds, two holes
Unreferenced old-format files and emptied vaults now move (`theFirstReportOldFormatFileAndEmptiedVaultFileAreCleaned`
passes), and an item that was never placed or sits in another dimension stays
(`aFileNamedByAnUnplacedItemInAnotherDimensionNeverMoves`, `aFileOfAVaultInAnotherDimensionStaysWhileItsChunkRefersToIt`).
Two holes remain:

- Loading a migrated old-format file calls `VaultContentFiles.keep` (`TileEntityVaultStorage.java:368-379`)
  with `owner == null`, leaving an empty `.keep`. `VaultContentCleaner.java:156-158` then keeps that
  file forever (`migratedOldFormatFileIsStillCleanedAfterTheChunkMovedToTheNewFormat` fails). Repair:
  do not create the mark for ownerless old-format loads; the saved chunk check already protects it
  until the chunk is saved under the new id.
- `VaultContentFiles.used` (`:264-267`) overwrites the empty mark with byte 1 when one copy is placed.
  A copied item still in a player inventory/ender chest/backpack/another dimension then loses its only
  protection: after 30 days `cleanVersioned` (`VaultContentCleaner.java:115-118`) moves the file
  (`aFileNamedByACopiedItemIsMovedAfterAnotherCopyWasPlaced` fails). Repair: scan saved player/region/data
  NBT for `storeId`/`storeVersion` before moving a version, or keep a per-reference mark that placement
  cannot age away while copies exist.

## New parts not covered by the five

- **Synchronous break time — hole.** `referenceForDrop` (`TileEntityVaultStorage.java:416-435`) writes
  a changed vault's whole store synchronously (`VaultContentFiles.write`: gzip BEST_SPEED, fsync, three
  tries) on the server thread. 50 vaults with 256 NBT kinds (600-byte notes) broken in one explosion
  took **701 ms**, **1868 ms** under build load, and **841 ms** alone
  (`breakingFiftyChangedLargeVaultsInOneTickDoesNotStopTheServer`; timing test, name kept, disabled).
  Smallest repair: cap cold synchronous writes per tick and return null so `dropStacks` splits inline
  with no disk work once the budget is spent.
- **Crash / failed async write — hole.** If the store is over `CHUNK_EMERGENCY_LIMIT` and `writeFile`
  fails, `writeStoreToTag` (`TileEntityVaultStorage.java:175-183`) calls `submit(directory, true)`
  (failed job, no thread) and still writes a file reference into the chunk. `await()` returns while
  `thread == null` (`VaultContentWriter.java:72-76,176-190`), the chunk reaches disk naming a missing
  file, and a crash locks the vault (the 1000 items are unreachable even though the chunk saved);
  `aFailedWriteOverTheEmergencyLimitDoesNotLeaveTheChunkNamingAMissingFileAfterCrash` fails. Repair:
  make `await()` retry/complete failed jobs before returning, or do not write a reference for a
  version that neither exists on disk nor is being written.
- **Other crash states, two servers/copied world folders — hold.**
  `stoppingBetweenAnyTwoFileOperationsNeverLosesASavedVersion` (temp partial/complete, new file before
  chunk, chunk before old delete, kept/moved files, saved new/old versions) and
  `twoServersOnCopiedWorldFoldersDoNotShareContent` pass.

## Random games
`VaultSecondRandomTest` (kept) ran **5000 seeds × 60 steps** (author: 1000 × 45; memory chunk tags,
real vault files): 1 test, 0 failures, 793.5 s under shared build load. Every mutation asserts the
returned amount, every break asserts the split drops sum to the vault, and after every crash every
loaded vault and held item must equal the last saved chunk/player model. It does not compare a single
global sum across an unsaved break plus an independently saved player (vanilla chest ordering); I did
not check simultaneous server processes on one folder either.

## Not checked
No game or dedicated server was started; no real explosion/quarry or mod backpack inventory; timing
was measured on this machine only. JUnit result counts come from the XML files after the final build.
