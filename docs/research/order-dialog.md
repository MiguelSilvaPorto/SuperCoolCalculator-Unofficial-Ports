# Ordering, order dialog and recent orders: original SCC 1.7.3 compared with the 1.7.10 port

Original sources are the decompiled 1.7.3 tree under
`scratchpad/scc/fonte-1.7.3/de/scc/calculator` and the original language files under
`scratchpad/scc/x/assets/scc/` (MIT, XxRonaldxX). Paths below are relative to
`de/scc/calculator/`. The port keeps its own networking, planning and UI classes; only the
behaviour, layout rules, text keys and sound were adapted.

## 1. What the original does

### 1.1 Target stock and the plan

- `CraftSim.check` copies live stock into a `Sim` and removes the target key from that copy
  into a seed (`var10.stock.remove(var0)` before planning). The order preview therefore
  shows what the network can **make** for an order, not what is already stored. Our
  `OrderPlanning.planningStock` removes the exact target `ItemKey` for the order path only;
  the general `CraftPlanner` semantics (existing stock can satisfy a plan) are unchanged.
- The original 1.7.3 `CraftSim` also supports seed inputs and kept tools and computes a time
  estimate in `OrderPreview.duration` (`<60s`, minutes, hours). The 1.7.10 port's
  `CraftPlanner` has no seed-input support, so a recipe that consumes its own output is
  reported as missing rather than crafted from a seed; the port preview shows steps,
  crafts, stored/crafted/missing materials and fluid/tool lists, but no duration estimate
  because 1.7.10 machines have no common rate API here.

### 1.2 Opening the order window

- `NetworkTerminalScreen` opens the dialog for the craftable key of an item:
  - middle-click a storage grid entry (`button == 2`) when it has a craftable order key;
  - left-click an empty/craftable-only entry;
  - click a recent-order row entry;
  - and through the dedicated "order" action in the item tooltip.
- A closed dialog never consumes terminal clicks, scrolling or key presses. Our
  `GuiTerminal` first asks `OrderDialog.mouseClicked`/`keyTyped` and only receives `true`
  while the dialog is open; `mouseScrolled` has the same guard. Opening the dialog closes
  the terminal's category/filter/rail popups.

### 1.3 Dialog layout and controls (`client/screen/OrderDialog.java`)

- Fixed width 230 px, height 156 px with the default one-line cost grid, growing to 216 px
  with the three-row cost grid (the request target is 427x240 GUI pixels); the port clamps
  the window inside the screen with a 4 px margin.
- Amount field at `y=72`: accepts digits, `k`/`m`/`g` short forms and arithmetic such as
  `3*64+10`, `64/4`, `(16-8)*2` (adapted from `client/screen/AmountMath.java`). Invalid
  expressions show `= ?`, results `= %s`, over-limit values `= %s (max)`.
- Amount presets 1 / 8 / 32 / 64, `+`/`-` step buttons (`Shift` 16, `Ctrl` 64), a `Max`
  button, a confirm button at the bottom left and `Cancel` at the bottom right. Wheel over
  the amount changes it (Shift 16, Ctrl 64; a pristine default 1 jumps to the step); wheel
  over the cost grid scrolls up to 3 rows of materials.
- Preview requests are delayed by 250 ms after typing/opening; only the answer for the
  latest nonce is accepted. Quick successive edits therefore produce a bounded number of
  server requests, and stale answers cannot replace a newer plan.
- `Max` asks the server for the largest amount that can be built from current stock (target
  stock excluded) with exponential search and binary search, then fills the field and
  requests its plan; if nothing can be built the failure reason is shown.
- Enter confirms; when no plan exists yet it waits for the next answer and orders then.
  Impossible plans keep the dialog open with the reason/missing report. Escape, Cancel or a
  click on the veil closes it. Clicking inside without hitting the field drops focus.
- Texts are in `assets/scc_order/lang/{en_US,pt_BR}.lang`; the port enforces equal key sets
  and `%s` counts in `OrderLangTest`.

### 1.4 Preview report and result

- `OrderPreview` builds lists of stored/crafted/missing materials, steps, crafts, tools and
  fluids. The port carries bounded lists in `OrderPlanData`; `OrderPlanCodec.encodeBounded`
  repeatedly trims the longest list by 25% until the GZIP-compressed payload is at most
  30,000 bytes and keeps the omitted count for each of the seven lists.
- On execution the server consumes/produces through the existing 1.7.10 storage/fluid
  interfaces, refreshes the open terminal list, sends a result and plays
  `order_placed.ogg` (throttled 150 ms on the client), plus the ordered/failed chat line.
  Items that do not fit in the player inventory are dropped at the player's feet
  (`OrderDelivery.atPlayer`); no item is silently discarded. Tools/remainders returned by
  the existing `CraftExecutor` follow its rules.

### 1.5 Craftable set

- The original terminal asks for the craftable item set and marks:
  - craftable items that are **not in stock** as extra grid entries with count 0 and a
    small blue plus badge at the bottom-right of the slot;
  - craftable items that **are in stock** with the same badge (the port puts it at the
    top-left so it does not cover the stack count);
  - tooltips with `scc.gui.terminal.craftable`, `scc.gui.terminal.order.tip`,
    `scc.gui.terminal.order.middle` and the original recent-order lines.
- `CraftableIndex` keeps plain recipe outputs as sorted `(itemId, damage)` packed longs for
  fast lookups and exact-NBT outputs separately: a tagged stack is craftable only for its
  exact NBT key and is never folded into the plain `(id, damage)` entry. This fixes the
  original ambiguity for NBT-bearing recipe outputs.
- The set is GZIP-compressed with a CRC32 version (`CraftableCodec`), split into at most
  8,192-byte chunks (`OrderCraftableMessage`) and sent lazily, one chunk per server tick per
  player (`CraftableSync`/`OrderServer`). A client re-requests/resyncs when the version
  changes; corrupt or mismatched chunks are ignored.
- The rail's `craftable` button (the original `hammer` glyph) toggles display of
  not-in-stock craftable entries. The choice is persisted as `showCraftable` in
  `TerminalPreferences` (default on; existing config files without the key keep it on).

### 1.6 Recent orders

- The original keeps at most 18 orders per player, newest first, one line per item
  (`RecentOrders.MAX = 18`). Ordering or reordering the same item moves it to the front and
  replaces the amount. Right-click removes a line; plain click opens the order dialog with
  that amount; Shift + click orders the same amount again immediately.
- The port stores this list per player UUID in overworld `WorldSavedData`
  (`RecentOrdersData`, data name `scc_unofficial_recent_orders`) so it survives restarts and
  is isolated per player. `RecentOrders` validates the open terminal on every request and
  pushes the updated list after a successful execution, a forget, or a terminal open.
- The row is drawn one row above the pinned items (`y = 32 + recentRows * 18`), shows
  `min(columns, lines)` icons, consumes clicks on its empty slots, has the original
  tooltip (`Last order: %s`, click/Shift hint, remove hint) and shrinks the storage grid by
  one row only while at least two grid rows remain.

## 2. Port architecture and differences

- **No 1.7.10 global task scheduler**: packet handlers only enqueue work onto
  `OrderRequestQueue`; `OrderServer.tickServer()` drains it on the server thread, executes
  hand-written validation (open terminal coordinates, target stack, 1..1,000,000 amount,
  per-player 4 plans/20 ticks rate limit, recipe-preparer state key) and submits immutable
  stock snapshots to `OrderWorker` threads. Worker completions are drained in the same
  server tick, so world access stays single-threaded.
- **Five millisecond plan budget**: the queued request handoff and the worker completion
  callbacks share `OrderServer.TICK_BUDGET_NANOS` (5 ms) in every `tickServer()`. Both
  `OrderRequestQueue.drain(budget, clock)` and `OrderWorker.drain(budget, clock)` check the
  elapsed time before taking the next item and leave the rest for the next tick; the clock
  is injectable so `OrderServerTest` verifies the split deterministically with five 1 ms
  callbacks and the remaining two deferred. A single request or completion cannot be
  preempted inside its own call; the search itself always runs on the worker.
- **Window close cancels the search**: `ContainerTerminal.onContainerClosed` calls
  `OrderServer.playerClosedTerminal`, which calls `PLAN_TRACKER.cancel(player)` before the
  availability cleanup. The running `OrderPlanTracker.Search` token becomes cancelled, the
  planner's cancellation checks (`search::isCancelled`) stop the worker, and the completion
  callback sees `isCurrent(search) == false` and sends nothing. `OrderServerTest` covers a
  worker search that observes this cancellation after `playerClosedTerminal` with a null
  world.
- **Slow plan feedback**: `OrderDialogModel` records when a preview or max request is sent
  and exposes `isWaitingLong(now)` after `WORKING_DELAY_MS` (1000 ms). `OrderDialog.drawPreview`
  shows `scc.gui.order.preview.working` ("still working ...", "ainda trabalhando ...") once
  that threshold is reached; before it the text stays `scc.gui.order.preview.wait`.
  `OrderDialogModelTest` checks the 999/1000 ms boundary for both plan and max requests,
  and `OrderLangTest` requires the key in both language files.
- **Other entry points**: `OrderMaxPlanner`, tree requests and order requests also run on
  `OrderWorker`; availability checks use the same worker pool. `StandingOrders.tick` and
  `ControllerJoin`/`UpgradeRun` planning also submit to the shared `OrderWorker` (or an
  injected test worker) and their completions are drained by `OrderServer.tickServer()`
  under the same five-millisecond budget. Stale rule/controller/input answers are discarded
  and an in-flight submission is not duplicated; see `StandingOrdersAsyncTest`,
  `ControllerJoinTest` and the real-plans note.
- **Plan answer**: includes the preparation state key when recipes are not ready; rate
  limiting answers `BUSY`; all failures carry `scc_order.reason.*` keys. Large orders are
  planned asynchronously; plan answers are bounded to 30,000 bytes.
- **Fluids**: the 1.7.10 fluid network store in this port is currently empty at the order
  boundary (`FluidStore.empty()`), so fluid recipes requiring a fluid store are reported as
  missing; the protocol, preview lists and tooltip formatting already carry fluid lists.
- **Max**: exponential probe + binary search over `CraftPlanner.plan` on the worker thread;
  bounded by the 1,000,000 order cap.
- **NBT**: item keys include exact NBT; the recent list persists exact keys through
  `TerminalItemCodec.encodeKey/decodeKey` and wire packets use `OrderWire` (numeric registry
  IDs plus compressed NBT).

## 3. Measurements observed in tests

From the Part 1 unit tests (JUnit, on the development machine):

 - `OrderPerformanceTest`: planning a depth-24, 6-alternatives-per-level graph for amount
   1,000 averages about 5 ms; amount 1,000,000 about 3 ms; submitting to `OrderWorker` took
   about 4 ms on the caller thread and the worker finished in about 6 ms wall time (the
   completion callback was observed on the caller/server-drain thread).
- `OrderServerTest`: a worker blocked inside a job does not hold `tickServer()` (the tick
  returns while the worker is still waiting); with a fake 1 ms-per-completion clock the
  five-millisecond tick runs five of seven completions and the second tick runs the other
  two. `OrderRequestQueueTest` and `OrderWorkerTest` check the same budget boundary for
  requests and completions separately.
- `CraftableTest`: 40,020 entries (40,000 plain plus 20 exact-NBT) compress to about 435
  bytes and encode in about 6 ms / decode in about 88 ms. That fixture uses highly
  repetitive synthetic ids; real recipe sets with spread-out ids produce larger payloads,
  which is why the chunked transfer is capped at 8,192 bytes per chunk and 512 chunks.

## 4. Known limits / not tested in game

- Started-server / real Minecraft client interaction (actual widget rendering, mouse wheel
  routing, sounds and dedicated-server multi-player runs) was not run in this environment;
  the code was compiled and tested headlessly. The shell/UI pieces (dialog, badges, recent
  row) are kept as thin calls over testable models/helpers (`OrderDialogModel`,
  `OrderAmount`, `OrderMaxPlanner`, `OrderRecentHistory`, `OrderRecentRow` geometry,
  `OrderTerminalList`) and all codec/message rules have headless tests.
- `CraftPlanner` has no seed-input or tool-return planning equivalent to the original
  `CraftSim` seeds/tools; those recipes fall back to missing materials as documented above.
- No `OrderPreview.duration` time estimate yet (machine rates are not exposed by the 1.7.10
  port's crafting layer).
- The recent-orders WorldSavedData persistence was tested through its NBT
  `readFromNBT`/`writeToNBT` with an injected key codec, not by starting a dedicated server.
