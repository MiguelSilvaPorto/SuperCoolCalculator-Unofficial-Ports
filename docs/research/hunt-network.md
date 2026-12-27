# Network bug hunt

Short report of the joined network (storage, terminal, fluids, autocrafting, controller,
joining events and packet handlers). Only defects with a failing-then-passing test are
listed as fixed; unproven worries are under "Suspicions".

## Fixed bugs

| Severity | Defect | Repair and test |
|---|---|---|
| High | `BlockCalculatorController` bytecode referenced `Minecraft` and `GuiCalculatorController` (`GuiScreen`), so a dedicated server failed while loading the controller block (no Minecraft client classes). | Opening the screen now goes through the sided proxy (`CommonProxy.openCalculatorControllerGui`). `ServerClientSeparationTest` loads server classes in an isolated loader that blocks `net.minecraft.client.*` and `cpw.mods.fml.client.*`. |
| High | A failed craft could leave a produced item or a returned container in an export-only (`flow = EXPORT`) connector and still restore the inputs, duplicating items; restored inputs could also disappear into the export-only sink. | `NetworkView` records which connectors accepted an insert (`InsertPart`) and `CraftExecutor` withdraws those parts before rollback; returned inputs go through `insertReadable`. `CraftOnNetworkTest.failedOutputIntoAnExportOnlyChestIsNotLeftBehindWhileInputsReturn`. |
| Medium | Two connectors on one chest with different read filters lost items hidden by the higher-priority connector; `filterReads` with exact (`x:`) entries hid wrong damage/NBT variants; `slotUsage` counted distinct items instead of slots and failed to deduplicate shared/overlapping slots. | Read views now use a visibility-aware `seen` set and slot keys (`ConnectorRef`, `InventoryBulkStorage`, `DrawerBulkStorage`, `SingleItemBulkStorage`, `StorageLogic`). `NetworkViewTest` tests the filter union, exact filtering and slot usage. |
| Medium | The cached network missed a newly loaded chunk next to a non-cable network node (terminal, standalone connector, controller), because only cables recorded unloaded neighbours. | `NetworkScanner` records unloaded neighbours for every network node. `NetworkCacheChunkTest.unloadedNeighbourChunkOfAConnectorDropsTheViewWhenItLoads`. |
| Medium | `NetworkView` stopped recording unloaded neighbour chunks after 64 entries (display cap), so loading a chunk beyond that left a stale network cached. | All neighbour chunks are tracked for invalidation; only the displayed asleep list is capped. `NetworkCacheChunkTest.chunksBeyondTheDisplayedAsleepListStillInvalidateTheView`. |
| Medium | `StorageAccess.Storage.capacity()` ignored the stack limit of an item already in a plain inventory slot, reporting 64 for unstackable tools and 16-stack items. | Capacity now reads the slot's prototype. `StorageAccessForeignTest.capacityOfPlainInventoryUsesTheStackLimitOfItemsAlreadyInSlots`. |
| Medium | `ItemFilter` cached ore-dictionary (`t:`) decisions per `Item`, ignoring damage-dependent ore names. | Ore rules are evaluated per stack; the cache is only used for item-only rules. `ItemFilterTest.oreRulesCheckEachStackInsteadOfCachingOneDecisionPerItem`. |
| Medium | `FluidStoreAdapter` was not connected to `craft.FluidStore`, leaving fluids out of the joined autocrafting path. | The adapter implements `craft.FluidStore` and converts `craft.FluidKey` to the fluid key. `FluidNetworkTest.adapterAlsoImplementsTheCraftFluidStoreWithNbtKeys`. |
| Medium (speed) | `NetworkCache.invalidateChunk` rescanned all sites of a view once per site entry in the view: O(sites^2) per chunk event. 30 unrelated chunk invalidations on a 3000-node view took ~5.6 s in the test (method time), ~170 ms each. | One `touchesChunk` check per unique view; the same test now runs in 0.013–0.065 s (test method ~5.58 s before). `NetworkCacheChunkTest.invalidatingAnUnrelatedChunkOnALargeNetworkStaysLinear`. |
| Medium (speed) | `NetworkView.addConnector` insertion sort was O(connectors^2); a dense 4096-cable x 6-part network (24576 connectors) scanned in 5687 ms. | Connectors are appended and sorted once with a stable priority sort; the same scan takes 23–45 ms (~125–240x faster). `NetworkPerformanceTest.denseNetworkWithSixConnectorPartsPerCableScansWithoutQuadraticInsertion`. |

## Measurements

`NetworkPerformanceTest` builds 300 loaded chests (8100 slots, 300 cable nodes with
connectors) and measures the work one open terminal repeats on its 10-tick poll:
`NetworkFluids` construction/list + `NetworkView.list()` + `TerminalDeltaTracker.matches`:

- 300 chests (8100 slots): isolated cold-JIT run scan = 22.4 ms, poll = 4.52 ms
  (0.45 ms/tick amortised); full-suite warmed run scan = 0.92 ms, poll = 5.72 ms
  (0.57 ms/tick). The poll interval is 10 server ticks
  (`ContainerTerminal.POLL_INTERVAL_TICKS`), and the poll work measured is
  `NetworkFluids` construction/list + `NetworkView.list()` +
  `TerminalDeltaTracker.matches`.
- Dense 4096 cable nodes x 6 connectors (24576 connectors): scan 5687.6 ms before,
  44.8 ms in the isolated run and 23.4 ms in the full-suite run after the one-sort fix.
- 3000-node view, 30 unrelated chunk invalidations: 5.58 s method time before,
  ~0.065 s isolated / ~0.013 s full-suite test time after.

## Attacked without a finding

- Double chests from both halves, one half unloaded, normal/trapped chest separation,
  shared ender chest identities; existing tests and the new seen/slot-key path agree.
- Two connectors on one chest with different flow (import-only/export-only), filters and
  priorities for insert/extract/list; the read-filter union bug above was the only failure.
- Storages that throw, swap stacks, merge elsewhere, no-op writes, return shared stack
  objects, Infinity Chest > 2^31 items, stack sizes 1/16/64, NBT identity; existing
  storage/failure tests still pass.
- Fluid handler identity across two sides (the existing contract deduplicates by handler
  identity), NBT fluid keys, container/fluid random conservation, Topology/caches on
  block changes and world unload hooks; reviewed and existing tests pass.
- Terminal click and fluid click conservation/random tests, protocol size/trailing-byte
  validation, slot/area/button bounds, open-container/distance checks in terminal and
  fluid click handlers; no proven cheat lost or created items.
- Server class loading: all other server-registered blocks, messages and handlers load in
  `ServerClientSeparationTest` without Minecraft client classes.

## Suspicions (not proven, no code changed)

- `ControllerActionMessage.Handler` calls `world.getTileEntity(x, y, z)` before checking
  `blockExists` and before the 64-block reach check; a crafted coordinate could force a
  chunk lookup/generation. No test harness for a fake server `World`/`EntityPlayerMP` was
  added, so this is not claimed as proven.
- `ConnectorActionMessage.Handler` does not require the connector window to be open
  (`player.openContainer` match); it only checks distance/blockExists. Also priority
  addition uses plain `int` addition (overflow in `ACTION_ADD_PRIORITY` /
  `ACTION_ADD_TAKE_PRIORITY`), though the result is clamped to the allowed range.
- `TerminalClickMessage.fromBytes` has no total wire-byte cap like
  `TerminalFluidClickMessage`; `PacketBuffer` caps the decompressed NBT at 2 MB, so the
  exposure is bounded.
- `CraftPlanner` has no seed handling for a recipe whose output is also one of its
  consumable inputs when the recipe produces more of that item than it consumes (e.g.
  `1 self + 1 base -> 2 self` with one `self` in stock). Existing cycle tests cover the
  no-stock and one-for-one cases; changing this affects planner scoring broadly.
- `NetworkFluids` uses `FluidNetwork`'s default work limit (64) for both simulation and
  real calls. If a fluid is only in a tank beyond the first 64 entries, `list()` shows it
  but the terminal simulation can return 0 and refuse the click. The existing fluid
  network test pins the 64-node simulation cap.
- `UpgradeRun` sets `giveBackFailed` when `storage.give` refuses a stone, but no caller
  surfaces or retains the stone beyond that flag; a permanent refusal (for example an
  import-only connector) leaves the stone outside the network. The `Storage.refuseGive`
  test helper is unused.
- `TerminalFluidClicks` can return a leftover empty container on the cursor when a
  shift-click fill fails and both the player inventory and network reject restoring the
  container, replacing a different non-container cursor stack. This path needs a lying
  player inventory and is not covered by a test.
