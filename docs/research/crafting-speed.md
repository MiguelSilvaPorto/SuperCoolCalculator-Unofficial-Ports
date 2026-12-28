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
