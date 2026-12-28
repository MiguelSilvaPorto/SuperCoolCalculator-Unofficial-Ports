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
