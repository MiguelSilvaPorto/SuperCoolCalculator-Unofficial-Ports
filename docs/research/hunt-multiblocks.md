# Multiblock defects in bdf43900..87e64919

Read at `87e64919`; lines refer to that revision.

## Defects (most severe first)

1. **Faced bus/hatch removed: order/cancel hang** (proven). `ProcessingEngine.java:664-670` returns
   when no offer matches but `safeAvailable(machine)` is true; `GregTechMultiTarget.java:177-192`
   stays available while the controller exists. Removing the faced bus empties
   `machinesForFront()` (`TileEntityProcessingCalculator.java:477-485,715`); `tickOffers(empty)`
   freezes in `WAITING_MACHINE`, cancel's `STOPPING` is never processed, ledgered items stay in
   other parts (breaking the calculator also cannot finish, `onBroken:751-785`). Test: load via
   `wrapPart(bus)`, remove the bus, offer an empty list, cancel/tick; expect `CANCELLED` and
   items back, today active forever. Repair: only wait for missing offers while unloaded;
   otherwise treat the front block as gone and reconcile by ledger coordinates.

2. **Restored order cannot recover/cancel without a matching offer** (proven).
   `ProcessingEngine.java:701-737,3396-3400`: rebinding needs an offer with the saved id and
   `StructuredTarget.matches`; a removed controller/front part or broken structure makes
   `MultiblockStructure.resolve:166-203,758-767` return none/orphan (empty machine type). With
   ledger entries cancel stays `CANCELLING`/chunk_unloaded forever and non-cancel
   `WAITING_MACHINE`. Test: save NBT mid-round, remove controller/collapse lists, restart,
   cancel/tick; expect items back or failure, today stuck. Repair: reconcile the ledger from world
   coordinates without a live controller; finish when the controller is gone.

3. **Shared hatch missed when the controller is targeted** (proven).
   `MultiblockStructure.resolve:166-168` returns the controller structure before the shared check
   in `addCandidate:195-203`; two controllers sharing a bus both pass via their controllers,
   have different claims, and can take each other's items through `locate`
   (`GregTechMultiTarget.java:2525-2549`). Test: two `FakeMultiTile` listing one bus, wrap
   controller A, expect `shared_hatch`; today accepted. Repair: check every part's watchers for
   another live controller.

4. **Tool in another bus is missed or duplicated** (proven).
   `GregTechMultiTarget.missingTools:924-942` checks the chosen bus and controller (circuit
   only); `fittingBus:974-986` picks fewest missing; `ProcessingEngine.java:2703-2707` allows a
   borrowed tool only while `ownedTool<1`. With bus 2 holding the required tool and bus 1 the only
   fitting bus: no copy in storage gives `FAILED_NO_TOOL` though present;
   a copy in storage is placed as a second tool, then `foreignSummary` sees 2 > allowed 1 and the
   order stays `WAITING_FOREIGN` forever. Test: two buses, tool in bus 2, ingredient fitting only
   bus 1; expect the round to start, today fails/stalls. Repair: separation off count tools
   anywhere; separation on move the existing tool into the chosen bus or refuse cleanly.

5. **Ghost circuit restored to a detached old bus after a bus-only reload** (proven).
   `GregTechMultiTarget.ghostBus/selectGhostCircuit:1620-1680` trust `activeBus` (set at 2400)
   without checking `structure.partOf`/`LiveTiles`; `ProcessingEngine.restoreGhostSelection:3976-3991`
   writes on release. Ghost C selected, only the bus chunk reloads (new bus keeps C, controller
   unchanged so `replaced()` is false); release writes the old selection or null to the old
   object, leaving C on the live bus and losing the player's D. Test: copy the bus-reload plant
   with a ghost recipe, assert the new bus circuit slot is restored; fails today. Repair: resolve
   the live part meta at activeBus coordinates before read/write.

6. **Controller-slot circuit/item ignored without input separation** (proven; GT pools it per
   machine-crafting.md:187-188). `GregTechMultiTarget.foreignCircuit:992-1005` checks only other
   buses; `935-938` checks the controller only for equality; `inputContents:1525-1552` skips it.
   Controller circuit D plus ordered circuit C placed in the bus leaves both visible to GT; its
   first-match map can run the D recipe and produce the wrong output. Test: circuit 7 in the
   controller slot, recipe circuit 2, separation off; expect `other_circuit`/controller-aware
   validation, today refusal passes. Repair: include the controller item in foreign checks and
   validation (refuse, or save/clear/restore the slot).

7. **Controller removed while a broken structure's bus is unloaded forgets the ledger** (proven).
   `ProcessingEngine.java:685-699` ignores `takeAllStructuredLedger` false; `3373-3389` clears
   the ledger. `GregTechMultiTarget.fullyLoaded:210-223` checks only `structure.parts()` (empty
   after `clearHatches`); `locate:2525-2541` returns UNKNOWN for an unloaded bus. Scenario: ingot
   placed, structure broken, bus chunk unloaded, controller removed -> immediate
   `FAILED_MACHINE_GONE`; the ingot later stays in the bus. Test: `collapse`, unload the bus chunk,
   remove controller, tick; expect wait/return, today forgotten. Repair: include ledger coordinates
   in `fullyLoaded`; keep entries until HERE or GONE.

8. **Compressed input bus no longer excluded** (proven code; effect suspected).
   `MultiblockStructure.usable:395-405` accepts any `IInventory` with slots;
   `isMe`/`isCraftingInput:517-577` lack `inputbuscompressed`. `bdf43900:GregTechMultiTarget.java:499`
   and gregtech-circuits.md:53-54 exclude `MTEHatchInputBusCompressed` (no usable normal slots
   while idle). A machine with only that bus gets wrong refusals/scans and, if `allowPutStack`
   answers, placement targets an unusable bus. Test: `FakeHatchInputBusCompressed` must be
   excluded/`no_input_bus_only_me`; today usable. Repair: restore the class-name exclusion.

9. **Per-tick refresh and hatch resolution allocate and reflect heavily** (proven path; stall
   scale suspected). `MultiblockStructure.refresh:274-295` always calls `readLists:423-470`
   (copying/wrapping 8 lists) and `samePartTiles:297-317` invokes two methods per part; hatch
   `resolve:173-182` snapshots `knownControllers:205-209` and calls `listsPart:758-767` per known
   controller. `GregTechMultiTarget` refreshes from `available:185`, `controllerPresent:229`,
   `formed:316`, `stallReason:342` several times per tick; calculator
   `TileEntityProcessingCalculator.java:715` and `NetworkMachines.machineSlots:114-146` rebuild
   targets per tick/order. Test: count `getMetaTileEntity` probes with unchanged `mUpdate`/lists;
   today every refresh probes. Repair: cheap flag guard before copying, watchers/an index for
   hatches, per-tick snapshot.

10. **GT hatchless Info is empty for the real tile/meta split** (proven).
    `HatchlessMultiblockTarget.currentHost:156-162` returns the GT meta;
    `structureBlockName:1270-1291` and `structureLines:1314-1334` use `currentHost()` and require
    `TileEntity`; real GT holds the meta in `BaseMetaTileEntity` (multiblocks.md:14,25), so a real
    bricked blast furnace/coke oven has empty block name and no structure lines even when formed
    (`hostTile:257-260` is correct). Test: tile returning a non-TileEntity meta; expect one
    controller line and block name, today empty. Repair: use `hostTile()`.

## Areas found sound

 - Rollback, ledger reconciliation and conservation on full reload/restart/cancel with the
   controller present; standard ME/crafting/void exclusion, output room/filters and ordered
   assembly slots/alternatives (apart from above).
- Other-bus circuit refusal, mode switch/restore, ordinary ghost restore, two-calculator claims,
   hatch-first resolution; no concrete reflection name mismatch was found.
