# Many machines per processing order

Research and design for task 64: one `ProcessingOrderJob` drives several machines at once,
shares them fairly, survives save/load, reports progress/ETA, and stays cheap at 200 machines
and 20 orders.

## What the original 1.7.3 does

The reference tree (`fonte-1.7.3`) was read as background, not copied:

- `network/CraftJob.java` is one active step at a time (`index` moves through `steps`).
  A step finds every matching `ProcessingCalculatorBlockEntity` with `machinesFor(view, step)`
  (cached for 40 game ticks, `CraftJob.java:4620`). Parallel *steps* are separate derived
  `CraftJob`s (`branches`, bounded by the `parallelSteps` server setting, max 32,
  `CraftJob.java:4763`), not several machines inside one step job.
- `network/MachineShare.java` gives a fair share of a machine kind across jobs. A job asks
  `MachineShare.want/quota` using `kindAll` (the number of machines of that kind) and its
  currently held machines (`CraftJob.java:3482`); it releases idle machines above its quota.
  Quotas rotate over time so an old large order does not keep extra machines forever.
- `network/ProcessingCalculatorBlockEntity.java` keeps one job filter/reservation per
  calculator and runs its own machine. `SccTier.ticksPerOperation` is the machine polling /
  operation speed; `parallelJobs` is used by other calculators (Calculation Crafter,
  Transfer), not by the processing calculator's job count.
- `network/JobDetails.java` sends, per step, up to four machine spots with machine id/name
  and block position (`machineSpot`, `spot`, `JobDetails.java:385-510`). The Jobs window
  (`client/screen/JobsPanel.java`) shows the detail rows, including the machine list and
  ETA (`scc.gui.jobs.eta=~%s left`, `scc.gui.jobs.eta.estimating`), and the job list row
  shows how many machines are working on the step. ETA in the original is measured from
  completed counts over time (`CraftJob.etaLine`, `etaSamples`) rather than a prediction.

The port's earlier order job kept the original single-engine model: one `ProcessingEngine`
and one machine per step, so a 64-run step on eight machines ran sequentially. Task 64
needs true many-machine execution in one job, including simultaneous independent steps of
the plan graph.

## Port design

### Job graph and machine uses

`ProcessingOrderJob` keeps the planned step list and `stepRunsDone[]`, plus a list of
`MachineUse`s. Each use owns one ordinary `ProcessingEngine` bound to one machine (one
`MachineTarget`) and one step. `ProcessingEngine` itself is unchanged in contract: it still
drives one machine at a time and all existing engine tests keep passing. `engine()` returns
a compatibility façade engine used by old callers/tests.

Every tick:

1. Existing uses are ticked. Inactive uses are retired; their finished runs update the
   step and any parked tools/special items are captured in the job ledger. A machine that
   disappeared fails the job with recovery, matching the old single-engine rule; a machine
   that breaks before use is simply not a candidate.
2. Table steps run from shared stock without consuming machine slots, partial runs
   allowed.
3. Machine steps are scheduled in round-robin over all incomplete steps that have enough
   stock/fluid inputs. The step's stock availability subtracts reservations for active
   engines' not-yet-sent runs (`runsPlanned - runsSent`), self-consuming seeds and reserved
   fluids, so two machines never promise the same ingot or mB.
4. Results and output returns are flushed back through the host storage.

A step starts when its own inputs exist; it does not wait for earlier plan indices. This
lets a downstream press run on the first rods while another machine still makes rods.

### Scheduling and batching

Candidate machines are filtered by recipe match, availability, refusal, busy/running,
foreign ownership, stall reason and usable contents; required tools/special items are moved
from network storage when missing (`ensureTools`). Candidates are ordered by machine
priority, estimated ticks (fast machines first), calculator tier (`ticksPerOperation`) and
id. The machine target identity (`machineIdentity`) prevents two calculator faces sharing
one tile entity from double-booking it.

The candidate list is cached per step and refreshed at most every 10 job ticks (or sooner
when the machine-slot list changes). Ticking a job does not scan all slots for each step
when the quota is already held; when a machine finishes, the next free candidate is chosen
from a persistent cursor. A missing/busy/refused machine is skipped for this search and a
tool-fetch failure gets a 20-tick cooldown.

`uniformTicks` (all candidate machines have the same estimated run length) lets the
scheduler give each free machine a proportional chunk (`ceil(remaining / free quota
slots)`), capped at 16 runs (aligned with the original `CraftJob.SHARE_CHUNK = 16`), so an
engine runs several runs before being recreated without locking the whole target onto one
machine that happened to be free first. Mixed-speed machine sets keep one-run chunks and
are always scanned from the fastest candidate, so fast machines take more work and the
last one or two runs wait for a fast machine instead of waking a slow one.

### Fair sharing

`OrderShare` adapts the quota idea of `MachineShare`:

- Started jobs are in a per-network roster. Quota is computed per machine kind/network,
  split first by player (sorted names), then among that player's orders, with base shares
  and a remainder rotated every 400 ticks and a second half-phase salt for orders.
- Quotas are cached per key, world tick, machine count and roster version, so 20 jobs do
  not each re-sort the roster.
- A player's orders therefore cannot take every machine while another player's order
  waits, and an old big order rotates an extra machine to a waiting small order.

### Tools, special items and ledger

A finished `ProcessingEngine` may leave a recipe tool or special item in the machine
(especially in lock modes). `OrderLedger` parks those items per machine id at job level.
The next machine use adopts parked items it actually finds, cancels/finishes return them to
the job stock/network exactly once, and a broken machine forgets what cannot exist. This
keeps multi-step/multi-machine orders from reporting the job's own retained tool as foreign.

### Save/load and old orders

`writeToNBT` stores each step's progress, the `uses` list (step, machine id, calculator
coordinates, machine name, engine NBT), the ledger and abort/return state. On load, each
engine is restored unbound to a machine and rebound by machine id on the next offer; a
machine in an unloaded chunk keeps the use alive until it returns. Jobs written by the
previous single-engine version (`engine` + `stepIndex`) are migrated: previous steps are
marked done, an active engine becomes a `MachineUse`, and a completed/failed engine's
state is honoured.

### Progress, ETA and the window

`estimatedTicksRemaining()` estimates the remaining step runs from observed active
machines' speed/progress and available candidate machines (recomputed every few ticks).
`machineUses()`/`stepMachineUses()` expose `MachineUseView` with step, machine name/type,
calculator position (`place`) and run counts. For every connected calculator slot the job
calls `progressJob(...)` with ETA, machine count on the current step, and the machines'
names and places. `TileEntityProcessingCalculator` syncs these fields to the client
snapshot; the Processing Calculator window shows `~N s left`, the `N machines` count and a
tooltip listing each machine's name and place (localized in en_US and pt_BR). The Network
Tool report's Orders section lists running orders of the network with the same ETA/step
machine count/name/place rows (`scc_parts` lang files, both languages).

### Cost

Target: 200 machines and 20 orders remain below 1 ms/tick of CPU on average, with no full
machine search every tick. The design avoids O(jobs × machines × uses) work:

- machine slot lists and a slot-id map are built once per stabilised slot list, and the
  host shares one slot list per network view across jobs in a world tick;
- candidate capabilities and quota are cached; held-quota ticks only check step stock and
  air/fairness state;
- active uses reuse their bound slot and `Offer` object, update ETA/progress every few
  ticks, and the job window reports only when its signature (including ETA) changes;
- machine emptiness probes on `MachineTarget` avoid allocating item/fluid snapshots for
  empty machines every tick;
- engine preparation has a map-light fast path for ordinary single-ingredient recipes and
  single-key pending flushes avoid temporary lists.

`ManyMachinesCostTest` runs 200 machines, 20 orders, 250 runs each (cook time 20, a normal
recipe duration) and asserts the job's per-tick CPU average is below 1 ms;
`ManyMachinesRandomTest` runs 1000 random multi-machine orders (items, fluids, table
chains, saves, cancels) and checks exact item/fluid conservation every tick. The scheduler
and engine hot paths also avoid per-tick full scans and snapshot allocations, which keeps
short recipes fast.

## Defects found and fixed

| Defect | Test | Fix |
|---|---|---|
| 1. An order blocks itself with its own parked mould (next step needs another, or the only machine is parked in another step). | `parkedMouldOfOneStepDoesNotBlockTheNextStepOnTheSameMachine`, `parkedMouldInOneMachineIsRecoveredForAnotherMachineThatNeedsIt`, `twoOrdersWithTheMouldsOfEachOtherDoNotBlockEachOther`, `twoOrdersWithTheirMouldsInTheMachinesOfEachOtherDoNotBlockEachOther` | The ledger remembers the machine place. Parked items the next step does not need, or that another machine or order waits for, are taken back from idle unowned machines first; a missing member of a tool set lays the whole set down. |
| 2. A finishing order takes a mould out of a machine another order owns; a stalled use cannot fetch its tool again. | `finishingOrderNeverTakesTheMouldFromAMachineAnotherOrderOwns`, `stalledUseFetchesItsToolAgainFromTheNetwork` | `recoverLedger` never touches a machine with an owner and waits for it to be free; the engine re-reads missing tools from the order/network storage while a run is loaded. |
| 3. The player takes a parked mould by hand; the ledger entry stays and the order stays `RETURNING` for ever. | `playerTakingAParkedMouldDropsItsLedgerEntryAndFinishesTheOrder` | `OrderLedger.recover` drops an entry when a loaded machine no longer has the item; an emptied parked record is forgotten. |
| 4. Chunk unload/load without a restart leaves offers and cancels on the dead tile entity. | `anOrderGoesOnAfterTheChunkOfItsMachineWasUnloadedAndLoadedAgain`, `aCancelTakesNothingFromTheDeadTileOfAnUnloadedChunk`, `aSingleCalculatorRebindsToTheNewTileToo` | Offers carry the machine place and identity; a changed identity rebinds the engine to the live target before any work or cancel, including the single-engine path. |
| 5. Restart in the middle of a cancel or abort forgets the machine contents. | `aRestartInTheMiddleOfACancelForgetsNothing` | A stopping engine keeps its bound machine id/place through NBT and waits for the machine before collecting and returning what is inside. |
| 6. A broken or turned calculator leaves the order waiting for ever, also on cancel. | `otherMachinesTakeOverWhenACalculatorIsBroken`, `anUnstartedRunIsTakenOutOfAMachineWithoutCalculator`, `aCancelWithoutTheCalculatorGivesEverythingBack`, `anOrderWaitsForItsBrokenCalculatorAndGoesOnWhenItIsPutBack`, `aCalculatorTurnedToAnotherMachineOfTheSameKindLeavesNothingInTheFirst`, `aMouldParkedInAMachineWithoutCalculatorComesBack`, `aMachineBrokenWhileTheOrderDidNotSeeItEndsTheOrder`, `aMachineReplacedWhileTheNetworkSleptAfterARestartEndsTheOrder` | `WorldOrderHost.lookForMachine` tells `UNLOADED`, `GONE` and `STANDING`; a standing machine winds down through its own target and its remaining runs go to other machines, while a gone machine drops what cannot exist. |
| 7. Orders of separate networks share one quota; an order without a machine of that kind takes a share. | `OrderNetworkNameTest`, `anOrderThatNoMachineAcceptsTakesNoShareOfTheMachines` | `WorldOrderHost.networkKeyOf(NetworkView)` names a cable network by dimension and lowest site; `OrderShare` keys by network and machine kind, and an order only becomes ready for a kind when it actually finds a candidate. |
| 8. A short second fluid leaves the first fluid in the machine and fails the order. | `aShortSecondFluidRollsTheRunBackAndTheOrderWaitsForMore` | The engine rolls the partial run back (first fluid returns through pending fluids) and reports a wait/retry instead of a hard failure; already-finished runs are credited. |
| 9. New slot objects every tick clear the candidate cache in the real game. | `newSlotObjectsInEveryTickDoNotStartTheSearchForMachinesAgain`, `twoHundredMachinesAndTwentyOrdersStayBelowOneMillisecondPerTickAverage` | `ProcessingOrderJob.sameMachines` compares calculator/machine positions, machine identity, tier and settings instead of slot object identity; the cache is rebuilt only when those change. |
| 10. Ledger missing ticks rise per missing machine and while the network is offline, forgetting tools of unloaded machines. | `mouldsOfMachinesThatAreOnlyUnloadedAreNeverForgotten`, `theWaitForAnUnknownMachineCountsOncePerTickAndNotWhileTheNetworkSleeps` | One ledger wait counter per tick, incremented only when the host storage is loaded; `UNLOADED` machines are waited for and only genuinely unknown machines time out after 200 ticks. |
| 11. One special item between two machines makes both wait for each other. | `oneSpecialItemServesTwoMachinesWithoutAStall` | Each machine reports the whole tool/special set it lacks; `toolsReady` releases idle items and only an in-use tool blocks another machine, while the ledger passes the item on between uses. |
| Finished pieces stayed in `ProcessingOrderJob.stock` until `startReturn`/`flush`. | `finishedTargetsReachTheNetworkAsEachRunFinishes`, `finishedTargetsWaitInTheOrderWhenStorageIsFullAndAreTriedAgain`, `piecesDeliveredBeforeACancelStayWithThePlayer`, `savedAndLoadedOrderDoesNotDeliverTwoPiecesTwice`, `finishedTableStepsReachTheNetworkInTheSameTick`, `targetUsedAsIngredientIsKeptBackOnlyAsLongAsTheOrderNeedsIt`, and part of `everyOrderEndsAndNothingIsLostWhateverHappens` | After each tick's machine and table work, target output not reserved as a self-consuming seed or needed by remaining runs/steps is inserted into `host.storage()` in the same tick. What does not fit stays and is retried. The cumulatively delivered count is saved in NBT, so progress never goes back and pieces are never delivered twice; delivered pieces stay after cancel/fail. |

## Limitations / honest notes

- `tier.parallelJobs` is only used as a conservative sum cap in `StepCandidates`; for the
  Processing Calculator the original tier's meaningful job property is
  `ticksPerOperation`, which is honoured in machine preference. The cap almost never binds
  because at least one parallel job per machine is always available.
- ETA is a deterministic estimate from active machine speed and step progress, not the
  original's historical rate sampling. It shows the current known estimate, not a promise.
- The Processing Calculator window reports machine details in its status/progress area
  tooltip and compact lines; the full machine list lives in the Network Tool Orders report
  and the sync payload. There is no new standalone Jobs screen in this port.
- Tests use faithful fakes; the game/server was not launched in this environment.
