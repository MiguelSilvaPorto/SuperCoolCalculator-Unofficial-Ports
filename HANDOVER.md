# Handover: repair of the reported-fault fixes (task 87)

Branch `agent/omp/reported-faults`, from `02ac5f45` to `02429bd1` plus this file. Not pushed, not merged.
Last `spotlessApply build` at `02429bd1`: passed, 1663 tests, 0 failed, 0 skipped (from the XML files).
Nothing was tried in the game or on a server.

## The 12 points: all done

All claims were true. Each test below was seen failing before its fix.

| Point | Fix | Test |
| --- | --- | --- |
| 1 doubling | `ProcessingOrderJob`: credits the net gain | `ProcessingOrderJobTest.tableStepThatUses...` (9 instead of 7 before) |
| 2 player's items | new `SidedMachineTarget`: six faces, asks about the real item, exception = unknown | `SidedMachineSlotsTest` |
| 3 idle Pull | chests and unknown machines only after the player switched Pull on (`pullAny`); saved orders and tasks are asked after a restart | `IdlePullWorldTest` |
| 4 any X gives X | `Ingredient.takesOnly` | `SelfConsumingTableRecipeTest.aSlotThatAlso...` |
| 5 stale machine | tools: machine looked up by id; running task moves to the reloaded machine | `ProcessingEngineTest.aToolIsNever...`, `aRunningOrder...` |
| 6 machine type | `MachineTargets.kindOf`: `damageDropped` or meta tile id | `IdlePullWorldTest.aMachineKeepsItsType...` |
| 7 NEI fluids | only fluid icons are split, outputs too (`outFluids`) | `CustomRecipeFluidsTest`; `NeiCustomRecipeAdapterTest` was written after the fix |
| 8 tank room | `FluidOutputStorage` follows the steps | `FluidOutputStorageTest.stepsAreFollowed...` |
| 9 Constructor | no other damage than the one named | `IdlePullWorldTest.aConstructorPlaces...` |
| 10 old filters | `filterVersion`, `anyDamage` | `TransferSettingsTest.oldFilterEntries...` |
| 11 GregTech | `mOutputBlocked` is no longer "working" | `GregTechProcessingTest.aMachineStopped...`, `IdlePullWorldTest.pullMakesRoom...` |
| 12 sides by hand | `roomInContainer` with `otherFaces` | `TransferOrdersTest.nothingIsOrdered...` |

Also done: the research document, and `MachineRandomTest` (400 seeds). Breaking the code on purpose for points 1, 2 and 5
made the random test fail. The same check for point 3 was stopped before it gave a result.

## Half done

No code is half done.

## What changes for an existing base

- Known machines (furnace, AE2 Inscriber, GregTech, EnderIO, Railcraft) ARE now emptied when idle if Pull is on, and Pull
  was on by default. The released version did nothing there. The task asks for this, but it is a visible change.
- Nothing is pulled from a machine while one of the blocks next to it lies in a chunk that is not loaded.

## Learnt

- GT5U 5.09.54.279, read with `javap` from the Gradle cache: `MTEBasicMachine` counts `mOutputBlocked` up only while it
  stands still, until the output is empty. `GTNEIDefaultHandler` returns no result and lists the outputs in `getOtherStacks`.
- `FluidRegistry` cannot start in unit tests. `MachineRandomTest` therefore uses its own tank and its own order tick instead of
  `ProcessingOrders.tickWorld`; real network tanks are not covered.
- `src/test/java/gregtech` has stand-ins for `GTUtility` and `ItemFluidDisplay`; they hide the real classes in tests.
- Time-limit tests fail when the computer is full: `RecipePreparerIncrementalTest`, `AvailabilityPerformanceTest` (also with the
  old code), `NetworkCacheChunkTest`. Each passed when run again.

## Known limits

- A sided machine that lets pipes fill its output slot shows no output, so its results are not collected.
- The seed of a table recipe is checked when planning, not reserved.
- Two fluids that need the same empty tank are not noticed.

## Next steps

1. Review `git diff 02ac5f45..HEAD`; the tooltips and `CustomRecipeScreen` have not been looked at in the game.
2. Try in the game: brewing stand, chest with Pull off and on, furnace, a GregTech machine with a full output, restart during an order.
3. Join with the branch that changes `ProcessingOrderJob`, `ProcessingEngine` and `ProcessingOrderHost`; this was not tried.
4. Remove this file before the branch goes into `main`.
