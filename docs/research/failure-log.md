# Failure log: silent exceptions and the diagnostics log

This file is the rule table for swallowed exceptions (`catch (Throwable ignored)` and similar),
and describes how the diagnostics log built for task 131 applies it. The rules are by category,
not by line number; a catch belongs to the first rule that fits.

## The log

- `diagnostics.SccLog` is the one place: levels `FAULT`, `WARNING`, `NOTE`.
- Each entry has time, server tick, mod version, side and thread, part of the mod, code place,
  dimension and position, block or item, player when one acted, the message and the exception
  with its stack.
- `logs/scc/scc-latest.log` is written by one daemon thread (`scc-diagnostics-writer`) from a
  bounded queue. Old files are `scc-1.log` .. `scc-5.log`, at most five of 5 MB; the writer is
  only started when something is logged. A full queue counts dropped entries and writes the
  count. A folder that cannot be written is reported once to the normal log and the game goes
  on. Normal stop and the Forge crash callable `SCC` flush the rest.
- The same fault (part + code place + exception class + position) is written in full the first
  time, then counted and summed up at most once a minute. Notes are not flood-limited.
- Each network has a ring of the last 200 story events, stored as enum values and references; no
  text is built before a fault or a report asks for it. A fault carries the ring of its network.
- Faults and warnings still go to the normal log as before. A fault marks the operator chat line
  (at most one line per 10 minutes, setting `faultMessage`, default on).

## Rule table for swallowed exceptions

| Rule | Verdict | Why | Examples in the tree | What was done |
| --- | --- | --- | --- | --- |
| A1. Optional mod absent or half present; reflection probing of optional APIs | Silent | The normal case is that the optional mod is not installed; logging would flood every start and every scan. A real failure of an installed optional mod is caught where its result is used (items/machines), or is probing only. | `StorageAdapters`, `DrawerCompat`, `DeepStorageCompat`, `GregTechCompat`, `RfEnergyBridge`, `MachineTargets`, `MachineRecipeCatalog`, `GregTech*`, `EnderIo*`, `Railcraft*`, `Ae2*`, `OptionalRecipeKinds`, `Client` NEI/render/tooltip lookups, `PartProtection` | Kept silent. No API was changed. |
| A2. Missing or unreadable optional config, probe of a world/neighbour that answers "unknown" | Silent | A missing file has a documented default; a neighbour that throws while being asked what it is has already been left out of the operation safely. | `FurnaceConfig` load fallback, `BlockAccessStorageWorld` neighbour probes, `NetworkScanner.faces`/`conducts` fallback, `DrawerBulkStorage`/`SingleItemBulkStorage` capability probes | Kept silent; the scanner's failed block read and connector-status read now warn once (see B). |
| A3. Display-only data: sounds, particles, names, rendering, client screens, guide search | Silent | Nothing can be lost or doubled and the server is unaffected; a client failure must not fill the server log. | `TileEntityConstructor`/`Destructor` optional sound/particle paths, `Guide*`, `client/*`, `ControllerText`, `Gui*` | Kept silent (except item/filter names used by storage, which are in B). |
| A4. Best-effort rollback / undo of an already-safe operation | Silent or B | Only the net move is kept; an exception while undoing a failed attempt must not change the safeguards. Where a count is cheaply known, a difference is a fault (B7). | `StorageLogic` reconciliation (logs once through `StorageFailures`), `TransferEngine` undo (B), `OrderLedger` stock return (B) | `StorageLogic` failures are written once per storage type through `StorageFailures` -> `SccLog`; undo paths in `TransferEngine`/`OrderLedger` now warn. |
| B1. Items and storage moves: insert/extract/list/count, filters, connectors, interfaces, subnet storage, transfer engine, inventory machine slots | Write | A swallowed exception here can lose or double items; the operation is left out and the caller gets a safe value, so the failure must be visible. | `StorageAccess`/`StorageLogic`/`NetworkView` (via `StorageFailures`), `NetworkScanner`, `ItemFilter`, `ConnectorStatus`, `TileEntityInterface`, `TileEntityConstructor`, `TileEntityDestructor`, `TileEntityItemCollector`, `TileEntityRequester`, `SubnetBulkStorage`, `PartMachineLogic`, `TransferEngine`, `TransferOrders`, `TransferWorker`, `InventoryMachineTarget`, `MachineRecipeSource` | Every swallowed catch in these places now has one `SccLog.warning(Part.STORAGE/ORDER/PROCESSING, ...)` line; behavior and return values are unchanged. `StorageFailures`/`FluidFailures` feed `SccLog` as well as the normal log. |
| B2. Fluids | Write | Same as items, plus tank capacity/amount. | `FluidFailures` (tank types), `TransferFluids`, `FluidOutputStorage`, fluid parts of `TileEntityInterface` | Warnings added (or already logged once per tank type); nothing else changed. |
| B3. Energy: FE/RF input, transfer calculator, distributor, energy vault bridge | Write | Losing an energy step silently hides stalls and makes balances wrong. | `TransferCalculatorEnergy`, `TileEntityTransferCalculator`, `RfEnergyEndpoint`, `DistributorEngine`, `ControllerHooks` (battery provider probes remain A1) | Warnings added with the operation name; values returned unchanged. |
| B4. Orders: planning, request answers, queue, processing jobs, requester orders, standing orders, order ledger, processing engine | Write | An exception in an order path can strand items or hide a stuck order; the order must be visible in the log and its network story. | `OrderServer` (existing normal-log warnings; key paths also record story events), `OrderChoices`, `RecentOrders`, `OrderNetwork` handlers, `ProcessingEngine`, `ProcessingOrderJob`, `ProcessingOrders`, `OrderLedger`, `RequesterOrders`, `StandingOrders`, `TransferOrders`, `TransferCalculatorOrders` | Swallowed catches converted to one-line warnings; existing warnings kept and routed where touched. |
| B5. Vaults and saving/loading files and chunks | Write | Vault contents live in files and chunks; a failed read/write must be visible without changing the fallback that keeps items. | `TileEntityVaultStorage`, `VaultContentFiles`, `VaultContentWriter`, `VaultDrain`, `VaultStorage` drop/restore, `StorageConfig`/`WorkLoad` load fallbacks | Swallowed catches in vault operations now warn/fault; file load/write story events added. Optional CoFH reflection remains A1. |
| B6. Network packets, command actions and foreign callbacks | Write | A malformed packet or a failing handler must be ignored safely, but ignoring it without a trace hides protocol faults. | `terminal/network/*Handler`, `order/*Handler`, `controller/*Handler`, `PartActionMessage`, `ConnectorActionMessage`, `SecurityActionMessage`, `ProcessingActionMessage`, message handlers catching `RuntimeException` | Existing normal-log warnings kept; ignored catches in action handlers converted to warnings. |
| B7. Cheap count differences (loss checks) | Fault | Where both sides are already known, a difference is proof of loss and must carry all numbers. | `ProcessingOrderJob.fill/flush` (requested vs delivered, taken vs returned), `ShiftCraftSession.Group` (taken vs consumed + returned), `VaultStorage.dropStacks` (stored before vs item after) | `SccLog.fault` with all counts; no new scans. |
| B8. Optional config/settings read/write and the diagnostics log itself | Write (or silent if the log cannot write) | A broken settings file changes behavior silently. The diagnostics writer itself must never throw. | `DiagnosticsConfig` (falls back and records load error), `WorkLoad`/`StorageConfig`/`FurnaceConfig` defaults, `SccLog` internal catches | Defaults kept; config failures fall back; the writer catches everything and continues the game. |

## How a reviewer makes a fault in the game

1. Start the game or dedicated server, wait for a world to load, and open a terminal/network as usual.
2. Easiest item fault: place an SCC network with a Storage Connector facing a block of another mod that
   throws when its slots are read (or use a broken/refused foreign storage in a test); or run a test that
   calls `SccLog.fault(Part.STORAGE, "review", "test fault", new IllegalStateException("boom"), Context...)`.
3. For a harmless in-game fault without another mod: stop the server while a vault write is impossible
   (make the world folder's `scc_vault` file/folder read-only), or trigger a fault through the test helper
   (`SccLogTest` writes one in every main part). In the game the file is `logs/scc/scc-latest.log` next to
   the world/server folder.
4. Expected shape of an entry (the tests assert these fields):

```
2026-12-29 22:24:45.565 FAULT mod=segunda-versao-... side=SERVER thread=Server thread tick=1234 part=order place=planning dim=0 pos=1,64,2 block=scc_unofficial:cable item=minecraft:stone player=Steve
third fault
exception: java.lang.IllegalStateException: boom
    at io.github.miguelsilvaporto.sccport.diagnostics.SccLogTest.entriesKeepTheirOrderAndCarryEveryContextField(SccLogTest.java:...)
story net-1 (last 2):
  [2026-12-29 22:24:45.565 tick=1234] order placed 5 3
  [2026-12-29 22:24:45.565 tick=1234] energy ran out 1 64 2
```

A repeated fault after one minute is a short line with `repeated=N total=M` and
`[repeated N times] <message>`; `/scc report` (or `/scc relatorio`) writes
`logs/scc/scc-report-<date>.txt` with the sections described above.

## Notes for reviewers

- Behaviour was not changed: catches still return the same fallback values and rethrow nothing.
- `SccLog.warning` deduplicates by place, exception class and position, so a failing foreign
  block called every tick writes one entry and a minute summary, not a flood.
- The 200-event story ring uses enum kinds and references only; see
  `SccStory.Kind` for the complete list.
- Tests: `SccLogTest`, `FailureReportTest`, `ReportCommandTest`, plus the existing
  `ServerSideTest` for the no-client-class rule.
