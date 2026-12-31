# Crafting and terminals that never slow the server or the picture

Design and measurements of task 80. It starts from `storage-speed.md`: keyed storage and one shared stock with a version.

## Shift crafting

Before, a shift click searched all recipes for every craft and took the nine ingredients one by one.

**Finding the recipe** (`CraftingRecipeCache`, one for the server). For the set of items in a grid, no matter where they
lie and how worn, charged or enchanted they are, the few recipes that could match are remembered in the order of the game.
A worn tool, moved items and a grid without a recipe ask only those. Recipe classes of other mods with a matching rule of
their own are always asked. GregTech's classes only add conditions to those of Forge and are sorted by their ingredients.
The memory is emptied when recipes are prepared anew, and when the list has another size or another last recipe.
Repairing two tools comes first, as in the game.

**Groups** (`ShiftCraftSession`). When the result depends only on the kinds in the grid (the four plain classes of Minecraft
and Forge) and no ingredient leaves something behind, the number of crafts is calculated from the room of the player, the
grid and the stock. The ingredients of each kind are really taken with one extract **before** anything is given out. A
stock smaller than announced makes the group shorter; nothing can be doubled. Everything else is done one by one: buckets,
tools, GregTech recipes (their result copies charge and NBT), other mods.

**Time.** A click gets 2 ms in a tick, all players together 6 ms; the rest follows in the next ticks while the window is
open. Between two ticks the job holds no items. It ends when somebody else changes the grid, the block is gone or the player
clicks something else. One shift click at a time, one step in a tick, forty requests of a player in a tick; more are dropped,
there is no queue.

**Events.** `ItemCraftedEvent`, `onCreated`, statistics and achievements come once for each single craft, with the grid as
it is at that craft. A crafting table does the same for a shift click, and listeners look at the grid, count crafts or give
something back for each call. Before this work the terminal sent no event at all. When a listener changes the grid or the
inventory, the group is dissolved and calculated again. A listener that changes the stack changes what the player gets.

## Terminals

- `StockLog`: each network is compared once for all windows, and only when its version changed. If comparing is
  expensive the next one waits, so that it stays near a twentieth of the time.
- `TerminalFeed`: the first list and all changes go out in parts of 64 KB before packing, one in a tick for each window, 1 ms
  each and 4 ms together. The window can be used from the first part on.
- Clicks no longer make a list at once; the next tick makes one for all of them.
- "Only with ingredients": a pass goes on to its end when the stock changes and the next one follows a second later. Before,
  every change stopped it, so beside a mob trap it never ended.

## The window

`TerminalViewModel` keeps the list in order instead of making it anew. Changes are merged in, names are asked in portions
and remembered, another order or search is worked out in steps between pictures while the old list stays visible (1.5 ms in
a picture). Lines without a name yet stand last by name and are found by a search as soon as they have one. Pictures of
items are made only for visible places and can be given up by the memory.

## Orders, crafters, safety net

- All orders of a network share one list of machines in a tick. Waiting orders are looked at every 8 ticks, in turns, with
  2 ms for each world and 6 ms together. One broken order no longer stops the others of its world.
- Crafters tell their progress at most every 10 ticks, and always when they are finished.
- `WorkLoad` adds up what each network costs in a second. Above its share (2 ms in a tick on average) its background checks
  get rarer, up to 20 times; `/scc status` names place and cause. All limits are in the group `load` of the settings file.

## Before and after

Measured by hand with 60,000 recipes (plain shaped ones, so the old search is shown rather too fast) and 50,000 kinds of
enchanted swords. Eight other builds ran on the computer (processor at 100 %), so single times are far too high and vary;
the relation and the counted operations are what matters. Best and worst of four rounds, the first (cold) round left out.

| Case | Before | After |
| --- | --- | --- |
| Shift click, 3x3 recipe, 2,304 crafts | 52,900 - 70,100 ms in one tick, 20,736 storage calls | 1.4 - 3.3 ms in 1 - 2 ticks, 12 - 16 storage calls |
| Shift click with a tool that wears out, 256 crafts | 6,600 - 10,700 ms in one tick | 21 - 46 ms, spread over 7 - 14 ticks |
| Reading 60,000 new recipes once (at the start of the server) and the first search | - | 10 - 21 ms (cold: 113 ms) |
| Terminal looks, nothing changed, each window | 22 - 39 ms | 0.01 - 0.13 ms |
| Terminal looks, one kind changed | 59 - 86 ms for each window | 10 - 20 ms once for all, 0.1 - 0.3 ms for each window |
| Opening 50,000 kinds, server | everything in one tick | 180 - 220 parts of 1 ms |
| Window with 50,000 kinds, one change | 290 - 450 ms in one picture | 3 - 9 ms in one picture |
| Window, another order or search | the same again | 45 - 230 pictures of 1.5 ms, the old list stays visible |

Counted in tests, independent of the computer: 50,000 kinds arrive in 76 packets with 792 KB together, the largest 10 KB, the
first with 668 kinds. Twenty new kinds in a second cost each window 552 bytes in a second. Ten windows compare once.

## After the review

The numbers above stay as measured; the counted test numbers above were the same before and after these repairs.

- A failing container ingredient is asked before the craft event. A craft that does not happen fires no event, gives
  nothing and consumes nothing, for both a click and a shift click. Ingredients are still consumed after the event, as in
  `SlotCrafting.onPickupFromSlot`.
- The recipe cache is emptied when the server-start capture of the recipes becomes ready as well as when the list is
  announced as changed. A recipe replaced in the middle of the list during the quiet period is seen.
- A first list stays marked as loading for every part while the initial kinds are still being sent; kinds that changed
  during loading do not shorten it.
- While a stock comparison is paused, a window skips its fluid list, order poll, feed and cost record and checks again
  when the pause ends; after the pause the window goes on.
- A crafter tells its progress on the tick any job finishes, even when another job remains.
- Stack sizes were not added to the recipe cache. The 1.7.10 `ShapedRecipes`, `ShapelessRecipes`, `ShapedOreRecipe` and
  `ShapelessOreRecipe` count occupied slots and ignore stack sizes, and the recipe classes of the pack behave the same.
  Classes whose matching rule is not known to ignore the size are not repeatable: `matches` is asked again for every
  lookup and every count change, so their behaviour is unchanged.

## Spread chests (task 108)

The measurements use the same kind of network as the mod: a cable spine with branches, one
standalone Storage Connector and one 27-slot ordinary chest behind every even cable; the 128- and
512-chest layouts hold 2,560 and 10,000 kinds respectively. The fixtures are `SpreadChestFixture`,
with a `CountingChest` that counts every `getStackInSlot` and `setInventorySlotContents`.

### What changed

- `NetworkView` keeps, for every foreign source, the kind and count remembered in each slot and a
  lazy kind-to-slots index (`Source.slotsByKey`). Taking a kind asks only those candidate slots
  instead of walking every slot of every connector. Inserting uses `StorageLogic.insert` while
  recording the slots that really changed. The touched slots are read back; if one no longer
  matches what the stock remembered, only that one chest is read again (`reconcileWith`). A
  changed target, keyed storage, refused key access, shared storage or a foreign setter that does
  something unexpected falls back to the budgeted refresh path. Nothing is taken from a remembered
  count: every take/put still calls the storage's own slot methods, and the after-state is checked.
- `ShiftCraftSession` plans a repeatable group from all room and stock up to the remaining click
  crafts instead of limiting it by a timer estimate. One click is one group. Extraction time is not
  charged per craft inside the group, and a step that reaches its deadline after finishing what it
  can marks the session done when no result/room remains. Non-repeatable recipes keep the
  one-by-one path and still progress on every tick when the network is heavy.
- `StockLog.look` compares `network.version()` and does not skip a look or wait for a previous pause
  when the version changed, so a click's terminal list appears in the same tick even if another
  window already looked in that tick. The background pause and cost accounting for expensive
  comparisons stay unchanged.
- `ContainerCraftingTerminal` has a package-private test constructor for a seeded grid and listener;
  its public constructor and network protocol are unchanged.

### Shift crafting: before and after

Before is the old `NetworkView.recordMutation` path: every mutation asked for a budgeted refresh,
which can read many unrelated chests in turns. After is the touched-slot/indexed path. Times are
from the noisy machine used for the earlier table; the relation and the counted reads/writes and
refresh calls are the proof. The times were taken after the `@BeforeAll` warm-up where present.

| Case | Before | After |
| --- | --- | --- |
| 128 chests, 2,560 kinds, 576 crafts (2,304 planks) | 34 ticks, 117.5 ms total, 24.5 ms worst tick; 171,957 reads (49.76x 3,456 slots), 121 writes, 130 extracts, 121 step refresh calls / 7 passes | 1 tick, 5.2 - 12.7 ms total (noisy), 2,307 reads (0.67x), 58 writes, 2 extracts, 0 step refresh calls |
| 128 chests, 14 planks each (1,792 stored = 224 from storage; the 8 grid planks make one more = 225) | 10 ticks, 31.8 ms, 9.1 ms worst tick; 113,884 reads (32.95x), 137 step refresh calls | 1 tick, 4.6 - 9.7 ms, 4,545 reads (1.32x), 128 writes, 0 step refresh calls |
| Heavy 128 chests, 2,304 planks | 8 ticks, 18.2 ms, 68,936 reads (19.95x) | 1 tick, 3.8 ms, 2,307 reads (0.67x) |
| 512 chests, 10,000 kinds, 576 crafts (2,304 planks) | 9 ticks, 22.9 ms, 4.0 ms worst tick; 61,768 reads (4.47x), waited in a tick | 1 tick, 6.9 ms, 2,307 reads (0.17x), changed every tick |
| Heavy 512 chests, 10,000 kinds, 2,304 planks | not separately recorded; same old refresh path | 1 tick, 7.1 - 24.0 ms under load, 2,307 reads (0.17x), no paused tick |
| Heavy slow path, 128 chests, 576 crafts | not separately recorded; non-repeatable recipes were already one-by-one | 67 ticks, 181.5 ms total, 13.5 ms worst tick; 49,260 reads (14.25x), 576 writes, changed every tick, 0 step refresh calls |
| Heavy slow path, 512 chests, 10,000 kinds, 576 crafts | not separately recorded | 66 ticks, 214.4 ms total, 14.3 ms worst tick; 48,177 reads (3.49x), 576 writes, changed every tick, 0 step refresh calls |

The 224/225 case is deliberate: 1,792 stored planks are 224 chests from the network, and the
eight planks already in the crafting grid make one more, matching the physical result of the real
client's shift click (ProvaBaus reported 225). The test name keeps the historical "224" label for
the stored amount, while the assertion checks 225 output chests.

The terminal/list side is covered separately by `CraftingClickTickTest`: a shift click changes the
terminal list, grid and player inventory in the same `detectAndSendChanges()` tick, and a heavy
click that cannot finish sends the result slot and inventory progress on every tick.

### Consumers with 128 chests

Each row is one measured operation on a fresh 128-chest fixture (3,456 slots): terminal click 64
logs, an order's table conversion of 16 logs to 64 planks, a crafter job of the same 16 crafts, a
requester order's execution, a standing-order conversion (`view.list()` + `CraftExecutor` +
`view.list()`), and one transfer-calculator `work` call importing logs into the network. Counted
slot reads and refresh calls are deterministic; millisecond timings are from the same loaded
machine and vary with JIT/load.

| Consumer (128 chests) | Before | After |
| --- | --- | --- |
| Terminal click, 64 logs | 3,561 reads, 7 refresh calls / 1 pass, 19.3 ms | 219 reads, 0 refresh calls, 9.2 ms |
| Order table conversion, 16 crafts (64 planks) | 2,000 reads, 4 refresh calls, 11.1 ms | 597 reads, 1 refresh call, 8.6 - 15.2 ms |
| Crafter, 16 crafts (64 planks) | 2,000 reads, 4 refresh calls, 13.9 ms | 597 reads, 1 refresh call, 18.6 - 28.8 ms |
| Requester, plan executed and counted | 2,455 reads, 5 refresh calls, 15.8 ms; `view.count(planks)` returned 0 after the 64 planks arrived | 1,054 reads, 2 refresh calls, 21.0 ms; count is 64 |
| Standing-order path, 16 crafts (64 planks) | 2,910 reads, 6 refresh calls, 2.8 ms | 1,508 reads, 3 refresh calls, 2.9 - 3.1 ms |
| Transfer calculator, one `work` call (moves 32 logs) | 287 reads, 0 refresh calls, 35.5 ms | 287 reads, 0 refresh calls, 31.8 - 41.9 ms (unchanged; it uses its own 256-slot read budget) |

`SpreadChestConsumerTest` asserts the counted bounds for these rows, not just prints them. On the
old path it fails the terminal click's zero-refresh assertion, the requester's stale `count(planks)`
assertion, and the other consumers' read/refresh bounds. The transfer calculator was already
bounded by its own read budget and is recorded as unchanged by this repair.

### Conservation and edge cases

- `SpreadChestConservationTest.twoThousandSeedsOfExternalChestChangesConserveEveryItem` runs 2,000
  random seeds with 4 ordinary chests and 12 steps each (24,000 steps). Between network operations
  another actor changes slots, fills or empties slots/chests, breaks and places chests, and unloads
  and loads chunks. Each step checks that no extract returns more than was asked or was visible,
  that an insert's accepted amount equals the real chest increase, that the sum of all chests,
  the external pool and the caller's held items is unchanged, and that a simulated operation
  changes nothing. The final fresh snapshot drains exactly what is visible; unloaded chests are
  never read (the fake world throws on an unloaded read). All 2,000 seeds pass.
- `SpreadChestFastPathTest` covers the indexed fast path's failure boundaries: a slot changed
  between plan and take re-reads only that chest (under 300 reads and no full refresh), foreign
  setters that merge elsewhere, do nothing or throw after writing are reconciled without losing or
  duplicating items, a target replaced by a keyed vault during an insert reconciles, two connectors
  sharing one backing storage still count and change once, filters keep hidden slots out, and an
  unloaded chest is not read and returns when loaded again. All 8 tests pass.
- `SpreadChestFastPathTest`'s first three fast-path tests also fail the old path on their counted
  refresh/read bounds; the others pin shared/filter/unload/keyed behavior while allowing the old
  path's retry semantics.

### Named timing tests

The timing assertions live in `SpreadChestCraftingTest` (warmed by its `@BeforeAll`):

- `shiftClickFor2304PlanksFrom128SpreadChestsFinishesInTwoTicksWithFewReads`
- `shiftClickFor224ChestsFrom1792PlanksSpread14PerChestFinishesInTwoTicks`
- `heavyNetworkDoesNotPauseShiftClicksAt128Or512Chests`
- `slowClicksAt128And512ChestsChangeEveryTickEvenOnAHeavyNetwork`

`CraftingClickTickTest.slowClickProgressesEveryTickWithTheResultSlotShowingWork` checks progress and
sync every tick but makes no wall-clock assertion. These tests are intentionally sensitive to a
busy machine: run them without concurrent Gradle builds; if they fail under load, rerun that class
alone. `SpreadChestConsumerTest` and `SpreadChestConservationTest` assert deterministic
read/refresh/count behavior and do not depend on wall-clock thresholds.

Not checked here: the game client/server and real modded containers were not launched; the test
JVM uses the in-memory `FakeStorageWorld` and fake adapters for drawers, digital chests, AE/subnet
storages and GregTech-style storages. Existing adapter and network tests are run in the usual
build to cover their slot rules.

## Outside changes, missing parts and the grid after a click (task 113)

### Reading the missing part

`NetworkView.isRefreshing()` says that a pass still has storages that were not read in the
current turn. Before a player click or an order gives up because an item is missing,
`NetworkView.readMissing()` finishes that pass:

- a network whose foreign slots fit in `CLICK_REFRESH_SLOT_BUDGET` (4,096 slots, so 128 chests of
  27 slots) finishes the whole missing part inside the click;
- a larger network advances one bounded turn (256 slots and 2 ms) per call, so the click or
  order stays open and goes on in every following tick without a pause until the pass is done;
- only after that pass is complete may the click or order end on "nothing left".

The shift-craft session refills empty pattern slots from the freshly read stock and continues
crafting. `CraftExecutor`, the terminal item click, `OrderServer` and `RequesterOrders` all use the
same rule; `OrderServer` and `RequesterOrders` park orders that wait for a large pass and advance
them in `tickServer()`.

Measured on a busy machine (deterministic read counts; the millisecond value is noisy):
finishing the missing part of 128 chests after six partial turns read the remaining 1,920 slots
with 3,411 `getStackInSlot` calls in 2.9 ms.

### How long an outside change takes to be noticed

An open terminal advances one bounded refresh turn per game tick (`ContainerTerminal` calls
`NetworkView.advanceRefresh(tick)`; all windows of a network share one turn). The tick counts are
from `SpreadChestRefreshTest` with one bounded turn per `list()` call:

| Chests | Slots | Ticks to notice | Full-pass `getStackInSlot` reads | Time for all turns |
| --- | --- | --- | --- | --- |
| 128 | 3,456 | 14 (0.7 s) | 6,376 | 9.3 ms |
| 512 | 13,824 | 54 (2.7 s) | 14,848 | 25.0 ms |
| 2,000 | 54,000 | 212 (10.6 s) | 58,238 | 167.9 ms |

The 512 and 2,000 fixtures use one kind per chest plus the extra slot, so the read counts are
smaller than the 128 fixture; each logical slot costs one read when empty and two when occupied.
The 2,000-chest test uses a straight cable chain because 2,000 chests with branches would exceed
the scanner's 4,096-node limit.

Compare with commit `7e44ba97`: its `list()` walked every connector live on each 10-tick terminal
poll, so an outside change was seen on the next poll (at most 10 ticks at any size) but made
6,144 / 14,848 / 58,000 slot reads in that one tick. The bounded pass spreads the same work over
14 / 54 / 212 ticks; every tick stays within the 256-slot refresh budget, and WorkLoad stretches
turns further when a network is expensive. At 128 chests the player sees a hand-placed item in
the open terminal in 11-14 ticks (measured `SpreadChestTerminalRefreshTest`), under a second.

### The grid after a shift click

- A click that uses up everything leaves the grid empty and keeps the remembered pattern.
- A click that stops in the middle (full inventory or partial stock) gets its emptied pattern slots
  filled again from the network; leftover ingredients of a group go back to the network first,
  then to an empty grid slot (matching pattern slots first), and only then to the player
  inventory and homeless drops.
- With a full inventory no craft happens and the grid and pattern stay untouched.
- With a network that refuses inserts, returned group ingredients stay in the grid while it has
  room and never go into the player inventory.
- `ShiftCraftSession`, `CraftingGridLogic.putIntoGrid` and `CraftingGridLogicTest` cover these
  four cases; `SpreadChestCraftingTest` checks the pattern survives a click that uses every
  plank.

### Conservation with changes between plan and take

`SpreadChestCraftingTest.outsideChangeBetweenGroupPlanAndTakeConservesEveryItem` changes a chest
after `Group.plan`'s simulated extract and before the real take: the group plans 225, really takes
1785, crafts 224, leaves one plank in the grid and seven at the outside actor; total planks stay
1,800 with no loss or duplication. The existing 2,000-seed `SpreadChestConservationTest` and the
random `CraftingBatchTest` runs (`thousandsOfRandomGridsEndLikeCraftingOneByOne`,
`toolsAndBucketsAndNbtResultsMatchOneByOne`) pass unchanged; the grouped and slow paths still end
exactly as crafting one by one.

## Left open

- Comparing 50,000 kinds after a change still walks over all of them, once for all windows. A list of changed kinds from
  `NetworkView` itself would remove that.
- Ordinary one-connector chests update touched slots in place, but keyed/shared storages, refused key access and
  foreign setters that behave unexpectedly still fall back to the budgeted refresh pass. The slow one-by-one path
  also still asks `InventoryBulkStorage` to verify its per-storage total after a slot extraction, which scans that
  chest's slots (measured in the slow rows above).
- Classes of other mods that extend a Forge recipe without a matching rule of their own are taken as what they extend.

## The network hears changes and reads in small turns (task 114)

> The adaptive silent-storage backoff, `SAFETY_ROUND_TICKS`/`noticeProven` split and one-shot idle
> numbers in this section were replaced by the bounded demand/idle rounds in **Bounded notice,
> discovery and reading (task 117)** at the end of this document. The measurements and tests below
> are kept as the task 114 record.

### Why `fdd7cb62` took 6.7 s

`7e44ba97` read all 128 chests (3,456 slots) in one `list()` call: 291 ms, and every tick repeated
that scan. `fdd7cb62` spread a pass over 256-slot turns, but **only the terminal's ten-tick list
poll started a turn**: `ContainerTerminal.detectAndSendChanges()` had no per-tick advance, so
`StockLog.look()` -> `NetworkView.list()` -> `refreshBudgeted()` read one 256-slot piece every
`POLL_INTERVAL_TICKS` = 10 ticks (0.5 s). 3,456 / 256 = 14 turns × 0.5 s = 7 s, matching the
measured 6,749 ms in 13–14 small list pieces. `WorkLoad.pause` multiplies that poll interval on a
network marked heavy, and `StockLog.pauseUntil` can hold the list comparison back too, so the heavy
brake can stretch it further. `a4afe9ab` added a per-tick `advanceRefresh`, but still read every
source in turns even when idle and still charged first discovery to one click/open turn.

### What changed

- **Notice.** `BlockStorageConnector` and `BlockCable` override Forge's
  `Block.onNeighborChange(IBlockAccess, x, y, z, tileX, tileY, tileZ)`. Forge's
  `TileEntity.markDirty()` calls `World.func_147453_f(x, y, z, block)`, which walks the six
  neighbours and calls `Block.onNeighborChange` on each; the connector host receives the changed
  tile's coordinates. The call only looks up the cached `NetworkView` by the connector host's
  site and marks the sources targeting `(tileX, tileY, tileZ)` dirty (`noticeSeq`), plus any
  sources sharing the same storage identity and the other half of a double chest when its chest
  type matches. No chunk exists check passes through `StorageWorld.isLoaded`; no slot is read. For
  double chests Forge's `InventoryLargeChest.markDirty()` calls `markDirty()` on both halves, and a
  connector beside either half receives its neighbour notification; a notice at either half also
  finds a connector targeting the other half when both halves are loaded.
  `NetworkCache.tickServer()` (called from `SccPort.onServerTick`) and the open terminal share
  `NetworkView.advanceRefresh(tick)`; a notice therefore reaches the snapshot on the next tick,
  and a click, order or list flushes pending notices before deciding. Repeated notices for the
  same source in one tick cost one map lookup and one flag bump.
- **Storages that do not announce.** Checked in the pack's jars and the adapters: Storage Drawers
  drawers/controllers (`DrawerCompat`/`DrawerBulkStorage`; its `markDirty` calls
  `group.markDirtyIfNeeded()`, not the tile's world notification), GregTech digital and super
  chests (`GregTechCompat` -> `SingleItemBulkStorage`, and `MTEDigitalChestBase`/`MTEQuantumChest`),
  JABBA barrels / deep storage units (`DeepStorageCompat` -> `SingleItemBulkStorage`; JABBA's own
  `TileEntityBarrel.markDirty` does call `super.markDirty`, but changes through the barrel storage
  API are not guaranteed to), Applied Energistics chests/drives (`appeng.*`; inventory changes
  notify the AE network, not `TileEntity.markDirty`), GregTech buses and machine slots
  (`MetaTileEntity` inventory methods do not call `World.func_147453_f`), non-`TileEntity`
  inventories, and tile entities that override `markDirty` without calling `super`. These are
  classified as unannounced and read in adaptive turns: `nextDueTick` starts at 20 ticks, a
  content change resets it to 10 ticks (window open) / 40 ticks (no window), and repeated
  unchanged turns double the interval up to `SAFETY_ROUND_TICKS = 1200`; opening a terminal wakes
  unannounced sources to the 10-tick window poll. A source that ever gives a notice becomes
  `noticeProven` and joins ordinary chests at only the 1200-tick safety round.
- **First discovery.** The first call now starts an incremental discovery shared by the whole
  cached view: connector metadata is resolved lazily, one source at a time, and slots are read
  with `DISCOVERY_SLOT_BUDGET = 1024` logical slots and a 1.2 ms deadline per tick. Sources are
  sorted by distance to the nearest open window/consumer (`NetworkView.focus`, registered by
  `NetworkCache.view` and `ContainerTerminal`), falling back to the scan origin; sources nearest
  to a player window are read first. Progress is exposed as `isDiscovering()`, `discoveryPercent()`
  and done/total connectors; `ContainerTerminal` sends `TerminalReadingMessage` and the client
  draws `gui.scc_unofficial.terminal.reading` ("Reading network... %s%%" / "Lendo a rede... %s%%")
  instead of a partial list. A notice arriving during discovery is queued and processed after it.
  `OrderServer`, `RequesterOrders`, `CraftExecutor`, `TileEntityCalculationCrafter` and
  `MonitorServer` wait for discovery before deciding or showing a count; clicks/orders that fit
  `CLICK_REFRESH_SLOT_BUDGET` finish it inside the call. The terminal, monitors, orders,
  requesters, crafters, controllers and open windows share one `NetworkView` (same snapshot,
  same pass, same tick turn), and a second consumer in the same tick cannot start another turn.
- **Cheaper reads.** `Source.readSlot()` reads an ordinary `InventoryBulkStorage` slot with one
  `getStackInSlot` call (`readForSnapshot`) instead of `getCount` + `getPrototype`; the seen-set
  is pre-sized once for a discovery/pass, released when a source completes, and target/identity
  indexes store a single source directly (lists only for duplicates).

### Measurements

Fixture: `SpreadChestFixture.logsAndKindsToPlanks(n, n)` / `closedLogsToKinds` with 27 slots per
chest, counted `CountingChest` slot reads. Counts are deterministic; times are from the test JVM
on a machine also running other Gradle builds (vary with load; timing tests are named below).

| Case | 128 chests | 512 chests | 2,000 chests |
| --- | --- | --- | --- |
| Idle, 100 ticks (`advanceRefresh` + `list`), reads | 0 (0.019 ms/tick) | 0 (0.039 ms/tick) | 0 (0.237 ms/tick) |
| One chest changed, next tick | 27 reads, 0.353 ms | 27 reads, 0.323 ms | 27 reads, 0.849 ms |
| All chests changed in one tick | 2 ticks, 3,456 reads, max 1.458 ms | 7 ticks, 13,824 reads, max 1.196 ms | 27 ticks, 54,000 reads, max 1.495 ms |
| Pipe changing one chest every tick (20 ticks) | max 27 reads/tick, max 0.189 ms | max 27 reads/tick, max 0.254 ms | max 27 reads/tick, max 0.770 ms |
| First discovery | 4 ticks, 3,456 reads, max 0.839 ms | 14 ticks, 13,824 reads, max 1.870 ms | 54 ticks, 54,000 reads, max 1.407 ms |
| Open terminal shows an announced change | 1 tick | 1 tick | 1 tick |

Before: `7e44ba97` read all 128 chests in one tick, 291 ms; `fdd7cb62` took 6,749 ms in 13–14
pieces because each turn waited for the next 10-tick terminal poll. The 2,000-chest discovery
stays below 5 ms per tick (largest measured tick 1.4 ms; a loaded machine can show longer pauses).
All 128 changed chests are seen within 2 ticks (2 ticks); one changed chest reads only that
chest (27 slot calls); idle reads zero.

### Tests

- `NoticeNetworkTest`: next tick reads only the changed chest; double chest both halves; unloaded
  and removed chest; replaced inventory; two connectors on one chest count once; notice during our
  own insert is handled once and stops; missing vs present item; throwing foreign chest; one
  network seen from two positions; notices themselves read no slot.
- `SilentStorageScheduleTest`: silent storage turns/backoff, window wakeup, and once-notified
  source only at the 1200-tick safety round.
- `NetworkDiscoveryTest`: 128-chest incremental progress/finish, partial stock not final, idle
  zero reads, nearest window first, second consumer shares one turn, order executor refuses to
  decide with half a large stock (`scc.craft.msg.network_reading`).
- `NetworkNoticePerformanceTest`: the counted/ms table above and the named timing test
  `discoveryAt128512And2000ChestsStaysWithinASmallTickShare` (the 2000-chest limit is 5 ms).
- `SpreadChestTerminalRefreshTest`: announced change reaches an open terminal in at most two
  ticks at 128/512/2000 (`anAnnouncedChangeReachesTheOpenTerminalInTwoTicksAtAllSizes`), and
  first discovery sends `TerminalReadingMessage` with progress before any list.
- `TerminalMessageTest`: `TerminalReadingMessage` roundtrip and malformed-buffer rejection;
  `TerminalLangTest`/`TerminalLangExtraTest` check en_US and pt_BR keys and placeholders.
- Existing `SpreadChestConservationTest` (2,000 seeds, 12 steps each) and
  `SpreadChestFastPathTest` still pass; every take still calls the storage's own slot methods.

## Bounded notice, discovery and reading (task 117)

This task attacked the notice/discovery path of the 1.7.10 port. The old adaptive round could leave
a silent storage unseen for up to 1,200 ticks, let a viewed list or order wait on a pass that never
finished, drop notices during a rebuild, leave the terminal reading line up for ever, and miss a
live stack that moved to another slot without a notice. All six areas now have failing tests first,
repairs, and a new measurement and conservation run.

### 1. Bounded refresh rounds for announced and silent storages

`NetworkView` now has two bounded schedules instead of the old safety round and silent-storage
backoff:

- **Demand rounds** (`DEMAND_SLOT_BUDGET = 512` slots per tick, `DEMAND_HOLD_TICKS = 40`): started
  by an open terminal window (`windowOpened`) or a consumer (`keepFresh`). While demand is active,
  completed rounds chain immediately instead of resting. Demand lapses 40 ticks after the last
  consumer touch.
- **Idle rounds** (`IDLE_SLOT_BUDGET = 64` slots per tick, `IDLE_REST_TICKS = 20`): cheap rounds for
  a network with no open window or consumer, resting 20 ticks after a pass.
- Both schedules scan announced and silent storages alike, because in-place/no-`markDirty` changes
  are common in the pack; a notice only makes the next read earlier, it never proves a storage will
  always announce. The old `SAFETY_ROUND_TICKS`, `noticeProven` classification and exponential
  silent backoff are gone.
- A tick that processed notices skips background scanning, so notice-only work stays bounded.

`BoundedRefreshTest` pins the new contract: 128 announced storages are seen within 20 ticks with a
window open; a cheap idle round reaches all 128 within 120 ticks at most 64 reads per tick; and 128
silent storages unchanged for 1,000 ticks still show a hand change within 20 ticks once a window
is open. `SilentStorageScheduleTest`, `NetworkDiscoveryTest`, `NetworkNoticePerformanceTest` and
`NoticeNetworkTest` were updated from the old backoff contract.

### 2. Silent storages (drawers, digital/AE and in-place changes)

The scheduler treats every storage as potentially silent; keyed storages (drawers, digital chests,
AE/subnet storage) use their version/read path as before. `SpreadChestFixture` and the fake
drawer/digital/AE adapters still exercise adapter slot rules. The new
`NetworkNoticePerformanceTest.silentStoragesStayBoundedIdleAndReachAHandChangeWhileOpenAt128512And2000Chests`
uses 27-slot tiles whose `markDirty` does nothing and changes a slot directly, proving the bounds
at 128, 512 and 2,000 storages.

### 3. Waiting consumers always get a bounded way on

`NetworkView.readMissing()` now starts a pass for demand even if none is running, ignores
`passAgain` after a completed pass, and has `waitOrFresh()` / `missingTurnLimit()` /
`forceMissingNow()` as a bounded fallback after repeated unstable turns. `keepFresh` is wired into
the terminal windows, `OrderServer` pending/request paths, `RequesterOrders` pending/request/complete,
`TileEntityRequester`, `TileEntityCalculationCrafter`, `MonitorServer`, `TileEntityRedstoneEmitter`,
`StandingOrders` and `TileEntityCalculatorController`'s standing/compress path.

`RequesterOrders.tickPending` no longer loops for ever on a `Throwable`; it abandons pending with
backoff and has a `MAX_PENDING_TICKS = 1200` cap. `OrderServer.PendingOrder` gets an attempt cap and
`failPendingOrder`. `ShiftCraftSession.recover` calls `readMissing()` directly;
`MonitorServer` calls `keepFresh` + `readMissing()` while discovering.

`MonitorWayOnTest` proves a monitor at 128 chests advances discovery itself. `NetworkWayOnTest`
covers connectors toggled every tick, chunks unloaded/loaded every tick, 10,002 connectors
completing discovery in under 1,000 turns, throwing storage, and joined networks. Existing
`SpreadChestConsumerTest`, `RequesterTest` and `SpreadChestFastPathTest` still pass.

### 4. Notices arriving during a view rebuild are kept

`NetworkView.buildSnapshot()` acknowledges notices before `readAll()` instead of clearing them
after reading, so a notice raised by a slot read during the build stays pending for the next turn.
`restructure()` clears old source/index/pending state first, rebuilds indexes before `readAll()`,
and leaves notices arriving during the rebuild pending. `readAll()` resets `passIndex = 0`.
`FakeStorageWorld` became subclassable for these tests.

`NoticeEdgeTest` (7 tests) covers: a notice during snapshot build; during restructure; other
dimension/same coordinates isolation; a thrown-away cached view held by a terminal; a chunk just
unloading clearing without reading; 10,240 notices in one tick staying bounded and all being seen;
and a notice during our own throwing insert conserving all 10 items.

### 5. The terminal reading line always ends and does not block the list

- `NetworkView.discoveryOverdue(waitedTicks)` uses the remaining discovery slots and
  `DISCOVERY_SLOT_BUDGET` to allow `min(600, max(20, turns + 10))` ticks for a reading view.
- `ContainerTerminal` sends `TerminalReadingMessage` progress with a heartbeat at most every 10
  ticks, sends an explicit `reading = false` on natural completion, on overdue/changing views, and
  on `onContainerClosed`. If a view keeps changing and never finishes, the reading line is given up
  after the bounded overdue limit while discovery still continues in the background; a stable view
  lists normally. Terminals with no storages or an empty network finish without a stuck line.
- On the client, `TerminalReadingState` (plain, headless-testable) ends reading on the explicit done
  message, the first list chunk, a delta, closing the window, and a 40-tick silence timeout; the
  timeout also requests a resync. `GuiTerminal` keeps an already received list synced and usable
  while the reading line stands: hovering, scrolling, searching and clicking are not blocked by
  `reading`. `requestResync()` tolerates a missing network in unit tests.
- `TerminalReadingClientTest` covers done/list/delta/close, the lost-message timeout/resync signal,
  and `listUsable` staying true while reading. `SpreadChestTerminalRefreshTest` now asserts the
  explicit done message, closing while reading, no reading line without storages, empty-network
  done-before-list, network broken while reading, and a view replaced every tick ending the line
  and not restarting it while the view keeps changing.

### 6. Conservation under mixed storages, in-place changes, chunks and orders

`MixedStorageConservationTest.fiveThousandSeedsOfMixedStoragesAndChangesConserveEveryItem` runs
**5,000 seeds × 30 steps** with four storages: two telling `CountingChest`s and two silent
`markDirty`-no-op tiles. It mixes in-place `stackSize` changes/array writes without notices,
slot changes, fills/empties, chunk unloads and loads, broken and placed (new tile) storages, open
and closed terminal windows, takes, puts, simulations, counts, orders (via `CraftExecutor` with
`keepFresh`, including rollback/homeless accounting) and periodic/final listings. Every step
asserts total conservation (storages + external pool + caller-held items), exact live changes for
take/put, that every successful take read the live storage (slot read counter increased), that
simulate changes nothing, and that waiting settles to the visible stock without promising items
for ever.

The first run found a real fast-path bug (seed 10): when an in-place move changed which slot held
a kind without changing its total, `Source.slotsFor` pointed at the stale slot, `extract` read the
live slot, saw nothing, reconciled the source, and stopped without retrying the new slot. The
visible 20 items were left behind. `NetworkView.extract` now retries after reconciliation/mismatch
(bounded to one retry per source) and also reconciles when a remembered slot yields less than the
snapshot expected. `SpreadChestFastPathTest.movedSlotWithoutNoticeIsFoundByTheSameTake` pins the
case. Existing `SpreadChestConservationTest` (2,000 seeds × 12 steps) and all 9
`SpreadChestFastPathTest` tests pass.

### Measurements after the repairs

Fixture: `SpreadChestFixture.logsAndKindsToPlanks(n, n)` with 27 slots per chest and counting
`CountingChest`s; silent rows use 27-slot no-op `markDirty` tiles. Counts are deterministic; times
are from the loaded test JVM and vary with concurrent Gradle builds. A reported slowness was not
re-run; the tests above already assert the counted bounds.

| Case | 128 chests | 512 chests | 2,000 chests |
| --- | --- | --- | --- |
| Demand idle, 100 ticks (window open) | 48,000 reads, 1.256 ms/tick | 51,200 reads, 0.418 ms/tick | 50,885 reads, 0.450 ms/tick |
| Silent idle, 100 ticks (no window, cheap rounds) | 5,184 reads, 0.412 ms/tick | 6,400 reads, 1.191 ms/tick | 6,400 reads, 1.981 ms/tick |
| One announced chest changed, next tick | 27 reads, 1.207 ms | 27 reads, 0.499 ms | 27 reads, 0.971 ms |
| Pipe changing one chest every tick | max 27 reads/tick, 1.250 ms/tick | max 27 reads/tick, 0.504 ms/tick | max 27 reads/tick, 0.752 ms/tick |
| All announced chests changed in one tick | 2 ticks, 3,456 reads, max 3.626 ms | 7 ticks, 13,824 reads, max 1.899 ms | 27 ticks, 54,000 reads, max 11.613 ms |
| Silent hand change with window open | 7 ticks, 3,456 reads | 27 ticks, 13,824 reads | 106 ticks, 54,000 reads |
| First discovery (shared, incremental) | 4 ticks, 3,456 reads, max 9.233 ms (cold) | 14 ticks, 13,824 reads, max 2.912 ms | 57 ticks, 54,000 reads, max 2.460 ms |

Scaled bounds (deterministic from the budgets):

- Demand: 512 slots/tick. 128 chests (3,456 slots) needs 7 scanning ticks, measured 7
  (0.35 s, under the 1 s/20 tick goal); 512 chests needs 27 ticks (1.35 s); 2,000 needs 106 ticks
  (5.3 s). While a window/consumer is active rounds chain immediately; the TTL is 40 ticks.
- Idle (no window/consumer): 64 slots/tick plus 20 ticks rest. 128 chests needs 54 + 20 = 74 ticks
  (3.7 s); 512 needs 216 + 20 = 236 ticks (11.8 s); 2,000 needs 844 + 20 = 864 ticks (43.2 s).
  The measured 100-tick silent idle reads stay at or below `100 * 64 = 6,400`.
- Announced changes reach the open list on the next tick after a notice (27 reads for one chest);
  all 128 announced chests are seen in 2 ticks.
- Discovery: 1024 slots/tick; 4 / 14 / 57 ticks and one read per slot. The named timing test
  `NetworkNoticePerformanceTest.discoveryAt128512And2000ChestsStaysWithinASmallTickShare` checks
  the 2,000-chest tick stays under 5 ms; under concurrent builds rerun it alone.
- `NetworkNoticePerformanceTest` also asserts demand idle reads <= `100 * 512`, silent idle reads
  <= `100 * 64`, one-change reads <= 27, pipe max reads <= 27, all 128 changed in <= 2 ticks.
  `BoundedRefreshTest` asserts the 120-tick/64-read idle completion and 20-tick open-window case.

Not checked here: the game client, a dedicated server and real modded containers were not
launched. All network/storage tests use `FakeStorageWorld`, counting chests, silent tiles and fake
drawer/digital/AE adapters; the terminal reading state is unit-tested headlessly (the full
`GuiTerminal` rendering and mouse/keyboard interaction cannot load LWJGL in the test JVM), while
server reading protocol and list usability branches are covered statically/unit tests. Timings are
load-sensitive and were taken while other Gradle builds ran; the deterministic read/refresh/tick
bounds and conservation checks are the primary evidence.

## Running orders and the 20-chest order (task 135)

The task started from a player report that one order of 20 chests from logs is much slower than the
original, and asked for the two numbers in writing. The work below uses one **Basic Calculation
Crafter** (`SccTier.BASIC`: `ticksPerOperation = 40`, `parallelJobs = 1`).

### The recipe and both numbers

20 chests need 160 planks; 40 log crafts (1 log -> 4 planks) plus 20 chest crafts (8 planks -> 1
chest) are **60 crafts** in two dependent steps.

- **Original 1.7.3**: `CalculationCrafterBlockEntity.startJob` sets `pace = 1.0` when the first
  job arrives. Every server tick `serverTick` does
  `pace = min(pace + jobSpeed / 40, 64)` and runs `capacity * (int) pace` crafts. With no
  accelerator `jobSpeed = 1`, so one craft happens on tick 1 and the next every 40 ticks. In Java
  double arithmetic 40 additions of `1.0 / 40` reach `1.0` on the 40th tick, so craft number 60
  is on tick **2360** (**118.0 s** at 20 ticks/s); arithmetic without that last-bit rounding would
  say 2361. `CraftJob` tells the crafter only the number of runs; the same pace is used for every
  table step.
- **Port**: `TileEntityCalculationCrafter.tickJobs` uses the same
  `pace += 1.0 / speed()` rule, the same `pace = 1.0` on an empty crafter and the same
  `capacity * rounds` budget. `CrafterJob` sums the 40 + 20 runs and advances one run per
  pace unit. The counted test
  `CrafterSpeedTest.twentyChestsOnOneBasicCrafterTakeTheOriginal2360Ticks` starts the exact
  two-step plan in `TileEntityCalculationCrafter(SccTier.BASIC)` and observes **2360 ticks**,
  the same double-rounded number as the original.

For a healthy order the two numbers match after the waits below are repaired.

### Why ours could wait longer

Two waits in the port were not in the original and were removed:

1. `CrafterJob.RETRY_TICKS` was 20. When a finished set of crafts could not be delivered
   (output full or ingredient missing), `tickJobs` counted down 20 idle ticks before trying again.
   The original calls `craftOnce` for the job on every tick while it is busy and retries on the next
   tick with no pause. `RETRY_TICKS` is now **0** (the retry loop still exists for compatibility,
   but no longer delays); `CrafterSpeedTest.failedCraftRetriesOnTheNextTickLikeTheOriginal` proves a
   full output retries immediately after room returns.
2. `TileEntityCalculationCrafter.tickJobs` returned without advancing `pace` while a live
   `NetworkView` was still in its incremental discovery pass. The original looks at the crafter's
   network on every tick and has no discovery gate. The port now only calls `keepFresh` and starts
   the pace immediately; the executor still rolls back and retries if the stock is incomplete when
   the job tries to finish, so no item can be lost or doubled.

### Parallel steps and tier speeds in the comparison

`SccTier` in both trees is identical:

| Tier | Speed (ticks/run) | Parallel jobs (crafter slots) |
| --- | ---: | ---: |
| Basic | 40 | 1 |
| Red Dwarf | 20 | 2 |
| Yellow Star | 10 | 4 |
| Blue Giant | 5 | 8 |
| Neutron Star | 2 | 16 |
| Singularity | 1 | 64 |

The original `CraftJob.branchLimit(NetworkView)` is `min(32, parallelSteps + 2 * accelerators)`
with `parallelSteps` default **8**; `branchCandidate` may start independent steps as separate
`CraftJob` branches when they do not need an earlier pending output. The 20-chest plan is a
dependency chain (chests need the planks), so no branch can run in parallel and the 60 crafts
remain sequential. The merged main line now also provides `JobAccelerators`: `TileEntityCalculationCrafter.tickJobs`
multiplies the pace by `JobAccelerators.jobSpeed(view)` (1.0 to 3.0 with eight accelerators) and
`ProcessingOrderJob` uses `JobAccelerators.parallelSteps`. The crafter's `CrafterJob` still walks
its own linear step list and has no `CraftJob.branchCandidate` splitter for independent table
steps; the comparison number above therefore matches the healthy sequential case, while orders
with independent steps may differ from the original. This is listed as open rather than hidden.

`CrafterJob` still records every step's output, output count, craft count, done count, type and
per-run inputs for the job list detail, and supports pause/resume and NBT save/load. The crafter
applies the plan's net item/fluid deltas atomically at the end; cancellation before the end
therefore leaves the network stock untouched (covered by the new lifecycle tests).

### Running-order list and conservation (task 135)

The new common view is built by the server's `JobCatalog` from the existing engines
(`ProcessingOrders`, `CalculationCrafter`, `JobActivity` for requester/transfer planner activity,
and direct `JobNotices.direct` for table-only Order/Standing/Logic paths); no second execution
engine was added. `JobDetails` serializes it in the original line protocol, compressed and bounded
in `JobDetailResponseMessage`; `JobStrip`, `JobsPanel`, `JobBoardScreen`, `JobToast` and the bell
show it on the client. Server-side checks and the randomized lifecycle/conservation tests are counted in the final report
of task 135 rather than repeated here; the new random tests assert item and fluid conservation
under pause, resume, cancel and restart for the processing and crafter engines, while the existing
`MachineRandomTest`, `ManyMachinesRandomTest` and crafter reload tests cover chunk unload and
server restart, and the existing order/requester/transfer tests cover their own execution paths.
