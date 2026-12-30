# Vault repair hunt

Reviewed `agent/omp/storage-speed` at `9a2598cb` against the twelve defects of task 86.
The focused suites I ran (`vault`, storage/network, breaking, status and loading checks) passed:
**115 tests, 0 failures, 0 errors, 0 skipped** (two runs). The findings below were each shown
with a temporary test that failed on `9a2598cb`; those probes were removed afterwards.

## 1. A broken vault can drop an item naming a file that was never written
`versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/vault/TileEntityItemVault.java:424-444`
probes only `canWrite("probe", ...)`, then `submit` starts the real write on another thread and
returns a reference immediately. `VaultContentWriter.java:105-128` parks a failed job with
`thread == null`, and `await()` (`:176-191`) then returns while a chunk save or item pickup
continues.
Sequence: vault has a saved version V0; contents change; the disk fills, or a backup tool
blocks the write after the probe; the player breaks the vault; the worker tries three times and
gives up; the item names V1; it is picked up and saved; crash. Placing it asks for V1, finds
nothing, and `VaultContentFiles.load` falls back to V0 — my probe dropped 77 of 1277 items and
recovered 1200 — or locks the vault if V0 does not exist. Point 2 requires dropping to fall
through to `splitStore` on failure.
Smallest repair: write the new version synchronously before returning a reference (or wait and
verify the file exists), returning `null` from `referenceForDrop` when the write failed so
`dropStacks` splits inline; alternatively make `await` retry failed jobs instead of returning.

## 2. Fluid and energy vaults still cannot leave the chunk and can lose a whole chunk
`TileEntityVaultStorage.java:92-113` writes every fluid/energy store inline (`tag.setTag("store",
...)`) and only adds its size to `countInChunk`; no 8 KiB/256 KiB limit or file move applies to
them. `VaultFluidStore.fillKey` (`VaultFluidStore.java:163`) accepts unlimited distinct
fluid+NBT keys on Singularity (`StorageTier` tanks and perTank are -1). My probe filled 1600
distinct NBT fluids and `writeToNBT` still produced an inline `store` larger than
`CHUNK_EMERGENCY_LIMIT` with no `storeId`. 1.7.10's `RegionFile` silently drops a chunk above
about 1 MiB, so the next load loses every vault in that chunk. The item repair
(`TileEntityItemVault.java:160-200`, `staysInChunk` at `:251-268`) does not cover fluid or
energy blocks.
Smallest repair: give fluid/energy stores the same versioned file reference as item vaults, or
move them out/limit them when the chunk budget is passed, and count them with the same limits.

## 3. Old-format migration picks the newest file instead of the nearest version
`VaultContentFiles.java:403-430`: `first()` starts `best` at the first readable `.dat`. When both
`.dat` v7 and `.dat.bak` v6 are newer than the requested v5, line 419 never replaces v7 with v6
because replacement requires `found < version`. My probe asking for v5 got v7, although the
documented fallback is nearest older, then nearest newer. Sequence: a world saved by c07e550b
does two file saves without a chunk save (main v7, backup v6), crashes, and is opened by
9a2598cb; the chunk still asks for v5 and receives v7. Items extracted or added after v5 can
duplicate or disappear. It logs “recovered”, but loads the wrong version.
Smallest repair: track the best lower version and the best upper version separately in `first`
and choose the lower if present, else the upper; keep both old files.

## 4. A running foreign-storage pass is restarted by connector changes
`NetworkView.java:703-716` sets `passRunning = false` whenever a connector signature (filter
stamp, flow, facing, alive) changes. The next call enters `startPass` (`:787-796`), whose
`adopt` (`:1010-1017`) calls `initForeignSlots()` and resets `cursor` to 0.
Sequence: a 4000-slot chest behind a connector needs several 256-slot turns; while it is being
read, a filter edit or flow toggle changes the signature on each query. Every call rescans slots
0-255; slot 3999 is never reached (my probe failed after 100 turns), so those items are
permanently invisible and unusable through the network. Point 9 says to let a running pass
finish and then do one more. `NetworkPassTest.aNetworkThatChangesAllTheTimeIsStillReadToTheEnd`
only changes contents through `view.insert`, not connector state, so it misses this.
Smallest repair: on a signature change set a “run again after this pass” flag; do not clear
`passRunning` or reset the cursor mid-pass.

## 5. Old-format files are never cleaned, and an emptied placed vault keeps its file
`VaultContentCleaner.java:62-67` accepts only names with exactly three dot-separated parts
ending in `dat`/`tmp`. Old `<id>.dat` has two parts and `<id>.dat.bak` ends in `bak`, so after
migration they are never moved to `scc_vault/old`; my probe got `false` for a 31-day-old
old-format file. Also `TileEntityItemVault.java:182-186` allows inline storage only while
`contentId == null`; once a vault is file-backed, emptying it still writes empty versions and
its saved chunk keeps naming them, so `VaultContentCleaner.java:88-92` must keep that file
forever.
Smallest repairs: teach the cleaner the old names (read the version from the old NBT and keep
the file when a saved chunk cannot be excluded), and let a vault whose contents fit inline
again clear its `storeId` and return to the chunk so old files become unreferenced.
