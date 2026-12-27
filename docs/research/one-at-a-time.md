# One recipe at a time in a machine (blocking mode)

Study of Super Cool Calculator 1.7.3 and of the 1.7.10 port's Processing Calculator. Paths
under `fonte-1.7.3/` are relative to that tree; paths under `versions/1.7.10/` are relative to
the repository root. No game or server was started for this note.

The player's question is whether the Processing Calculator has something like the **blocking
mode** of an AE2 pattern provider: no second recipe/batch goes into a machine before the first
is completely done. The answer in 1.7.3 is the **Lock** setting (`scc.gui.sides.lock*`), together
with the calculator's `busy()`/`lockedNow()` guards and its job reservation. The port keeps the
same four lock modes and the same batch idea, but makes the safe one-batch-at-a-time behaviour
the default and strengthens it with an ownership ledger.

## 1. Original 1.7.3 behaviour

Sources: `network/ProcessingCalculatorBlockEntity.java`, `network/CraftJob.java`,
`client/screen/ProcessorConfigScreen.java`, `client/screen/SccIcons.java` and the texts
`scc.gui.sides.batch*`, `scc.gui.sides.lock*`, `scc.guide.processing.batch`,
`scc.guide.processing.modules1`, `scc.guide.singularity.p.never_empty`.

### 1.1 Settings and defaults

| Setting | Original default | Range / values | Where |
|---|---:|---|---|
| `batchMultiplier` | `1` | `1..4096` | `ProcessingCalculatorBlockEntity.java:111, 2480-2481` |
| `lockMode` | `OFF` | `OFF`, `RESULT`, `EMPTY`, `REDSTONE` | `ProcessingCalculatorBlockEntity.java:108-109, 293-308, 5497-5523` |
| `lockUntilResult` | `false` | `true` for `RESULT` and `EMPTY` | `ProcessingCalculatorBlockEntity.java:301-305` |
| `orderTimeout` | `0` (server/player default) | ticks; `-1` effectively never | `ProcessingCalculatorBlockEntity.java:148, 447-468` |

`scc.gui.sides.batch`: *"How many runs are loaded at once (1-4096) - every ingredient is
multiplied with it, and the lock only engages after the last one. Each slot only gets what the
machine accepts; a full machine ends the set early."*
`scc.gui.sides.lock.tip`: *"When this calculator may put the next batch in. Off: always.
Result: one batch at a time, until its result is back. Empty: not until nothing of the last
batch is left in the machine - the brewing stand case. Redstone: held back while a signal is
on it. On a Singularity, Result and Empty also switch Never Empty off."*
The button cycles the four modes and draws `lock_open`, `lock_result`, `lock_empty` or
`lock_signal` (`ProcessorConfigScreen.java:706-720, 1640-1650, 2795-2808`).

### 1.2 What each lock mode does in 1.7.3

`ProcessingCalculatorBlockEntity.lockedNow()` (`:322-331`) decides whether any push is
allowed:

1. a logic hold pauses it (`logicPaused()`);
2. `REDSTONE` is locked while the block receives a neighbour signal
   (`level.hasNeighborSignal(worldPosition)`);
3. `EMPTY` is locked while the machine is still working and a batch is not open/pushed
   (`(!batchOpen || !batchPushed) && stillWorking()`);
4. `locksBatches() && awaitingResult` locks (`locksBatches()` is `lockUntilResult` or the
   manual-throw path).

`lockedNow()` guards item pushes (`pushInto`/`pushInternal`), fluid pushes (`pushFluid`) and
chemical pushes. It does **not** guard output collection or carrying.

- **OFF** (`lockUntilResult = false`): after a batch is pushed `awaitingResult` stays false.
  `CraftJob` can start the next batch as soon as the machine has taken the previous batch:
  `stillWorking()` is false once the consumed inputs are no longer in the machine's input
  inventory, even while the machine is still cooking in its progress. This is why the
  text says *"puts the next batch in as soon as the machine takes it"*. With batch 1 and a
  fast machine, OFF pipelines the next run while the previous one is still in progress.
- **RESULT** (`lockUntilResult = true`): after a batch is pushed (`endBatch()`, or a direct
  push) `awaitingResult` becomes true. The next batch waits until the result of the last batch
  is back in the network: `expectedUnits` is set to `runs * outputCount` by
  `CraftJob.expectOutputs` and collection raises `gotUnits`; `releaseIfComplete()` clears the
  lock when `gotUnits >= expectedUnits` (`:3265-3279`). With `autoPull` off, the player taking
  the result out of network storage also counts through `outputTaken`.
- **EMPTY** (`lockUntilResult = true`): same `awaitingResult` lock as RESULT plus the
  `stillWorking()` check: the inventory in front must no longer contain anything of the last
  batch (the brewing-stand/barrel case, where inputs are consumed into a different slot or
  output state). `scc.gui.sides.lock.mode.empty` describes it as *"the next batch only once
  nothing of the last one is left in the inventory in front (e.g. the barrel)"*.
- **REDSTONE**: nothing is inserted while a redstone signal reaches the calculator. It does
  not set `lockUntilResult`, so when the signal is off it behaves like OFF for batch loading
  (plus the signal gate).
- On a **Singularity** tier, `neverEmpty()` is true when not locked and not manually throwing;
  `CraftJob` then ignores `awaitingResult`/`holdsExpectedOutput` and may fill all remaining
  runs while previous ones cook. RESULT and EMPTY clear `lockUntilResult`, switching Never
  Empty off (`scc.guide.singularity.p.never_empty`).

`lockTimeout()` (`:447-453`) is `min(12000, 1200 * batchMultiplier)` (or the longer of that
and the configured order timeout). `checkLockTimeout()` releases `awaitingResult` with a
warning after that time, so a machine that hands nothing out does not hold the lock forever in
1.7.3. This is a deliberate safety valve of the original; it can let a second batch in after
the timeout even if the first is stuck.

### 1.3 Batch loading in 1.7.3

`CraftJob.tickMachine` (`:3619-3720`) decides how many runs to push:

- one run for `singleRunOnly` machines (brewing, QED, EC tables, DeFusion, Create
  mechanical/automatic, `oneSetInside`, ...);
- all remaining runs for an unlocked Singularity (`neverEmpty`);
- up to 64 for surface-style work surfaces;
- otherwise `pushBatch()` = `batchMultiplier` (or the iron-furnace factory slot span).

It wraps the loop in `beginBatch()` / `endBatch()`; each `pushOnce` inserts one whole run
(helpers/tools, fluids, consumed items, rolling back partial inserts). If a slot is full or
refuses, `pushOnce` returns false and the loop ends the set early; runs already accepted stay
loaded and the rest is left for a later batch. `endBatch()` sets `awaitingResult` only when the
set actually pushed something and `locksBatches()` is true. `expectOutputs(runs * outputCount)`
records the expected result of the whole set. Thus **batch** is how many runs are loaded at
once; it is not a target amount and it is not a lock mode.

The original also has a job-level reservation (`reservedBy`/`reserveTicks`) and a per-job
`jobConsumed`/`jobInputs`/`helperKeys` filter, so a machine's inputs can be traced to one
order. It reports foreign inputs (`foreignReport`, `holdsForeign`) and returns only job
items on abandon (`tickLeftovers`); a new job's `returnStaleHelpers` returns old helpers.
It does not have a single owner ledger covering every adapter.

## 2. Port before this change

Current files: `processing/ProcessingEngine.java`, `processing/MachineTarget.java`,
`processing/ProcessingSettings.java`, `processing/TileEntityProcessingCalculator.java`,
`processing/ProcessingOrderJob.java`, `processing/MachineClaims.java` and the machine adapters.

- `ProcessingSettings` already stored the original values and defaults
  (`batch 1`, `lockMode OFF`, `priority 0`, etc.) and persisted them in NBT. The window showed a
  text Lock button and cycled the enum through `ProcessingActionMessage.CYCLE_LOCK`, but
  **nothing in the engine read `lockMode`**. It was a setting without code behind it.
- `batchMultiplier` was only used by `TileEntityProcessingCalculator.startRecipe` (when
  `amount <= 0`) and by the window, which multiplied the requested amount by the batch. The
  engine itself always inserted exactly one run per `prepare()`, waited for its result and
  cleaned up. Bigger batches changed the target amount, not how many runs were loaded at once.
- `MachineTarget.busy()` was checked before insertion and during cleanup; `running()` was
  used to know whether a machine still works. `MachineClaims` stored a per-host owner in a
  `WeakHashMap` for one engine at a time (`ProcessingEngine.owner` was a fresh `Object` per
  engine, not saved in NBT). `ProcessingOrderJob` had an engine per job; several calculators
  in front of one machine used distinct owners, so only one could claim at a time, but a
  reload lost the in-memory claim and rebinding ignored it.
- One run was effectively inserted per engine at a time, but `cleanupLeftovers()` cleared
  arbitrary input contents/fluids/special slots into network storage before a recipe. That
  could take items a player or a pipe had put into the machine. `tickWaiting()` also took all
  output slot contents as "extras" (crediting only the recipe output) and stored wrong items.
- `tickWaiting()` had no stalled state: if a machine stopped mid-run without producing output
  (no power, wrong voltage, output full, maintenance), the engine waited with the generic
  `WAITING_OUTPUT` status and no reason; when the machine's block entity/form changed to
  unavailable it salvaged and failed as `FAILED_MACHINE_GONE`. `refusal(recipe)` was checked
  only when picking a machine, not while waiting.
- NBT saved `placedThisRun`, fluids, tools, circuits, special item, ghost selection and
  pending returns, and the engine could resume after reload, but `tick()` immediately failed
  when a restored machine was not in the list (unloaded chunk) and did not persist per-batch
  run/output counts.

## 3. Port after this change

The port keeps the original four modes and batch meaning, with the following deliberate
differences required by the task:

### 3.1 Defaults

| Setting | Port default after this change | Why |
|---|---:|---|
| `batchMultiplier` | `1` | same as original |
| `lockMode` | `RESULT` | the task requires default settings to put at most one run into a machine and never mix recipes; a blocking mode is the sane default. Original default is `OFF`, which pipelines runs. |
| `lockTimeout` | none | a stopped machine keeps its order with a reason and resumes after repair, instead of dropping its lock after a timeout (task rule 5). `cancel()` is still available. |

`scc_processing.gui.lock` is the **Lock** setting, with the four original mode names and the
original four pictures (`lock_open`, `lock_result`, `lock_empty`, `lock_signal`). Its tooltip
says it is the same idea as AE2 pattern provider blocking mode.

### 3.2 What each mode does in the port

`ProcessingEngine` now loads **batches** and tracks every run put into a machine
(`runsSent`), the main results taken (`outputTakenUnits`), results flushed to storage
(`outputFlushedUnits`) and exact per-key/per-fluid ownership (`ownedInputs`, `ownedFluids`,
`ownedTools`, `insertedSpecial`). `MachineClaims` uses a per-engine owner key persisted in NBT so
a reloaded calculator/order keeps its claim, and other calculators are serialised by the same
host.

- **OFF**: next batch is loaded as soon as the machine has consumed/taken all inputs of the
  loaded batch and is not `busy()` (progress may still be running) — the original "as soon as
  the machine takes it". Only the same recipe runs in one engine, and ownership/claiming still
  prevents two orders/calculators mixing in one machine.
- **RESULT** (default): one batch at a time. The next batch goes in only after every run of
  the batch has produced its result, the results are taken from the machine and flushed back
  into network storage, the machine progress is finished, and the consumed input slots/tanks
  and special leftovers of the batch are empty/cleaned. With `batch = 1` this is exactly one
  run inside the machine; with `batch = N` a set of at most N runs is loaded together.
  An engine-owned special item is also returned to storage between batches (and loaded again
  for the next batch), so the special slot is empty before the next run's ingredients go in.
- **EMPTY**: like RESULT, and additionally returns the batch's kept tools/special items to
  storage at the end of the batch so **nothing** of that batch remains in the machine in
  front (inventory, special slot and tanks) before the next batch or completion.
- **REDSTONE**: inserts nothing while a redstone signal reaches this calculator; when off it
  behaves like OFF (original `locksBatches()` is false for REDSTONE). Output collection,
  cleanup and cancellation still work while powered.
- **Batch `N`**: `ProcessingEngine.prepare` inserts up to `N` **complete** runs of the same
  recipe at once, multiplied per run (items, fluids, seed), stopping early if the machine
  accepts only a prefix. A partial run is rolled back to storage; a machine that is full ends
  the set early and nothing is lost. Tools/special/ghost are set up once for the batch.
  Remaining runs are loaded in later batches.
- **`busy()`**: existing rule 5 is preserved — nothing is inserted while `busy()` is true
  (for example an Inscriber pressing or a GT machine reporting progress/output blocked).
  `running()` may be true while `busy()` is false; only OFF/REDSTONE-unpowered uses that to
  start the next batch early.

### 3.3 Things put in by hand or a pipe

An ownership ledger records exactly what the engine inserted and how much is still in the
machine. Before preparing a batch, while waiting and during cleanup:

- foreign items/fluids in input/tool slots, tanks, output slots or the special slot are
  **never** extracted into storage and never credited as job inputs/results. The engine does
  not start/mix a run while they are present; it reports them in the status/message
  (`WAITING_FOREIGN`, `foreignReport()`, window status text). When the player/pipe removes
  them, the order continues by itself.
- an exactly matching required tool (one) or matching required special item already in the
  machine may be **borrowed** for the recipe because it is not consumed; it is left where it
  is and never returned/taken as the engine's own. Extra copies or unrelated tools/items are
  foreign and are reported.
- `mergeItemStack` is not used by the engine; item moves go through the target's
  slot-aware insert/take methods and only accepted amounts enter the ledger. No thread other
  than the server thread calls the engine; GUI/window actions are packet-driven.

### 3.4 Machines that stop in the middle

`MachineTarget` has optional `stallReason(recipe)` (defaults to `refusal(recipe)`) and
`progress()`/`maxProgress()`. `ProcessingEngine` checks them while waiting, without failing
the order:

- `GregTechMachineTarget`: output blocked, progress waiting with max progress > 0, voltage
  too low for the recipe or no stored EU -> clear reason (`WAITING_OUTPUT_FULL`,
  `WAITING_POWER` / `WAITING_VOLTAGE`), `stallReason` also covers `refusal` validation.
- `GregTechMultiTarget`: missing controller/not formed/disabled/incomplete maintenance/no
  energy hatch/output full/voltage/power -> clear reason; maintenance/disabled/formed states
  are checked again every wait tick and the order resumes when repaired. A genuinely removed
  controller still salvages/fails as before.
- `FurnaceMachineTarget`: input waiting with no fuel or full output gives a clear reason.
- other targets: `refusal(recipe)` is used as the reason; a progress value that stops changing
  with `busy()` true also reports "not making progress".
- the order stays active with inputs/outputs preserved; when the machine reports no reason
  and progress/output resumes, the pending batch finishes by itself. Nothing is lost or
  doubled because the ledger only returns/takes owned amounts and expected outputs.

### 3.5 Restart, unloaded chunks and several orders/calculators

- The engine persists `runsSent`, `outputTakenUnits`, `outputFlushedUnits`, pending main
  output, ownership maps, tools/special, ghost state, owner key and machine id in its NBT.
  A reload rebinds by machine id; if the machine is temporarily not in the loaded list
  (chunk unloaded/machine chunk absent) it waits with `WAITING_MACHINE` instead of failing.
- `MachineClaims` holds a claim for the owner key while the engine owns the machine; the
  owner key is persisted, so a reloaded calculator/order reclaims its own machine and a
  second calculator waits. A machine with items/progress or foreign contents is never claimed
  and fed by a second engine. When chunks unload the tile entity does not tick; on reload
  mid-batch the ledger/expected counts continue from NBT.
- Several orders on one machine are serialised by the claim; `machineSlots` carries each
  calculator's live `ProcessingSettings` and redstone state so each calculator's batch/lock
  applies when it is selected.

## 4. Original texts vs port texts

Original: `scc.gui.sides.batch`, `scc.gui.sides.batch.tip`, `scc.gui.sides.lock`,
`scc.gui.sides.lock.tip`, `scc.gui.sides.lock.mode.*`, `scc.gui.sides.lock.state.*`,
`scc.gui.sides.lock.*`, `scc.guide.processing.batch`, `scc.guide.processing.modules1`,
`scc.guide.singularity.p.never_empty`.

Port: `assets/scc_processing/lang/en_US.lang` and `pt_BR.lang` under
`scc_processing.gui.lock*`, `scc_processing.gui.batch*` and the new
`scc_processing.state.waiting_*` keys. The port's Lock button uses the same four pixel icons
(`SccIcons.lock_open/lock_result/lock_empty/lock_signal`) and a tooltip that adds:
*"the same idea as AE2 pattern provider blocking mode"*.

## 5. Known limits of this note

- The automated coverage is in `OneAtATimeTest` (batch, all four lock modes, foreign items and
  fluids, four stall reasons, two calculators, restart/unloaded ticks), `OneAtATimeOrderTest`
  (two orders, calculator batch setting, unloaded order), `OneAtATimeRandomTest` (six
  deterministic random runs and two-calculator random runs counting all items/fluids every
  tick and recording the largest number of runs inside the fake machine), plus the existing
  GregTech/Furnace tests for the adapter stall reasons.
- No real game/dedicated server was started here; game-side GT/NEI/Create behaviour is
  inferred from the decompiled 1.7.3 sources and the port adapters/tests.
- GT5U's real energy/maintenance/recipe-map internals are reflection-based; the new stall
  reasons cover the fields the port can read (`mProgresstime`, `mMaxProgresstime`,
  `mOutputBlocked`, `mMachine`, `isAllowedToWork`, repair status, output room, stored EU
  fields/methods). A machine that stops for a reason its adapter cannot observe still waits
  without losing the order (it reports "not making progress").
- Original `lockTimeout()` auto-release is intentionally not copied (see 3.1).
- AE2 1.7.10 has no standalone "pattern provider"; the blocking-mode comparison is about the
  idea of one pattern/batch at a time, as the task asks.
