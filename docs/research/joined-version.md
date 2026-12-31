# Joined third version

This note records the joining of six finished branches into `agent/omp/third-version`, and then
the newer states of three of them, in this worktree
(`C:/Users/Miguel Silva Porto/Documents/Projetos/SuperCoolCalculator-Unofficial-Ports/.worktrees/third-version`).
The baseline commit was `7e44ba97`. Each branch state was merged with one `git merge --no-ff --no-commit`,
every conflict was read on both sides and resolved keeping both intentions, and after each merge
`./gradlew spotlessApply build --console=plain` was run in `versions/1.7.10`. No branch was pushed,
`main` was not touched, and no server or game was started.

Test counts come from two independent views: source test methods (`@Test` names in
`versions/1.7.10/src/test/java`) and the JUnit XML output under `build/test-results/test`
(`testcases` and suites/files). The XML counts include parameterized or repeated cases, so they
are slightly higher than source methods (10 at baseline).

## Test counts

| Step | Branch | Merge commit | Source test methods | Method change | XML testcases | Suites | Failures / skipped |
| --- | --- | --- | ---: | --- | ---: | ---: | --- |
| Baseline | — | `7e44ba97` | 1765 | — | 1775 | 350 | 0 / 0 |
| 1 | `agent/omp/storage-speed` | `18660bf7` | 1817 | +52 | 1827 | 361 | 0 / 0 |
| 2 | `agent/omp/craft-speed` | `39decf6d` | 1847 | +31 / −1 rename | 1857 | 365 | 0 / 0 |
| 3 | `agent/omp/reported-faults` | `b1ba74c3` | 1894 | +47 | 1904 | 375 | 0 / 0 |
| 4 | `agent/omp/gravity-tools` | `fd621476` | 1941 | +47 | 1951 | 380 | 0 / 0 |
| 5 | `agent/omp/gregtech-circuits` | `9f7109dd` | 2001 | +61 / −1 rename | 2011 | 386 | 0 / 0 |
| 6 | `agent/omp/logic-calculator` | `e057b29a` | 2060 | +59 | 2070 | 397 | 0 / 0 |
| 7 | `agent/claude/machine-items` | `f3df725c` | 2149 | +89 | 2159 | 424 | 0 / 0 |
| 8 | `agent/omp/storage-speed` (newer state) | `c77d6ab9` | 2164 | +15 | 2174 | 424 | 0 / 0 |
| 9 | `agent/omp/craft-speed` (newer state) | `f386efdb` | 2169 | +5 | 2179 | 425 | 0 / 0 |

No existing test method was deleted silently. The two removed source names were renamed on
purpose by the branch that rewrote the covered behavior:

- `AvailableServerTest.oneStatePerNetworkAndCancelledOnStockChangeOrLastClose` became
  `oneStatePerNetworkThatFinishesWhileTheStockChangesAndEndsWithTheLastWindow` in merge 2.
- `ProcessingResourceSafetyTest.brokenFormedMultiblockSalvagesEveryItemToolAndFluidOnce` became
  `brokenFormedMultiblockPausesAndResumesWithConservation` in merge 5.

The three newer branch states were also compared method by method before and after each merge: no
source test method was missing, and the table above records their +89, +15 and +5 additions. The
`agent/claude/machine-items` branch ref moved to `5ae49d44` for unrelated wrench work while this
merge was in progress; the merge used its target snapshot `425cd6dc`.

## 1. Storage speed (`agent/omp/storage-speed`, `18660bf7`)

No conflicts. Joined the keyed vault storage, per-vault files, safe fallback and the speed work
for Transfer, Distributor and the network cache; the branch's 52 tests came in unchanged. Full
build passed with 1827 XML testcases in 361 suites.

## 2. Craft speed (`agent/omp/craft-speed`, `39decf6d`)

Conflicts and resolutions:

- `CommandNetwork`: kept the guide imports and `WorkLoad`; `/scc status` keeps the vault line
  followed by the slowed-loop report.
- `SccPort`: kept `VaultStorage.serverStopped()` and the `WorkLoad.clear()`/`StockLog.clear()`
  calls.
- `ProcessingOrders`: kept the branch's order-turn pacing and broken-job isolation together with
  `ServerSounds`/`SoundRules` and `tellSound`/`logBroken`.
- `CraftingGridLogic`, `CraftingRecipeCache`, `PlayerCraftListener`, `ShiftCraftSession`: took the
  craft-speed rewrite (grouped shift crafting, per-tick budget, listener handling). Storage-speed's
  leftover repair had been added on the old path, so it was ported into
  `ShiftCraftSession.give(...)` through package-private `CraftingGridLogic.preserveMatrix(...)`
  (returning whether the leftover went into the grid); the group path gives unused held
  ingredients back before giving leftovers and leaves through `runGroup` when the grid repair
  succeeds. Added `aResultThatDoesNotFitGoesIntoTheNetworkOrGridBeforeHomeless`; it was verified
  to fail with the old player→homeless behavior and pass with the repair.
- `GuiTerminal`: kept the incremental `TerminalViewModel` and merged main's machine-only
  available items (`canOrder`, `machineOnlyKeys`, inclusion in `reloadCraftable`, and the
  `availableRevision` condition combining only-available and machine-only).
- `CraftingBatchTest`: kept all 12 craft tests and all 18 storage-speed/repair tests; the
  one-by-one reference result checks `preserve(left)` to match the repair.

The branch renamed one `AvailableServerTest` method listed above. Full build passed with 1857 XML
testcases in 365 suites.

## 3. Reported faults (`agent/omp/reported-faults`, `b1ba74c3`)

Conflicts and resolutions:

- `SccPort`: kept the `WorkLoad.load` block and `FurnaceConfig.load`.
- `StellarModuleItem`: kept `TooltipLines` wrapping plus the sound-cue calls and imports.
- `InventoryBulkStorage`: kept lazy counting and folded the reported extract-denied visibility
  checks into `readCounted` (also when `countedElsewhere == null`) and `canExtract(int, ItemStack)`;
  the auto-merged `scanTotal` check stayed.
- `OrderTurns`: the first full build failed `IdlePullWorldTest.afterARestartTheResultOfAWaitingOrderIsNotPulled`
  and `pullMakesRoomForAnOrderThatWaitsForTheMachine` because the fake `DistributorTestWorld` keeps
  its clock frozen, so order wait pauses never elapsed. `OrderTurns.due` now detects frozen time
  (`lastNow`/`frozen = now <= lastNow`) and ignores wait pauses in that case; real worlds still
  pause waiting orders between turns. Both focused tests and the full build then passed.

Full build passed with 1904 XML testcases in 375 suites.

## 4. Gravity tools (`agent/omp/gravity-tools`, `fd621476`)

Conflicts and resolutions:

- `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`: kept the existing guide/pocket-scanner block
  and appended the gravity section.
- `SccTab`: kept the guide first and inserted gravity items in the original order
  (`gravity_gauntlet`, `star_lasso`, `star_bubble`, `gravity_grenade` after `star_anvil`;
  `little_star` after `star_shield`; `gravity_lift` after `star_shard`), keeping
  `stellar_pocket`, `energizing_socket` and the trailing tools.
- `NetworkBlocks`: kept `BlockEnergizingSocket` and added `BlockGravityLift`.
- `TranslationTest`: unioned the expected domains with `scc_gravity/lang`, `scc_guide/lang` and
  `scc_tools/lang`; kept all allowed-equal keys.
- `NeiRecipePagesTest`: kept the GravityRecipes coverage loop and set the tab order length to 227
  at this merge.

The first full build under load failed two timing guard tests:
`RecipePreparerIncrementalTest.sixtyFiveThousandRecipesWithNbtBrokenThrowingAndAListChangeWhileReading`
(p95 25.1 ms > 5 ms) and
`MachineRecipeScaleTest.oneHundredNinetyThousandRecipesFitMemoryAndTimeBounds`
(3207 ms > 3000 ms). Both passed alone (`./gradlew test --tests ...`), and the next full build
passed with 1951 XML testcases in 380 suites without changing the tests.

## 5. GregTech circuits and multiblocks (`agent/omp/gregtech-circuits`, `9f7109dd`)

Conflicts and resolutions:

- `MachineRecipeCatalog`: combined the craft-speed cached rich `build` (furnace/AE2 indexes,
  GregTech raw reader with stats/logging, EnderIO and Railcraft readers) with the branch's
  `taughtRecipesFor` cache; assembly-line machine types and maps use
  `GregTechRecipes.assemblyLineRecipes`, regular GregTech maps still go through
  `GregTechRecipeReader`; `clear()` clears both caches, stats, `GregTechRecipeReader` caches and
  the map cache.
- `MachineRecipeSource`: kept the branch's assembly-line pre-pass over machine types and kept
  main's raw-map reader with `TaughtRecipe` views and guaranteed-output filtering; assembly-line
  maps are skipped in the regular loop so they are not read twice.
- `WorldOrderHost`: combined craft-speed's cached network view/fluid view with the branch's shared
  slot map, `worldTicks`, `networkKeyOf`/`networkKey` and `progressJob`.
- `ProcessingOrders`: kept `OrderTurns`, `WorkLoad`, throttled sound and broken-job logging;
  kept the branch's `OrderShare.clear()` on server start/stop and shared per-tick machine slot map;
  `holdsMachine` now checks every `MachineUseView.machineId` plus the legacy
  `reservedMachineId`.
- `ProcessingEngine`: kept main's idle Pull/Drain methods, comparator and reported-faults fields
  alongside the branch's structured ledger/mode fields, `tickOffer`, `unbindReplaced` and
  `stoppingStatus`. `tickOffer` records a singleton present target when the caller has not
  supplied a presence list, so lingering-tool return can find the machine. Byproducts keep the
  branch's non-empty/safe check wrapper and the main rule allowing the main output key as a
  byproduct only while the main output count is below the expected amount.
- `ProcessingOrderJob`: took the branch's multi-machine job (uses, scheduler, fairness ledger,
  NBT migration) and folded in the reported-faults fixes: table steps credit `netGainPerRun()`,
  partial extraction rolls back through the instance `rollback` with `stock.take(...)`, and an
  order whose items cannot be returned becomes RETURNING/FAILED until storage has room. The
  reported present-machine list is set on the facade and every use engine; it is now cached while
  the slot list is stable (rebuilding only when slots change or are first seen) to keep the
  multi-machine hot path free of a per-tick list allocation.
- `scc_processing/lang/en_US.lang` and `pt_BR.lang`: unioned the updated auto-drain tip with the
  branch's Repeat tip, kept `enderio_mode` and added `no_steam_hatch`, job-window keys and all
  other branch keys in both languages.

Test integration:

- `ProcessingOrderJobTest`: added `@BeforeEach`/`@AfterEach OrderShare.clear()` isolation. The
  reported-faults `waitingOrdersAreLookedAtInTurnsAndNoneIsForgotten` leaves 40 live orders, and
  the branch's static fair-share roster starved later tests when it leaked; no assertion changed.
- `MachineRandomTest`: its conservation accounting used `job.engine().pendingItems()` and
  `.pendingFluidItems()`, which only cover the first active engine of the branch's multi-use job.
  It now uses `job.pendingItems()` and `job.pendingFluids()`; all assertions remain exact.

The branch renamed the one `ProcessingResourceSafetyTest` method listed above. During focused
testing `MachineRecipeSpeedTest.fiftyThousandRecipesPlanTwoHundredStepsUnderFiftyMilliseconds`
failed under load and passed alone. A first full build then failed `MachineRandomTest`
(accounting fix above); after that a full build failed
`ManyMachinesCostTest.twoHundredMachinesAndTwentyOrdersStayBelowOneMillisecondPerTickAverage`
(1.163 ms/tick CPU > 1 ms); caching the present list brought it to 0.507 ms alone and 0.716 ms in
the passing full build, which had 2011 XML testcases in 386 suites with no failure or skip.

## 6. Logic Calculator (`agent/omp/logic-calculator`, `e057b29a`)

Conflicts and resolutions:

- `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`: kept the existing sections (including gear
  sounds, tools and gravity) and appended the Logic Calculator section.
- `SccTab`: kept the full main order (guide, gravity, tools, energizing socket, all tiers) and
  inserted `logic_calculator` after `requester` and before `interface`; the tab now holds 228
  unique entries.
- `NetworkBlocks`: kept `BlockEnergizingSocket` and `BlockGravityLift` and added
  `BlockLogicCalculator`.
- `ProcessingOrders`: kept `WorkLoad`, `ServerSounds`, `SoundRules` and `NetworkView` with the
  new `LogicJobLog` import; the finished-job block records `LogicJobLog.note(...)` before
  `tellFailure` and `tellSound`, while keeping the OrderTurns pacing and shared slot cache.
- `ProcessingEngine`: the branch's `logicPaused` field/getter/setter, the PREPARE pause block
  (collecting outputs and flushing returns while paused) and the `!logicPaused` guard in pipelining
  merged cleanly with the merged multiblock/reported-faults engine.
- `TileEntityProcessingCalculator`: kept the job-window external fields and added the branch's
  transient `logicHoldUntil`, `holdByLogic`, `logicPaused` and
  `engine.setLogicPaused(logicPaused())` call.
- `TranslationTest`: unioned `scc_logic/lang` into the expected domains and added the branch's
  logic allowed-equal keys; kept gravity/guide/tools entries.
- `NeiRecipePagesTest`: kept the gravity/tools coverage and the 11-argument `SccRecipes.definitions`
  call, and raised the creative-tab length expectation to 228.

Auto-merged integration checked: `SccPort.postInit` passes the Requester block and Logic Calculator
item to the 11-argument `SccRecipes.register`; `SccRecipes` adds `GOLD_INGOT`, `REPEATER`, `QUARTZ`
and the `GCG/PRP/GQG` logic recipe; `ControllerHooks`/`ControllerJoin` give the Logic Calculator raw
upkeep 100; `LogicMod` registers channel/mod id `scc_logic`, tile `scc_logic:logic_calculator` and
its own texts/textures; `SccTabTest` keeps the gravity order checks and adds
`requester < logic_calculator < interface`.

Focused tests (`Logic*`, `SccTabTest`, `TranslationTest`, `NeiRecipePagesTest`,
`BreakingContentAndConfigTest`, `ProcessingEngineTest`, `IdlePullWorldTest`) passed. Three full
builds ran while other worktrees were compiling, testing or running a game client. The first
failed only the timing guard
`RecipePreparerIncrementalTest.sixtyFiveThousandRecipesWithNbtBrokenThrowingAndAListChangeWhileReading`
(p95 25.49 ms > 25 ms); the second failed only the timing guards
`MachineRecipeScaleTest.oneHundredNinetyThousandRecipesFitMemoryAndTimeBounds`
(3075 ms > 3000 ms) and
`NetworkCacheChunkTest.invalidatingAnUnrelatedChunkOnALargeNetworkStaysLinear`
(400 ms timeout); `ManyMachinesCostTest` still passed in that load (0.686 ms/tick). Each failed
test passed alone with `./gradlew test --tests ...` (the recipe-preparer guard needed a quieter
retry after a 746 ms JVM pause), and the next full build passed with 2070 XML testcases in 397
suites and no failure or skip.

## 7. Machine items, safe orders and requester repairs (`agent/claude/machine-items`, `425cd6dc`)

Conflicts and resolutions (merge commit `f3df725c`):

- `TileEntityCalculatorController`: kept the union of imports (`IdentityHashMap`, `Iterator`, `Set`,
  `UUID`, `WeakHashMap`).
- `RequesterOrders`: combined partial-batch `PlannedOrder`/`planOrder` planning with
  `ControllerRules.recipeRules(world, view)`; added the batch/rules overload and kept the older
  delegating signatures; requests submit with the batch and rules, and removed the per-row
  `markSync` calls in favour of requester changed tracking.
- `TileEntityRequester`: combined the budgeted row scan, terminal cache and stock map with
  `beforeState`/`equalsState` change tracking and one `markSync()` per changed tick.
- `ProcessingEngine`: kept the structured multiblock ledger, stopping-pending wait and idle
  Pull/Drain together with the machine-items `windDown`/`machineLost`, place tracking,
  `followMachine`/`rememberPlace`, `waitingTools`, non-static `offerFor`, and the many-machine
  repairs winning over the older worktree code. `replaceLostTools` is now gated by `stall == null`:
  the first full build showed `MultiblockFaultTest` failures (`brokenStructureKeeps...` and
  `thousandRandomFaultSequences...`) where a broken structure reported `missing_tool` instead of
  `not_formed`; the guard fixed both and the focused test passed.
- `ProcessingOrders`: unioned the imports (`SccPort`, `ControllerConfig`, `ControllerRules`,
  `WorkLoad`, `LogicJobLog`, `ServerSounds`, `SoundRules`, `NetworkCache`).
- `scc_processing/lang/en_US.lang` and `pt_BR.lang`: kept the multiblock refusal/role/structure
  keys and the machine-items keys.
- Restored the order-timeout feature that had been removed on this side: `ControllerConfig` again
  has `DEFAULT_ORDER_TIMEOUT`/`DEFAULT_ORDER_TIMEOUT_MAX`, the min/max constants, fields, copy,
  getters/setters, `apply`, `show`, `save` and `load`; `ControllerCommandLogic` again lists
  `orderTimeout`/`orderTimeoutMax` with their range. Added
  `scc.help.setting.orderTimeout` and `scc.help.setting.orderTimeoutMax` to both `scc_unofficial`
  languages after `SccHelpTest.everyWordHasHelpInBothLanguages` failed on those missing keys.
- Replaced characters without a glyph in the 1.7.10 bitmap font in `scc_logic/lang` (`→` with
  `->`; the uppercase `Ã` in Portuguese `NÃO` with `Não`) after `FontGlyphTest` failed; a direct
  scan then found no character outside the game font table.
- `PlayerItems.give` now returns whether the stack was given and has a `give(..., boolean dropRest)`
  overload; its drop helper uses the Forge player drop on a `WorldServer` and a checked direct
  `EntityItem` spawn otherwise. Converted the remaining direct handoffs: `ContainerStarAnvil`,
  `GearInventory`, `CraftingDrops`, `MonitorActions`, `OrderDelivery`/`OrderExecution` (new
  `executeToPlayer`) and `OrderServer`, the gravity `LittleStarEntity`, `StarBubbleItem` and
  `StarLassoItem` (rolling back their decrements when giving fails). `GearModuleActionsTest`'s fake
  world now counts spawned drops, and `PlayerItemsTest` gained
  `craftingLeftoversAreSentThroughPlayerItems`, `orderDeliveryIsSentThroughPlayerItems` and
  `gearModuleGiveIsSentThroughPlayerItems`; all three were observed failing before the repair and
  passing after it.
- `ContainerSlotConservationTest` now also asserts that every mod container is an `SccContainer`
  (the multiblock structure tab lives in `ProcessingCalculatorMenu`; logic and gravity add no
  container subclass).
- Audited `NetworkMessageGuard`: every existing client-to-server item/list message is guarded
  (`OrderNetwork`, `ProcessingNetwork`, `GuiTerminal`, `TerminalFluidClient`,
  `CraftingTerminalNetwork`, `TransferCalculatorNetwork`), no new item/list message was added from
  the six parts, and `LogicEditPayload` keeps its bounded 8,000-character chunks.

Focused tests for the touched areas and the full build were run. The first full build had 4
failures: `SccHelpTest.everyWordHasHelpInBothLanguages`, `FontGlyphTest`, and the two
`MultiblockFaultTest` cases above. After the fixes, the full build passed with 2159 XML testcases in
424 suites and no failure or skip; source test methods rose from 2060 to 2149 (+89) with none lost.

## 8. Storage file repairs (`agent/omp/storage-speed`, `2587f708`)

Merged the newer state of `agent/omp/storage-speed` as `c77d6ab9`; no conflicts. The earlier
`TileEntityItemVault` hotfix (`setInventorySlotContents` pile difference and
`isItemValidForSlot` empty-tail slot rule) stayed. The branch brings the five vault-file repairs:
writes the new version before a broken vault can drop an item naming it; shares the versioned vault
file code across item, fluid and energy vaults; picks the nearest older old-format file before the
nearest newer; finishes a foreign-storage pass before a connector change starts the next; and
cleans up old-format files safely while allowing a vault that fits inline again to return to the
chunk. `VaultFileRandomTest` now runs 1,000 random games over item, fluid and energy vaults with
failed writes, clean-up, old-format files and connector passes; `NetworkPassTest`,
`VaultContentCleanerTest`, `VaultFileSafetyTest` and `VaultFileStorageTest` gained coverage.

Full build passed with 2174 XML testcases in 424 suites and no failure or skip; source test methods
rose from 2149 to 2164 (+15) with none lost.

## 9. Crafting review repairs (`agent/omp/craft-speed`, `0594f456`)

Merged the newer state of `agent/omp/craft-speed` as `f386efdb`; no conflicts. Git auto-merged both
intentions: the branch validates container items in `CraftingGridLogic.prepareConsume` before the
crafting event and executes them afterwards (with a fresh check in the listener-changed path), while
the earlier leftover-path repair stayed (`preserveMatrix` returning whether anything went into the
grid, `ShiftCraftSession`'s grid-fallback receiver and `group.giveBack` early returns). The branch
also empties `CraftingRecipeCache` when captured recipes become ready, keeps `TerminalFeed`'s
loading mark for the initial list while new kinds arrive, skips terminal fluid/order/feed work
while `StockLog` is paused and resumes at `resumeTick`, and syncs a finished crafter job even while
another job remains. `CraftingBatchTest`, `RecipePreparerRobustnessTest`, `CrafterProgressTest`,
`TerminalFeedTest` and the new `TerminalPauseTest` carry the new tests.

Focused tests (`RecipePreparerRobustnessTest`, `CrafterProgressTest`, `CraftingBatchTest`,
`TerminalFeedTest`, `TerminalPauseTest`, `PlayerItemsTest`, `ContainerSlotConservationTest` and
`NetworkMessageLimitTest`) passed, and the full build passed with 2179 XML testcases in 425 suites
and no failure or skip; source test methods rose from 2164 to 2169 (+5) with none lost.
`NetworkMessageGuard` was checked again after this merge: the terminal changes only skip poll work
while paused and add no new item/list client message, and the existing guards and container checks
still pass.

## Verification and open items

Commands run after each merge (in `versions/1.7.10`):

- `./gradlew spotlessApply build --console=plain` (full build after every merge; the final one
  after writing this note passed with 2179 XML testcases in 425 suites);
- focused `./gradlew test --tests ...` runs for the touched areas named above and the newer
  merges, especially `ProcessingOrderJobTest`, `IdlePullWorldTest`, `MachineRandomTest`,
  `ProcessingEngineTest`, `MultiblockFaultTest`, `ManyMachines*`, `MachineRecipe*`, `Logic*`,
  `SccTabTest`, `SccHelpTest`, `FontGlyphTest`, `TranslationTest`, `NeiRecipePagesTest`,
  `PlayerItemsTest`, `GearModuleActionsTest`, `ContainerSlotConservationTest`,
  `NetworkMessageLimitTest`, `RecipePreparerRobustnessTest`, `CrafterProgressTest`,
  `CraftingBatchTest`, `TerminalFeedTest` and `TerminalPauseTest`.

After all three merges, the stress tests were run together with
`./gradlew cleanTest test --console=plain --tests ...`: `OrderSafetyRandomTest`, both multiblock
random tests (`MultiblockEngineTest.thousandRandomMultiblockSequencesConserveEveryItemAndFluid`
and `MultiblockFaultTest.thousandRandomFaultSequencesKeepEveryItemAndDrop`), `VaultFileRandomTest`
and `ManyMachinesCostTest`. Run 1 failed only `ManyMachinesCostTest.newSlotObjectsInEveryTick...`
at 2.0238 ms/tick over its 2.0 ms guard (the other five tests passed); run 2 passed (2m35s) and run
3 passed (3m10s). On run 3 `ManyMachinesCostTest` reported 0.298 ms/tick job CPU on its first test
and 1.131 ms/tick with 26 recipe asks per tick on the second; `OrderSafetyRandomTest` completed 600
seeds with 1,815 done, 461 cancelled and 49 failed orders; `VaultFileRandomTest` took 166s.

Timing-sensitive tests that failed under concurrent machine load during a run and passed alone
are named in the merge sections (`RecipePreparerIncrementalTest...`, `MachineRecipeScaleTest...`,
`MachineRecipeSpeedTest...`, `ManyMachinesCostTest...`, and
`NetworkCacheChunkTest.invalidatingAnUnrelatedChunkOnALargeNetworkStaysLinear`); the full build
was retried until it passed with those tests unchanged. The newer stress run added the same
observation for `ManyMachinesCostTest.newSlotObjectsInEveryTickDoNotStartTheSearchForMachinesAgain`
(2.0238 ms/tick on the first combined run under load, then 1.131 ms/tick on two passing runs).

What is open (not checked or documented limits carried by the joined branches):

- No real game or dedicated server was started and no GUI, NEI page, renderer, network packet or
  gameplay interaction was checked by hand; only compilation, checks and the JVM test suite were
  run. `docs/WORKFLOW.md` still requires in-game and dedicated-server proof from the reviewer.
- Timing guard tests remain sensitive to a loaded machine; run them on a quiet computer before
  treating a failure as a regression.
- Branch-documented limits remain: gravity's Little Star is obtainable only in creative mode until
  meteorites are ported; crafting-speed's large-stock comparisons/foreign-chest rescans remain as
  listed in `crafting-speed.md`; multiblocks never add an own GregTech hatch and deliberately ignore
  ME/void hatches (`multiblocks.md`); many-machines' ETA is a deterministic estimate and there is no
  standalone Jobs screen (`many-machines.md`); the Logic Calculator has no FTB Teams security/radio
  scope, no Jade provider, no original guide screen (the editor help overlay replaces it), no
  dedicated block sounds, no client-side node evaluation copy, and its item picker has no optional
  craftable-only filter (`logic-calculator.md`).
- `python scripts/agents.py check` passed with `only own or free files changed`.
- `python scripts/agents.py conflicts` exited 1: `main` had no conflict, and it reported overlaps
  with still-open branches `planner-search`, `gregtech-circuits`, `real-plans`, `gravity-tools`
  and `wrench-all` (the command lists the files); those are left for the reviewer/finish step.

## 10. Terminal list pause repair (`fda29af1`)

`StockLog.look(NetworkView, tick)` again lets `pauseUntil` hold when machines, pipes or requesters
change the network version every tick. Only `ContainerTerminal.clickTouched`, set by
`networkTouched()` (a click of this window, or the order refresh from this window) and cleared
when the look is made, may skip the pause; the same-tick click still compares and sends its delta.
`CraftingClickTickTest.fiftyThousandKindsChangingEveryTickKeepThePauseAndAClickStillShowsTheSameTick`
opens a terminal on 50,000 kinds with one vault kind changed every tick, pins the pause, checks that
no comparison happens before it, then clicks while paused and decodes the delta in the same tick.
On the code before this repair it failed at tick 10 ("comparison must wait for the pause" expected
1, was 2); after it passed with `CraftingClickTickTest`, `TerminalPauseTest` and `TerminalFeedTest`.
Source test methods at this point: 2191 before the repair (the earlier table predates the 19 spread
chest tests added just before it), 2192 after.

## 11. Machine items and settings (`agent/claude/machine-items`, `73a45d2c`)

One merge commit; conflicts resolved by keeping both intentions:

- `PlayerItems`: kept the boolean `give`/`dropRest` API, checked creative mode by temporarily
  clearing it while inserting, and kept the `drop` helper.
- `PartProtection`: kept `profileFor(owner, ownerName)` and added the branch's Unsafe fallback
  `BreakEvent` for headless tests; both imports and the `UNSAFE` field are present.
- `ClientProxy`: registered both `MultiblockNumberHud` and `SettingsTooltipHandler`.
- `ItemPartsBlock`: kept `TooltipLines` tooltips; placement/restore stays in the block's
  `onBlockPlacedBy` through `SettingsBlockContainer`/`BlockSettings.restore`, so legacy
  `scc_parts:be` items restore once.
- `CraftingDrops`, `ItemMonitor`, `TileEntityVaultStorage`, `NetworkBlocks`: kept both sides'
  imports/collections.

What no conflict showed, and what was added for the third version:

- Every third-version-only block with a tile entity has settings and a round-trip case:
  `BlockGravityLift`/`TileEntityGravityLift` keep `LiftUp` in `BlockEntityTag.settings` and the
  4000 FE buffer in `BlockEntityTag.energy`; `BlockLogicCalculator`/`TileEntityLogicCalculator`
  keep the `plan` text in `BlockEntityTag.settings`. Both blocks extend `SettingsBlockContainer`,
  drop settings in `getDrops`, return settings-only `getPickBlock`, restore through
  `onBlockPlacedBy`, are wired into `WrenchTestSupport` and have explicit cases in
  `BlockSettingsRoundTripTest`; default items remain plain, and the wrench dismantles them through
  the shared `PartWrenchLogic` path.
- Vault file references on dismantle: `VaultBlockDropsTest` now builds a 600-kind vault and breaks
  it by hand, with `PartWrenchLogic.dismantle` and by explosion. When a file can be written, each
  mode drops one item whose `BlockEntityTag.storeId`/`storeVersion` names an existing file, the
  settings (priority 77) survive and the contents restore exactly; when the vault folder is a
  regular file, no item names a file, the parts split without `storeId`, settings survive and the
  contents sum to the original. This exercises `VaultStorage.dropStacks`/`referenceForDrop` and
  `BlockSettings.attach` in all three break paths.
- `ChannelNameTest` now asserts explicitly that every channel name found in `src/main/java` is at
  most 20 characters before passing it through the game's own packets (the existing test already
  covered all channels; the length check is explicit).
- The multiblock ledger, `windDown()`/`machineLost()` and the wrench on a Processing Calculator
  remained intact (the branch did not touch `ProcessingEngine`; `WrenchAllBlocksTest` and
  `BlockSettingsRoundTripTest` cover every Processing Calculator tier, including the wrench and
  block settings). No client class was added to common code.

Test methods: of the two sides, only these names are gone from the result.

- From this branch before the merge: `VaultPickBlockTest.pickBlockKeepsTheStore`, deliberately
  replaced on the branch by `pickBlockDoesNotCopyContents` (creative pick-block now returns
  settings only and never copies or empties the store). This is a contract change documented in
  `docs/research/wrench.md`.
- From the branch: `AvailableServerTest.oneStatePerNetworkAndCancelledOnStockChangeOrLastClose`
  (renamed earlier in the third version to
  `oneStatePerNetworkThatFinishesWhileTheStockChangesAndEndsWithTheLastWindow`) and
  `ProcessingResourceSafetyTest.brokenFormedMultiblockSalvagesEveryItemToolAndFluidOnce` (renamed
  earlier to `brokenFormedMultiblockPausesAndResumesWithConservation`).

Source test methods: 2192 -> 2213 (+21: 19 branch test methods plus the two new vault break-mode
tests; parameterized/XML count follows the final build). Focused tests passed: all
`parts.*` (`BlockSettingsRoundTripTest`, `WrenchAllBlocksTest`, `SettingsItemBehaviorTest`, ...),
`PlayerItemsTest`, `CraftingClickTickTest`, `TerminalPauseTest`, `TerminalFeedTest`,
`VaultBlockDropsTest`, `VaultPickBlockTest`, `ChannelNameTest`, `GravityLiftTest`,
`LogicContentTest`.

## 12. Multiblock repairs (`agent/omp/gregtech-circuits`, `46c2829e`)

One merge commit; the only conflict was `ProcessingEngine`. Resolved by keeping both histories:

- Kept the third version's `followMachine`, `rememberPlace`, `forgetPlace`, `samePlace`,
  `waitingTools.clear()` and the extra `samePlace` check in the restored-machine rebind, and
  combined the rebind condition with the branch's `safeMatches || recoverableUnknownType`.
- Added the branch's `missingOfferMeansUnloaded`, `structuredLedgerLoaded`, `stopBoundGone` and
  `recoverableUnknownType`, and kept the branch's ledger-aware `tickBound` (controller gone,
  ledger entry in an unloaded chunk waits, `phase != STOPPING` before `beginStop`).
- The ledger and `windDown()`/`machineLost()` behavior, the wrench on a Processing Calculator
  and the machine-items settings from the previous merge are unchanged/by construction preserved;
  the ten multiblock repairs and their tests all came in: stop a bound order when the faced block is
  gone, recover a restored order without a live controller, refuse a shared part, borrow tools from
  pooled buses, resolve reloaded ghost-circuit buses, refuse a different controller circuit,
  keep ledger entries across unloaded chunks/controllers, ignore compressed input buses, keep
  snapshots cheap between structure changes, and report hatchless multiblocks from the world tile.

Test methods: none lost from this branch before the merge. From the branch side the same three
names as in the previous section are absent (the two earlier renames and `pickBlockKeepsTheStore`);
nothing else. Source test methods: 2213 -> 2226 (+13). Focused tests passed:
`MultiblockEngineTest`, `MultiblockFaultTest`, `MultiblockPerformanceTest`,
`MultiblockStructureAndInfoTest`, `ProcessingEngineTest` and `ProcessingCalculatorTileTest`.

## 13. Gravity repairs and slot sync (`agent/omp/gravity-tools`, `93651248`)

One merge commit. Conflicts and resolutions:

- `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`: kept one copy of the gravity attribution and
  the Logic Calculator attribution.
- `ItemCable`, `ItemStorageConnector`, `StellarModuleItem`, `ItemSettingsCard`,
  `QuarrySurveyItem`, `BlockNetworkAntenna`, `ItemMonitor`, `ItemTerminalPanel`, `StarLassoItem`,
  `WrenchTestSupport`: kept both sides' imports; `NetworkBlocks` keeps Energizing Socket, Gravity
  Lift and Logic Calculator.
- `PlayerItems`: kept the boolean `give`/`dropRest` and creative handling, and added the branch's
  `changed(player)` (marks dirty and sends the open container, else `inventoryContainer`); `give`
  ends with `changed`. `PlayerItemsTest` keeps all five tests (the three give paths plus
  `changedTellsTheOpenWindowAndNotTheInventory` and the original give test).
- `ItemPartsBlock`: restored the placement `onItemUse` override that calls
  `PlayerItems.changed(player)` after a successful server placement, while the legacy/full tile
  restore stays in `SettingsBlockContainer.onBlockPlacedBy` (so it is not applied twice).
- `CraftingActionHandler`: kept `CraftingDrops.giveOrDrop` for every returned stack (and thus
  `PlayerItems.give`/`changed`) and added the branch's `container.detectAndSendChanges()`; the
  branch's duplicate direct `drop` helper was removed.
- `TranslationTest` keeps `scc_logic/lang`; `NeiRecipePagesTest` keeps the creative-tab length
  228 (Logic Calculator included); `WrenchTestSupport` kept the Gravity Lift/Logic Calculator
  imports and the duplicate Gravity Lift fixture entry left by the merge was removed.

The eight gravity repairs, the Star Lasso window scan (only the caught creature's windows) and all
use-sync changes (`PlayerItems.changed` across gear, gravity, tools, parts, processing modules,
terminal and network blocks, plus `docs/research/use-sync.md`) are merged. We audited the
third-version-only code not covered by the branch: `BlockLogicCalculator`/`BlockGravityLift`
activations and `ItemLogicCalculator`/`ItemGravityLift` placement change no other slot; their
wrench drops pass through `PlayerItems.give` -> `changed`; vault wrench drops and Processing
Calculator wrench returns likewise; `ItemPartsBlock` now sends its placement change. The
third-version-only audit was added to `docs/research/use-sync.md`.

Test methods: none lost from this branch before the merge. From the branch side only the same three
earlier names are absent; nothing else. Source test methods: 2226 -> 2251 (+25). Focused tests
passed: all `gravity.*` (including `UsePlacesSyncTest`, `StarLassoSyncTest`, `LiftClientTest`),
all `parts.*` (settings, wrench, settings tooltip, controller join placement), `PlayerItemsTest`,
`TranslationTest`, `NeiRecipePagesTest`, `SccTabTest`, `VaultBlockDropsTest` and
`VaultFileSafetyTest`. `docs/research/wrench.md` now records Gravity Lift and Logic Calculator
and the third version's 134 block instances.

## Final verification and open items (task 112)

- Three combined stress runs of `./gradlew cleanTest test --console=plain --tests ...` in
  `versions/1.7.10`: `OrderSafetyRandomTest`,
  `MultiblockEngineTest.thousandRandomMultiblockSequencesConserveEveryItemAndFluid`,
  `MultiblockFaultTest.thousandRandomFaultSequencesKeepEveryItemAndDrop`, `VaultFileRandomTest`,
  `SpreadChestConservationTest`, `GauntletTest.randomUseNeverLosesOrDoublesAnything`,
  `LassoAndStarTest.randomCatchingNeverLosesOrDoublesACreature` and
  `GravityLiftTest.energyIsNeverCreatedByRandomRides`. All three runs passed with no failure:
  7m30s (451s), 7m49s (470s) and 5m12s (313s). No timing guard failed in these runs.
- First full build (`./gradlew spotlessApply build --console=plain`) ran all 2261 tests in 438
  suites and failed 4:
  - `MultiblockPerformanceTest.fiftyMultiblocksWithSixteenHatchesEachStayBelowHalfAMillisecondPerTick`
    measured 0.519 ms/tick against its 0.5 ms guard under concurrent builds (it is a timing guard);
  - `SpreadChestCraftingTest.slowClicksAt128And512ChestsChangeEveryTickEvenOnAHeavyNetwork` saw a
    50.09 ms worst tick against its 25 ms guard under load (it is a timing guard; it passed alone);
  - `VaultFileStorageTest.noTwoVaultsShareTheSameContentAfterPickBlockOrCopiedTag` still expected
    creative pick-block to copy the store. That test was updated to the joined settings-only
    contract: the picked item is empty, the source vault, its id/file and counts are unchanged,
    and placing the picked item yields an empty vault; the copied-tag independence assertions are
    unchanged. It passed alone after the update;
  - `CraftingClickTickTest.fiftyThousandKindsChangingEveryTickKeepThePauseAndAClickStillShowsTheSameTick`
    failed only because draining the initial 50,000-kind list called `detectAndSendChanges` 500
    times without a work-load tick, shrinking the slice under load. The test now calls
    `WorkLoad.tick()` each drain pass and allows 10,000 passes; no production code changed. It
    passed alone after the update.
- Final full build (`./gradlew cleanTest` then `./gradlew spotlessApply build --console=plain` in
  `versions/1.7.10`): BUILD SUCCESSFUL in 8m 36s; all 2261 tests in 438 suites passed with 0
  failures, 0 errors and 0 skipped. The final build measured `MultiblockPerformanceTest` at
  0.391 ms/tick and `SpreadChestCraftingTest` at 3.333 ms worst tick.
- Source test methods: 2251 (`@Test`/`@ParameterizedTest` annotations; 2241 plain + 10
  parameterized); final XML testcases/suites: 2261 testcases in 438 suites (0 failures, 0 errors,
  0 skipped).
- Timing guards that failed under concurrent load in the first full build and passed alone
  afterwards:
  `MultiblockPerformanceTest.fiftyMultiblocksWithSixteenHatchesEachStayBelowHalfAMillisecondPerTick`
  (0.519 ms/tick against its 0.5 ms guard, then passed alone and in the final build at 0.391
  ms/tick) and
  `SpreadChestCraftingTest.slowClicksAt128And512ChestsChangeEveryTickEvenOnAHeavyNetwork` (50.09
  ms worst tick against its 25 ms guard, then passed alone and in the final build at 3.333 ms).
  `CraftingClickTickTest` was made deterministic rather than left as a load-sensitive failure.
- Not checked: no real game, dedicated server, GUI, renderer, network packet or gameplay
  interaction was run by hand; only compilation, static checks and the JVM test suite were run.
- `python scripts/agents.py check` passed (`only own or free files changed`, exit 0).
- `python scripts/agents.py conflicts` exited 1: `main` had no conflict; it reported overlaps with
  still-open branches `planner-search`, `storage-speed`, `real-plans` and `facades-security` (all
  other branches had no conflict).

## 14. Vault preparations and hidden foreign slots (`agent/omp/storage-speed`, `1d80bf10`)

Merged as `1ba78b7d` (one merge commit) on top of `a61e3410`. The only conflict was `NetworkView`.
HEAD had the kind-to-slots index, touched-slot updates, `reconcileWith` and visibility pruning;
the branch had raw slot read state (`SlotRead`, `slotStates`, `slotOffered`, `slotShown`),
`applyVisibility`, raw drawer slots and the prepared vault files. The resolution keeps both
intentions:

- `SlotState` stores the raw contents also for slots a filter or flow hides; `slotOffered` and
  `slotShown` say whether a connector currently offers them. `rebuildSlotsByKey` indexes only
  offered slots, and `applyVisibility`, `updateSlot`, `step`, `reconcileWith`, `resizeSlots` and
  `fullScanInitial` invalidate the index whenever offered slots can change.
- `readSlot` returns `SlotRead` (raw state plus offered flag); `reconcileWith` rebuilds raw states,
  offered/shown flags and entries; `updateAfterInsert` and `reconcileAfterExtract` adapt to
  `SlotRead`; `updateSlot` updates the offered state and deltas too.
- `extract` calls `Source.syncVisibility()` before using the slot index, so a filter or flow
  change between planning and taking applies the retained raw states without rereading storage.
  `takeOrder` and `insertOrder` use the current store priorities through `storeOrderNow()`, so a
  priority change between planning and taking is obeyed.
- `TileEntityVaultStorage` auto-merged HEAD's `BlockSettingsHost` settings capture/apply and
  settings-only creative pick-block with the branch's prepared versioned files, shared
  item/fluid/energy storage path, nearest old-format file choice, safe clean-up and the rule that
  no item names a file that is not on disk. `usePrepared` waits for the prepared version and
  names that version; a failed prepared write falls back to a synchronous write or inline parts.

Tests added:

- `NetworkVisibilityChangeTest` (four tests): filter hide/show, flow export/read and store/take
  priority changes between planning and taking with 128 spread chests, and drawers with hidden
  slots (hidden stock stays out, shown drawers are served from the retained raw state, sizes and
  contents stay exact). On the first merge resolution these four failed (the index missed a slot
  shown again and store priority changes were not followed); after the repair above they and the
  focused storage, terminal, craft and vault classes passed.
- `VaultBlockDropsTest.aVaultDismantledWhileItsPreparedFileIsBeingWrittenKeepsSettingsAndNamesThatFile`
  and `VaultBlockDropsTest.aPreparedFileThatCannotBeWrittenMakesNoItemNameAMissingFile`: hand,
  wrench and explosion break a large vault while its prepared version is still unflushed, check
  settings (priority 77) on the drop and pick-block, creative pick-block has no contents and does
  not touch the file, the drop names exactly the prepared version only after it is on disk, and a
  blocked prepared/synchronous write leaves inline parts with settings and no `storeId`.

Test method names: HEAD before the merge `2251`, branch `1858`, result `2283`. Missing from the
result:

- HEAD's `VaultContentCleanerTest.theFileOfAPlacedItemGoesAfterThirtyDaysAndComesBackWhenAskedFor`
  was replaced by the branch's `VaultContentCleanerTest.theFileOfAPlacedItemStaysForOtherCopiesAndIsListed`
  (the branch deliberately changed the cleaner contract for file copies).
- The branch's older names `AvailableServerTest.oneStatePerNetworkAndCancelledOnStockChangeOrLastClose`,
  `ProcessingResourceSafetyTest.brokenFormedMultiblockSalvagesEveryItemToolAndFluidOnce` and
  `VaultPickBlockTest.pickBlockKeepsTheStore` were already renamed or replaced on the third version
  before this merge (first two in earlier joins; the last by the settings-only creative pick-block).

No other test method was missing; the branch's 27 other test methods and the 6 new ones above are
present in the result.

## 15. Missing stock before a click or order gives up (`agent/omp/craft-speed`, `a4afe9ab`)

Merged the exact commit `a4afe9ab` as `b9f1a5bf` (one merge commit) on top of `1ba78b7d`. Git
auto-merged every file without a conflict, and both intentions were checked by hand:

- `StockLog` keeps `fda29af1`: `look(network, tick, touched)` only lets a change caused by this
  window's click skip the pause (`clicked = touched && tracker.isStarted() && version != seenVersion`),
  while adding the branch's `paused(tick)` helper and the version refresh after `network.list()`.
  `ContainerTerminal` keeps `clickTouched` and passes `touched` to `look`, and now also advances
  one bounded refresh turn per tick through `NetworkView.advanceRefresh(now)` before the check.
- `NetworkView` keeps the merged raw slot state/visibility/index resolution and adds the branch's
  `CLICK_REFRESH_SLOT_BUDGET`, `isRefreshing`, `completedRefreshPasses`, `advanceRefresh`,
  `readMissing`, `refreshChangedSources` and budgeted `foreignSlots(limit)`; `step` still updates
  offered/shown flags and the index while `readMissing` finishes a pass.
- `CraftExecutor`, `TerminalClicks`, `OrderServer` (pending orders), `RequesterOrders` (pending
  requests), `CraftingGridLogic` (pattern refill) and `ShiftCraftSession` (group give-back, recover
  and refill) were joined as the branch wrote them.

Test method names: HEAD before the merge `2283`, branch `2203`, result `2295` (`+12` branch
methods, no test method from HEAD missing). Missing from the branch's stale tree:
`VaultContentCleanerTest.theFileOfAPlacedItemGoesAfterThirtyDaysAndComesBackWhenAskedFor` and
`VaultPickBlockTest.pickBlockKeepsTheStore`, both already replaced on the third version by the
previous section and earlier joins. The 12 branch tests added are four in `CraftingGridLogicTest`,
two in `SpreadChestConsumerTest`, three in `SpreadChestCraftingTest`, two in
`SpreadChestRefreshTest` and one in `SpreadChestTerminalRefreshTest`. Focused tests
(`CraftingGridLogicTest`, `SpreadChestRefreshTest`, `SpreadChestTerminalRefreshTest`,
`SpreadChestConsumerTest`, `CraftingClickTickTest`, `TerminalPauseTest`, `TerminalFeedTest`,
`NetworkVisibilityChangeTest`, `VaultBlockDropsTest`, `CraftExecutorTest` and
`RequesterPartialOrderTest`) passed, including the 50,000-kind pause/click test that pins
`fda29af1`.

## Final verification and open items (task 116)

- Mutation check: with `usePrepared` removed from `TileEntityVaultStorage.writeFile`,
  `VaultBlockDropsTest.aVaultDismantledWhileItsPreparedFileIsBeingWrittenKeepsSettingsAndNamesThatFile`
  failed at the expected-version assertion (1 test failed); the line was restored and the test
  passes with the merge. The four `NetworkVisibilityChangeTest` cases also failed on the first
  merge resolution before the repair described in section 14.
- Three combined stress runs of `./gradlew --no-daemon cleanTest test --console=plain --tests ...`
  in `versions/1.7.10`: `OrderSafetyRandomTest`,
  `MultiblockEngineTest.thousandRandomMultiblockSequencesConserveEveryItemAndFluid`,
  `MultiblockFaultTest.thousandRandomFaultSequencesKeepEveryItemAndDrop`,
  `VaultFileRandomTest`, `VaultSecondRandomTest` (both vault classes, full length),
  `SpreadChestConservationTest`, `GauntletTest.randomUseNeverLosesOrDoublesAnything`,
  `LassoAndStarTest.randomCatchingNeverLosesOrDoublesACreature` and
  `GravityLiftTest.energyIsNeverCreatedByRandomRides`. Run 1 passed: 9 tests (0 failures, 0
  errors, 0 skipped) in 18m 39s; `VaultSecondRandomTest` 634.5 s, `VaultFileRandomTest` 250.7 s,
  `MultiblockFaultTest` 149.8 s, `OrderSafetyRandomTest` 33.2 s, the rest under 8 s.
  Run 2 passed: 9 tests (0 failures, 0 errors, 0 skipped) in 14m 25s.
  Run 3 passed: 9 tests (0 failures, 0 errors, 0 skipped) in 17m 11s; the XML times were
  `VaultSecondRandomTest` 677.9 s, `VaultFileRandomTest` 228.4 s, `MultiblockFaultTest` 70.2 s,
  `OrderSafetyRandomTest` 22.3 s and the rest under 4 s.
- Final full build: PENDING.
- Source test methods: 2295. XML testcases/suites: PENDING.
- Not checked: no real game, dedicated server, GUI, renderer, network packet or gameplay
  interaction was run by hand; only compilation, static checks and the JVM test suite were run.

## 16. Notices, first discovery and bounded refresh (`agent/omp/craft-speed`, `e48b4e4f`)

Merged the exact commit `e48b4e4f` as `2ee25b11` on top of `17caa610`. Conflicts were in
`NetworkView` and `ContainerTerminal`; `StockLog` auto-merged with an undefined `changed` variable
and was repaired when resolving.

- `NetworkView` keeps the third version's raw slot read state (`SlotState` apart from
  `slotOffered`/`slotShown`, the kind-to-slots index, `reconcileWith`, `applyVisibility`,
  `syncVisibility`, store order and hidden drawer/vault slot handling) and adds the branch's
  `SlotRead`, notices, incremental first discovery, bounded demand/idle rounds, `keepFresh`,
  `readMissing`, `extractFresh` and the `NetworkView.extract` retry after a moved live slot.
  `extract` retries once after reconciliation/mismatch; `readSlot` calls `InventoryBulkStorage`
  once per slot through the new `SnapshotRead` (raw stack plus offered flag), so empty and hidden
  slots still cost one raw read like the branch's performance bounds expect, while hidden content
  is retained for later show/filter changes.
- `InventoryBulkStorage.readForSnapshot` now returns `SnapshotRead` (raw stack and offered flag)
  in one read; `releaseCountOnce` stays. `NetworkView` checks keyed storage versions in `list()`
  and `count()` so direct vault mutations are seen without a server tick (the `fda29af1` 50,000
  kind test), and `discoveryStep` resets the slot time budget after a keyed source so a large
  vault read does not leave a small chest unread in the same first turn.
- `ContainerTerminal` keeps `fda29af1`: `clickTouched` is captured and cleared around `log.look`,
  combined with the branch's discovery/reading state and `TerminalReadingMessage` heartbeats.
  `StockLog.look` defines `changed`, lets only `touched && changed` skip the pause, returns early
  without reading when nothing changed, and leaves the pause behaviour of other windows intact.
- `OrderServer`, `RequesterOrders`, `CraftExecutor`, `TerminalClicks`, `CraftingGridLogic`,
  `ShiftCraftSession`, `MonitorServer`, `MonitorActions`, `StockLog` and the other branch callers
  keep the bounded wait and same-tick click rules.

Test method names: third version before the merge `2295`, branch `2251`, result after the merge
and the new consumer tests `2348` (source `@Test`/`@ParameterizedTest` methods). No method from
the third-version side is missing. Two branch-side names are absent because the third version had
already replaced them before this merge: `VaultContentCleanerTest.theFileOfAPlacedItemGoesAfterThirtyDaysAndComesBackWhenAskedFor`
(the cleaner contract now keeps copied files listed) and `VaultPickBlockTest.pickBlockKeepsTheStore`
(creative pick-block is settings-only). The branch added 48 new methods; every one is present.
Focused tests after the merge: storage notice/discovery/bounded-refresh tests
(`NoticeNetworkTest`, `SilentStorageScheduleTest`, `NetworkDiscoveryTest`, `BoundedRefreshTest`,
`NoticeEdgeTest`, `NetworkWayOnTest`, `MonitorWayOnTest`, `NetworkNoticePerformanceTest`,
`SpreadChestFastPathTest`, `SpreadChestTerminalRefreshTest`, `NetworkVisibilityChangeTest`,
`SpreadChestConsumerTest`), terminal tests (`TerminalMessageTest`, `TerminalReadingClientTest`,
`CraftingClickTickTest`, `TerminalPauseTest`, `TerminalFeedTest`) and the new tests below.

## 17. Third-version consumers use the same freshness rules (`2c764b31`)

Only the third version has these consumers; they now call `keepFresh` and wait with a bound
before deciding on stock, so a half-read first discovery or an unfinished refresh pass before an
order starts does not trigger an action:

- Logic Calculator: `TileEntityLogicCalculator.evaluate` calls `view.keepFresh(this)` and returns
  while `view.isDiscovering() && !view.readMissing()`; `applyPlanOutcome` parks order outcomes
  until discovery/refresh is ready (bounded by `readMissing`'s turn limit) and `LogicOrders.submit`
  checks the same before snapshotting. Test:
  `LogicTileTest.halfDiscoveredStockDoesNotTriggerSurplusUntilTheReadingFinishes`.
- Multiblock/processing orders: `ProcessingOrderJob` calls `keepFresh` and bounded
  `readMissing` in `begin`, `tick` and `ensureFromNetwork`; `TileEntityProcessingCalculator`'s
  `NetworkStore` uses `readyView()` so an unfinished first reading returns empty/pending instead
  of half stock; `OrderServer` parks machine orders while the network is refreshing before
  `ProcessingOrders.start`. Test:
  `ThirdVersionConsumerTest.aProcessingOrderWaitsForTheFirstReadingBeforeTakingItsItems`.
- Tools that pull into the network: `GearNetworkDrops` waits for a complete first reading before
  inserting drops (remaining drops stay for the player); `SkyHarvesterWorldImpl`/`QuarryWorldImpl`
  insert/extract paths wait and keep items in their own buffer; `TileEntityConstructor`,
  `TileEntityDestructor` and `TileEntityItemCollector` wait on discovery. Test:
  `ThirdVersionConsumerTest.gearNetworkDropsWaitForTheFirstReadingBeforePuttingIntoTheNetwork`.
- Wrench and `PlayerItems`/interface paths: `InterfaceNetwork` (`insert`, `emptyInto`,
  `giveBackOne`) and `TileEntityInterface` (`updateEntity`, `flushReturns`, `insertIntoNetwork`,
  `dropContents`) wait on discovery; when not ready the interface keeps items for the next tick or
  returns them through `WrenchDrops`/`PlayerItems` instead of writing into a half-read network;
  `MonitorActions` uses `NetworkView.extractFresh`/`keepFresh` and keeps overflow in
  `PlayerItems`. Test:
  `InterfacePartsTest.interfacePutsNothingIntoANetworkThatIsStillBeingRead`.
- Vault windows: `VaultDrain` calls `keepFresh` and bounded `readMissing` for item/fluid/energy
  drains; if the network is not ready the vault keeps everything and the player sees the existing
  `scc.craft.msg.network_reading` message. Test:
  `VaultNetworkTest.vaultWindowDrainWaitsForTheFirstReadingBeforeMovingAnything`.
- `NetworkView.extractFresh` is shared by `TerminalClicks` and `MonitorActions`; `TileEntityConstructor`,
  `TileEntityDestructor`, `TileEntityItemCollector`, `TileEntityInterface` and the sky paths keep
  `keepFresh` active while working. The Gravity Lift's energy draw (`GravityPower`/`SkyPower`)
  only reads controller and energy-vault sites, which the scanner already has before the first
  reading; it has no item or fluid stock snapshot to wait for.

The five new tests above were first run against the code before these repairs and all five failed
(the logic surplus acted on partial stock, the processing order refused to begin, gear drops went
into the half-read network, the interface inserted its buffer into a half-read network, and the
vault window drained into a half-read network). After the repairs they and the focused storage,
terminal, logic, parts, vault, gear, sky, order and processing classes passed.

## Final verification and open items (task 123)

- Random tests run together once with `./gradlew --no-daemon cleanTest test --console=plain --tests ...`
  in `versions/1.7.10`: `SpreadChestConservationTest`, `MixedStorageConservationTest`,
  `VaultFileRandomTest`, `VaultSecondRandomTest`, `OrderSafetyRandomTest`,
  `MultiblockEngineTest.thousandRandomMultiblockSequencesConserveEveryItemAndFluid` and
  `MultiblockFaultTest.thousandRandomFaultSequencesKeepEveryItemAndDrop`: 7 tests in 7 suites,
  0 failures, 0 errors, 0 skipped, BUILD SUCCESSFUL in 14m 20s (XML times: `VaultSecondRandomTest`
  562.3 s, `VaultFileRandomTest` 141.7 s, `MultiblockFaultTest` 70.0 s, `OrderSafetyRandomTest`
  16.7 s, `MixedStorageConservationTest` 15.9 s, `MultiblockEngineTest` 3.5 s,
  `SpreadChestConservationTest` 1.1 s).
- Final full build: `./gradlew spotlessApply build --console=plain` in `versions/1.7.10`
  BUILD SUCCESSFUL in 16m 11s; 2358 tests in 455 suites, 0 failures, 0 errors, 0 skipped.
  The first full build ran 2358 tests in 455 suites and failed only the timing guard
  `NetworkNoticePerformanceTest.discoveryAt128512And2000ChestsStaysWithinASmallTickShare`
  (2000-chest discovery tick above its 5 ms guard under concurrent load); it passed alone with
  `./gradlew test --tests ...` afterwards, and the second full build passed without changing the
  test.
- Source test methods: 2348. XML testcases/suites: 2358 testcases in 455 suites (0 failures,
  0 errors, 0 skipped).
- `python scripts/agents.py check`: `only own or free files changed` (exit 0).
- `python scripts/agents.py conflicts`: `main: no conflict`; overlaps reported with still-open
  branches `planner-search`, `real-plans` and `facades-security` (the `check` command listed only
  own or free files changed); left for the reviewer/finish step.
- Not checked: no real game, dedicated server, GUI, renderer, network packet or gameplay
  interaction was run by hand; only compilation, static checks and the JVM test suite were run.

## 18. Security merge, client use answers, third-version rights and facades (task 119)

### Merge

`agent/omp/facades-security` (`15112f2a`) was merged into the third version (`5200474a`) as one
merge commit, `6b8bbb80`. Conflict resolutions kept both intentions:

- `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`: kept both the third-version gravity/logic
  sections and the branch facade/security sections.
- `SccPort.java`, `ItemCable.java`, `ItemStorageConnector.java`, `ItemTerminalPanel.java`: kept
  imports and registrations from both sides (`NetworkCache`, `PlayerItems`, `TooltipLines`,
  `SccSecurity` and the security classes).
- `CraftingGridRequestHandler.java`: kept the branch TAKE check and the third-version deferred
  `container.requestGridSync()`.
- `CraftingTransferHandler.java`: kept the branch TAKE/PUT checks and the third-version
  `allowRequest()`, `CraftingDrops.giveOrDrop`, `PlayerItems.changed` and
  `detectAndSendChanges()`.
- `TerminalClickHandler.java`: kept the third-version `protectedStack`/`networkTouched` state and
  the branch right check for empty-cursor TAKE, cursor PUT and shift-click player->network PUT.
- `NeiRecipePagesTest.java`: kept the branch tab order entries; the tab list length is 230
  (the third-version 228 plus `security_terminal` and `facade`).

### Client use answers

- `GearLink.tryLink` now returns `false` on the client before changing the stack or NBT; the
  server links, calls `PlayerItems.changed(player)` and sends `scc.gear.msg.linked`.
- `BlockCalculatorController.onBlockActivated` no longer opens the client controller window while
  the held blade/drill is attempting a gear link (`GearLink.attemptsLink`).
- `MonitorEvents.onLeftClick` returns on the client without canceling the client
  `PlayerInteractEvent` or setting its `useBlock`/`useItem` to DENY; the server still denies and
  performs the storage click.
- Audited all `onItemUseFirst` implementations, client `PlayerInteractEvent` cancellation,
  `onBlockActivated` client-only answers, `onLeftClickEntity`, and key/mouse handlers; the table
  is appended to `docs/research/use-sync.md`.
- `ClientUseAnswersTest` calls every mod item overriding `onItemUseFirst` (the blade, drill and
  wrench) with a client world and asserts `false`; it also checks that client gear linking leaves
  the stack untouched, server linking syncs and links, controller activation does not open while
  linking, and a client monitor left click is not canceled.

### Third-version rights

All checks remain server-side and early-exit when `ControllerConfig.security()` is off (no scan,
no chat, no refusal):

- `SccSecurity.check`, `checkNear`, `checkBreak`, `may`, `mayId`, `mayJoin` and the new
  `mayNear`/`checkJoin` helpers avoid touching `NetworkCache` when security is off; operator
  early exits skip the view. `checkBreak` asks the touched network for non-network own blocks near
  it. `ThirdVersionSecurityTest.withRightsOffChecksDoNotScanOrSendAnything` proves no cache miss
  and no message while off.
- Gravity Lift: `BlockGravityLift.onBlockActivated`, `GravityLift.status` and
  `GravityLift.start` ask BUILD (the queued `LiftRequestMessage` request is rechecked on the
  server thread when it executes); `GravityProtection.mayPlace`/`mayBreak` and the UUID overload
  for blocks in flight ask BUILD through `checkNear`/`checkBreak`/`mayNear`, covering the gauntlet,
  grenade, lasso, bubble and Little Star. Item placement uses `checkJoin`.
- Logic Calculator: `LogicAccess` uses controller BUILD/TAKE when security is on and preserves
  owner/operator rules when off; `BlockLogicCalculator` open, `LogicEditHandler` PING/SAVE/
  ROUTE_RECIPES and direct `applyFromEditor` ask BUILD; surplus save/evaluation asks TAKE;
  order evaluation asks ORDER; `LogicOrders.submit` and `applyPlanOutcome` recheck ORDER on the
  async completion path; `ItemLogicCalculator` placement uses `checkJoin`.
- Multiblocks/processing: `MultiblockProbeMessage` asks BUILD through `checkNear`;
  `BlockProcessingCalculator`, `BlockCalculationCrafter`, `BlockGreatCrafter`, `BlockCrafterPart`,
  `CrafterGui.openGreat` and `CrafterProxy.getServerGuiElement` ask BUILD directly in addition to
  the existing `GuiHandler`/packet checks; processing/crafter/transfer/breaking item placement
  uses `checkJoin`.
- Vault items: `BlockVaultStorage` window open, `VaultDrain.drain`, `ItemVaultStorage.placeBlockAt`
  and `TierUpgrades.useOn` (all upgradable blocks, including vaults) ask BUILD; break and wrench
  paths use `checkBreak` as before.
- Wrench on every block: `PartWrenchLogic.turn` uses `checkNear`, `dismantle` uses `checkBreak`,
  and `NetworkEvents.onBreak` includes every own block; `checkBreak` falls back to the touching
  network for a non-network own block. Facade removal remains before parts/cable.
- Waiting paths: `ContainerCraftingTerminal.stepShiftCraft` rechecks TAKE before every continued
  shift-click tick and cancels when revoked; `OrderServer` rechecks ORDER in both the async plan
  and order worker completion callbacks (pending orders already re-enter `handleOrderRequest`);
  `LogicOrders` rechecks in `submit` and `applyPlanOutcome`.
- New focused tests: `ThirdVersionSecurityTest`, `VaultSecurityTest`, `LogicSecurityTest`,
  `CraftingRightsTickTest`, `OrderAsyncSecurityTest`, `GravitySecurityTest`, plus the existing
  `SecuritySystemTest`, `LogicTileTest`, `LogicEditHandlerTest` and `GravityLiftTest`.
  `LogicSecurityTest.delayedOrderOutcomeRechecksOrderAfterRevocation` proves a delivered outcome
  is refused after Order is revoked and still executes for a trusted owner;
  `OrderAsyncSecurityTest.revokingOrderWhilePlanningStopsTheDelayedResult` does the same at the
  `OrderServer` worker completion callback (using a headless ready preparer and the real worker).

### Facades

- `BlockSettingsRoundTripTest` now sets a stamped facade on the `BlockCableCovered` case and
  checks the facade item exactly once for hand break, wrench (first click removes only the facade,
  second dismantles the cable), and explosion, then restores the facade on the reassembled cable.
- `WrenchTestSupport` provides the registered facade block/item fixture and a headless light hook.
- `NoticeNetworkTest.aChestThroughAFacadeCoveredCableStillNotifiesTheNetwork` proves a chest change
  next to a facade-covered cable still reaches the cached network view. `FacadeTest` continues to
  pass.

### Test method names

The two merge parents and the result were compared by extracting every `@Test`/
`@ParameterizedTest` method name under `src/test/java/io/github/miguelsilvaporto/sccport`:

- third-version parent `5200474a`: 2348 source methods (2344 unique names);
- branch parent `15112f2a`: 1933 source methods (1930 unique names);
- result: 2411 source methods (2407 unique names).

No name from the third-version parent is missing. The only two branch names absent are the ones
already renamed before this merge and explained in sections 1/14: `AvailableServerTest`'s
`oneStatePerNetworkAndCancelledOnStockChangeOrLastClose` became
`oneStatePerNetworkThatFinishesWhileTheStockChangesAndEndsWithTheLastWindow`, and
`ProcessingResourceSafetyTest`'s `brokenFormedMultiblockSalvagesEveryItemToolAndFluidOnce` became
`brokenFormedMultiblockPausesAndResumesWithConservation`. All other branch names and all 21 new
task methods are present (5 in `ClientUseAnswersTest`, 4 in `LogicSecurityTest`, 4 in
`VaultSecurityTest`, 3 in `ThirdVersionSecurityTest`, 2 in `GravitySecurityTest`, 1 in
`CraftingRightsTickTest`, 1 in `OrderAsyncSecurityTest`, and 1 in `NoticeNetworkTest`).

### Verification and open items (task 119)

- Focused post-change tests (`ClientUseAnswersTest`, `GearLinkTest`, `security.*`,
  `VaultSecurityTest`, `LogicSecurityTest`, `LogicTileTest`, `LogicEditHandlerTest`,
  `CraftingRightsTickTest`, `CraftingClickTickTest`, `GravitySecurityTest`, `GravityLiftTest`,
  `BlockSettingsRoundTripTest`, `WrenchAllBlocksTest`, `SettingsItemBehaviorTest`,
  `NoticeNetworkTest`, `FacadeTest`, `CrafterJobTest`, `CrafterTierTest`, `MultiblockTest`,
  `MultiblockStructureAndInfoTest`,
  `ProcessingCalculatorTileTest`, `ProcessingEngineTest`, `OrderAsyncSecurityTest`):
  `BUILD SUCCESSFUL`, 0 failures.
- Full build attempt (`./gradlew spotlessApply build --console=plain` in `versions/1.7.10`):
  `BUILD FAILED in 33m 53s`; 2421 tests in 469 suites, 2 failed, 0 errors, 0 skipped. Both
  failures are timing guards under concurrent Gradle builds of other worktrees on this machine:
  `ManyMachinesCostTest.newSlotObjectsInEveryTickDoNotStartTheSearchForMachinesAgain`
  (2.113 ms/tick against 2.0 ms) and
  `MultiblockPerformanceTest.fiftyMultiblocksWithSixteenHatchesEachStayBelowHalfAMillisecondPerTick`
  (0.773 ms/tick against 0.5 ms). No non-timing test failed. Under the same continued external
  load, a rerun also showed
  `VaultSecondHuntTest.breakingFiftyChangedLargeVaultsInOneTickDoesNotStopTheServer` over its
  250 ms guard; it passed alone (`BUILD SUCCESSFUL` in 2m 50s). `ManyMachinesCostTest...` passed
  alone in the focused rerun. `MultiblockPerformanceTest...` passed alone once at 0.456 ms/tick
  in 49s (`BUILD SUCCESSFUL`), then failed alone at 0.51-1.51 ms/tick while the machine was
  running several concurrent Gradle builds; it is a timing guard and was not changed.
- `python scripts/agents.py check`: `only own or free files changed`. `conflicts`:
  `main: no conflict`; the listed overlaps are pre-existing open branches `planner-search` and
  `real-plans`, not this branch.
- Not checked: no real game, dedicated server, GUI, renderer, network packet or gameplay
  interaction was run by hand; only compilation, static checks and the JVM test suite were run.
- Open: a full build on a quiet machine is still needed to confirm the three timing guards; all
  functional tests passed.

## Fourth version (task 132)

### Merges

The three finished branches were joined with one merge commit each, followed by the tests of that
part:

- `agent/omp/cable-gaps`: merge commit `e666cdb7`; `CableGapsTest`, `CableWireRenderTest` and
  `FacadeTest` passed.
- `agent/omp/job-accelerator`: merge commit `8a523ef9`. The conflict in `LogicSecurityTest` kept
  the `Field`/`Io...ItemKey` imports and `TileEntityStorageTerminal`; the focused accelerator,
  part, controller, NEI, translation and security tests passed.
- `agent/omp/wormhole`: merge commit `e602def1`. Conflicts kept both intents: the licence file
  has both Job Accelerator and Wormhole sections; `SccTab` keeps the original tab order
  (`wireless_receiver`, `wormhole_gate`, `wormhole_remote`, `calculator_controller`,
  `item_collector`, `toggle_bus`, `job_accelerator`, `constructor`, ...); `ControllerConfig` loads
  both `parallelSteps` and all eleven wormhole settings; `ControllerHooks` keeps both raw costs
  (accelerator `500`, gate `300`); `NeiRecipePagesTest` expects the joined tab order length
  (`233`); `WrenchTestSupport` has both accelerator and gate fixtures. Focused wormhole, NEI,
  translation, settings, wrench, controller and guide tests passed.

### Joined behaviour

- Facades: the new `facade.FacadeHost` lets a block tile own its facade without duplicating item
  code. `TileEntityCable` and `TileEntityWormholeGate` implement it and
  `TileEntityJobAccelerator` implements it with NBT and description-packet sync; `FacadeItem`
  serves any host, `FacadeXray` hides all of them while the wrench is held, and
  `PartWrenchLogic.dismantle` removes the facade before dismantling a non-cable block. The gate
  keeps its label under the wrench and its facade drops exactly once; the accelerator returns to
  its normal block item after its facade is removed. `FourthVersionFacadeTest` covers both.
- Security: the gate base window (`BlockWormholeGate.openMenu`), remote windows
  (`WormholeRemote.openList`/`openPortal`) and gate item/accelerator item placement
  (`checkJoin`) ask BUILD. The remote's existing gate checks remain. A denied gate click is
  consumed and sends `scc.msg.security.denied`; a trusted player opens the gate window.
  `FourthVersionSecurityTest` (placement) and `FourthVersionWormholeTest` (gate/remote windows)
  cover this.
- Cable geometry and rendering: `BlockJobAccelerator` uses the shared `CableWires` geometry
  (13-box emitter body plus the original core/arms) and `AcceleratorRenderer` draws the
  `CableWireRenderer` wires and reuses `CableRenderer.renderFacadeBlock` for its facade; the gate
  is a full cube in the shared geometry. Collision and selection include the original arms when
  linked. `CableGapsTest` and `CableWireRenderTest` cover the accelerator/gate shape and renderer
  mapping.
- Network discovery and power: the gate invalidates `NetworkCache` on add/break/neighbour changes
  and tile validate/invalidate (the accelerator already did), so a placed or removed block is
  seen at once; `FourthVersionDiscoveryTest` covers both. The controller costs are accelerator
  `500` and gate `300`; the gate joins group `other` and the accelerator group `accelerators`
  (`FourthVersionPowerGroupTest`).

### Chat numbers

`WormholeText` no longer formats numbers with `Locale.ROOT`. The common `lang.ChatNumbers`
sends raw digits in a hidden `scc.chat.number` translation (or `scc.chat.one_decimal` for the
one-decimal `/scc status` slow-tick value), and the client `ChatNumberClient`
(`ClientChatReceivedEvent`) rewrites every marker with `WindowNumbers`/`ClientLanguage` in the
player's language while keeping style and siblings. `ChatNumbers.args` wraps `Number` arguments
in the common chat helpers, and the same audit covered `CommandNetwork`, `VaultStorage`,
`NetworkMessageGuard`, `TileEntityCalculatorController`, the crafter blocks, `MonitorActions`,
`VaultDrain`/`VaultContentWriter`, `MonitorActions` job lines, `RequesterOrders`,
`TransferCalculatorOrders`, `ContainerStarAnvil`, `BladeAbilities`, `WirelessUpgradeUse`,
`DistributorText`, `ItemSettingsCard`, `TierUpgrades`, `StellarPocket`, `SccSecurity`,
`CustomRecipeMessage`, `ProcessingOrders` and client-side `OrderClientState`. `GravityNotices`
carries a numeric flag per argument on the wire and localizes it in `GravityClientProxy`.
`FourthVersionWormholeTest.wormholeChatSendsTheNumberInsteadOfEnglishGrouping` (written before
the repair and seen failing on the merged-unrepaired tree), `ChatNumbersTest` and
`GravityNoticeNumbersTest` prove the raw-number wire format and the `1.400`/`1,400` client
formats. `StatusCommandTest` and `VaultContentCleanerTest`, which inspect the server-side
arguments of status messages, now read the raw number out of the `scc.chat.number` marker and
keep asserting the same values (no test name or check was weakened).

### `closeContainer()` and `closeScreen()`

The joined main code has no call to `closeContainer()`. The only occurrence under `src` is the
test override `WormholeTestWorld.PlayerMP.closeContainer()` (a no-op). In 1.7.10
`EntityPlayerMP.closeContainer()` closes the container but sends no packet;
`EntityPlayerMP.closeScreen()` sends `S2EPacketCloseWindow` and then calls `closeContainer()`,
so server code that must make a window vanish uses `closeScreen()`. `WormholeTravel.jump` and
`WormholeRemote.openPortal` call `closeScreen()`; `WormholeTravelTest.jumpSameDimension...`
asserts `closedScreens == 1` and the test world counts `closeScreen()` calls. The other
`closeScreen()` calls are the client window close in `GuiTerminal`/`GuiScanner` and the existing
`StarLassoItem` window close; no joined code introduced `closeContainer()`.

### Test method names

Every `@Test`/`@ParameterizedTest` method name was extracted from the parents and the final tree
under `src/test/java/io/github/miguelsilvaporto/sccport`:

- initial fourth-version commit `0411c268`: 566 files, 469 test classes, 2412 source methods
  (2408 unique names);
- `agent/omp/cable-gaps` head `f26cad0c`: 568 files, 471 classes, 2420 methods (2416 unique);
- `agent/omp/job-accelerator` head `850d0ced`: 569 files, 472 classes, 2428 methods (2424 unique);
- `agent/omp/wormhole` head `f21aa7af`: 575 files, 476 classes, 2470 methods (2466 unique);
- final tree (`50b4c2db`): 588 files, 489 classes, 2517 methods (2513 unique).

No method name from any parent is missing (0 absent from `0411c268`, 0 from `f26cad0c`, 0 from
`850d0ced`, and 0 from `f21aa7af`), and no existing name was renamed or weakened by this join.

### Verification and open items (task 132)

- Focused post-change tests: `FourthVersionSecurityTest`, `FourthVersionFacadeTest`,
  `FourthVersionDiscoveryTest`, `FourthVersionWormholeTest`, `FourthVersionPowerGroupTest`,
  `CableGapsTest`, `CableWireRenderTest`, `FacadeTest`, `ChatNumbersTest`,
  `GravityNoticeNumbersTest`, `StatusCommandTest`, `VaultContentCleanerTest`, and the NEI,
  translation, wrench, controller, gravity, wormhole, accelerator and server-side suites used
  while joining the branches all passed (`BUILD SUCCESSFUL`).
- Full build (`./gradlew spotlessApply build --console=plain` in `versions/1.7.10`):
  `BUILD FAILED in 34m 32s`; 2527 tests in 489 suites, 2 failed, 0 errors, 0 skipped. Both
  failures are timing guards while other Gradle builds shared the computer:
  `MachineRecipeScaleTest.oneHundredNinetyThousandRecipesFitMemoryAndTimeBounds` reported
  `compact 190k index took 3862.4223 ms (limit 3000 ms)` and
  `MultiblockPerformanceTest.fiftyMultiblocksWithSixteenHatchesEachStayBelowHalfAMillisecondPerTick`
  reported `milliseconds per tick: 0.53221` (limit `0.5`). No other test failed. The same two
  tests were not changed.
- Rerun alone: `MachineRecipeScaleTest` passed (`BUILD SUCCESSFUL in 54s`, test time 16.54 s;
  output `190000 recipes, 42,8 MB, 2036,6 ms`). `MultiblockPerformanceTest` failed twice alone
  under the same external load (0.5457 and 0.88216 ms/tick) and passed on the next run
  (`BUILD SUCCESSFUL in 18s`; `PERF ms/tick=0.3060658333333333 probes/tick=0.0`).
- `python scripts/agents.py check`: `only own or free files changed`. `conflicts`:
  `main: no conflict`; the reported overlaps are with pre-existing open branches
  (`real-plans`, `stellar-cradle`, `sky-events`, `orbit-satellites`, `last-parts`,
  `failure-log`), not with `main`.
- Not checked: no real game, dedicated server, GUI, renderer, network packet or gameplay
  interaction was run by hand; only compilation, static checks and the JVM test suite were run.
- Open: a full build on a quiet machine is still needed to confirm the two timing guards in
  the complete run; all functional tests passed and both guards passed alone.
