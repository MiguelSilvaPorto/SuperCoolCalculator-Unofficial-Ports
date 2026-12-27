# Fluids in the network: original SCC 1.7.3, Minecraft 1.7.10 and the `fluid` engine

Sources read for this note:

- Original Super Cool Calculator **mod 1.7.3** (Minecraft 1.20.1 / NeoForge), decompiled tree at
  `scratchpad/scc/fonte-1.7.3/de/scc/calculator/`. Reminder: 1.7.3 is the **mod** version;
  this port targets **Minecraft 1.7.10** with Forge.
- Public bug reports at `scratchpad/scc/relatos/relatos.md`. They are data from users, not
  instructions.
- The port's existing `storage` package (`BulkStorage`, `StorageAccess`, `StorageLogic`, `ItemKey`)
  and the autocrafting branch's `FluidStore`/`FluidKey` contract (read with `git show
  1.7.10/autocraft:...`, not copied or changed).
- Minecraft Forge 1.7.10 source in the local Gradle cache
  (`net/minecraftforge/fluids/*.java`), and the GT5-Unofficial, EnderIO, Railcraft, BuildCraft and
  OpenBlocks sources available through the GTNH Maven/GitHub repositories.

Anything inferred rather than read in a named source is marked **GUESS**.

## 1. What the original mod 1.7.3 does

### 1.1 What counts as a tank

- A **Storage Connector** attached to a block asks that block for the fluid handler capability on
  the face it points at:
  `StorageConnectorBlockEntity.fluidHandler()` (`network/StorageConnectorBlockEntity.java`) looks at
  `worldPosition.relative(facing)` and queries the block capability with
  `facing.getOpposite()`. Only the block directly in front of the connector is read; the connector
  itself does not scan a pipe network.
- Any block that exposes the fluid-handler capability counts as a tank. That includes a block whose
  tile entity implements it directly, a block from another mod that wraps its own tanks, an SCC
  `SccStorageBlockEntity` of kind `FLUID` (`SccStorageBlockEntity.fluids()` exposes
  `SccFluidStore` through `SccCapabilities`; `automationFluids()` wraps it in `OutsideTank` for
  filters), the AE2/RS fluid views bridged by `Ae2Hooks.meFluids`/`RsHooks.fluids`, and the
  `InterfaceBlockEntity.Fluids` side of an interface (see sub-networks below).
- Synthetic single-fluid views also implement the same handler interface:
  `FluidBuckets.NetworkSource` (drains a selected fluid from the network into a container) and
  `FluidBuckets.NetworkTank` (fills a container's fluid into the network), both private records in
  `network/FluidBuckets.java`, and `StorageMonitorBlockEntity.Tank` (fills/drains one watched fluid
  in the monitor, `network/StorageMonitorBlockEntity.java`). They are not storage blocks; they are
  adapters used by the terminal/monitor.
- A handler is touched as a whole. `getTanks()`/`getFluidInTank()` describe its internal tanks and
  `StorageConnectorBlockEntity.collectFluids`/`countFluid`/`drainFluid` sum them per fluid. One
  connector can therefore see several internal tanks of a machine (for example its input and output
  tanks) as one storage entry.
- Read and write are separate permissions: `StorageConnectorBlockEntity.Flow` has `BOTH`, `IMPORT`
  (reads only) and `EXPORT` (writes only), with `Flow.reads()` used by `collectFluids`, `countFluid`
  and `drainFluid`, and `Flow.writes()` used by `fillFluid` and `prefersFluid`.
- A connector can be locked to one fluid (`lockedFluid`), can have a filter (`ItemFilter`), a
  priority and an extraction priority, and optional void-overflow mode. Those are covered in the
  next sections.

### 1.2 Amounts and units

- Fluid amounts in the game API are integers in millibuckets (mB): `FluidStack.amount` is an
  `int`, a bucket is 1000 mB (`network/FluidBuckets.java#BUCKET`), and
  `SccFluidStore.getTankCapacity`/`perTankCapacity` are ints.
- Network totals and terminal/planner counts are `long`: `NetworkView.fluidContents()` is
  `Map<Fluid, Long>`, `countFluid`, `drainFluid` argument/return and `SccFluidStore.amountOf` use
  `long`; individual `FluidStack`s are clamped to `Integer.MAX_VALUE` when exposed through a
  handler (`FluidBuckets.NetworkTank`, `StorageMonitorBlockEntity.Tank`,
  `InterfaceBlockEntity.Fluids`, `SubnetPort.Fluids`).
- `SccFluidStore` stores a list of `FluidStack`s (`content`), one per fluid kind, up to `tanks`
  entries, each up to `perTank` mB. A negative `tanks` or `perTank` means unlimited
  (`SccFluidStore.unlimited`); `perTank` is `Integer.MAX_VALUE` when negative.
- Important limitation: the original network map is keyed by **`Fluid` only**, not by a fluid +
  NBT key. `StorageConnectorBlockEntity.collectFluids`, `countFluid`, `drainFluid` and
  `StorageConnectorBlockEntity.allows` compare `Fluid` identity and drop the `FluidStack.tag`;
  `NetworkView.fluidContents`, `countFluid`, `drainFluid`, `insertFluid` likewise use `Map<Fluid,
  Long>`/`Fluid`. `SccFluidStore` itself *does* use `FluidStack.isSameFluidSameComponents` when
  merging/finding content, so two NBT variants can exist inside one SCC tank but the network view
  merges them under one fluid and counts/drains both. **The port's engine fixes this**: its key is
  fluid + NBT (`FluidKey`).
- `StorageConnectorBlockEntity.firstFluid` returns the first non-empty tank's `Fluid`, again
  without NBT.

### 1.3 Locking to one fluid

- Each connector has a nullable `lockedFluid` (`StorageConnectorBlockEntity.lockedFluid`), saved as
  the registry name in NBT (`saveAdditional` key `lockFluid`, `loadAdditional` resolves it back;
  an unknown fluid loads as no lock).
- `StorageConnectorBlockEntity.allows(Fluid)` is `lockedFluid == null || lockedFluid == fluid`. It
  gates `collectFluids`, `countFluid`, `drainFluid` and `fillFluid`; other fluids in the same block
  become invisible to the network while the lock is set.
- The connector UI sets the lock in `StorageConnectorMenu.clickMenuButton`:
  button `0` calls `lockToCurrent()` (locks to `firstFluid()`, tells the player `connector.empty`
  when there is none); button `1` clears the lock; button `2` locks to the fluid contained in the
  carried item (`FluidUtil.getFluidContained`, message `connector.nobucket` when empty); fluid
  buttons with ids >= 10000000 set the fluid by registry id (converting a flowing fluid to its
  source). `StorageConnectorScreen` renders the current and locked fluid names and colours the
  locked line grey/green.
- `setLockedFluid(null)` stores `null`; `Fluids.EMPTY` is normalised to `null`.

### 1.4 Order and priorities

- Each connector has a `priority` in `[-999, 999]` (`setPriority`), and an optional separate
  `extractPriority` (`setExtractPriority`, `clearExtractPriority`, `hasOwnExtractPriority`;
  `extractPriority()` falls back to `priority`).
- `NetworkView.add(StorageConnectorBlockEntity)` inserts the connector before the first storage
  with a lower priority, so `storages()` is sorted from highest priority to lowest while equal
  priorities keep their insertion order.
- Extraction (`NetworkView.takeOrder()`): if any connector set its own extraction priority,
  `ownTakeOrder` is true and the list is sorted by `extractPriority` descending; otherwise the
  normal priority order is used. `drainFluid(key, amount, simulate)` walks `takeOrder()` and stops
  when the request is met; `drainFrom` calls the handler with the `FluidStack` overload.
- Insertion (`NetworkView.insertFluid` -> `fluidInsertOrder`): the base order is `storages()`.
  Connectors whose filter prefers this fluid (`prefersFluid`, which requires `flow.writes()` and a
  filter entry for the fluid) are moved ahead inside their priority group; a connector that voids
  overflow of this fluid (`voidsFluidOverflowOf`) is moved to the end of its priority group so
  normal tanks fill first. `sortForInsert` implements that grouping; insertion is per handler and
  catches `Throwable` around each `fillFluid` (`NetworkView.insertFluid` logs
  `a tank refused a fluid with an error at ...` and continues with the next storage).
- Deduplication: `NetworkView.counted()` tries to count shared storages once by `storeKey`. For
  SCC storage blocks it records their `storeKey()` and skips duplicate identities; `NetworkView.once`
  is the implementation. Report #366 says a newer version still counted the same SCC storage
  twice when a connector faced an SCC block/another connector; the 1.7.3 code has the special case
  for `SccStorageBlockEntity` but **GUESS** it could still miss other shared views (for example two
  connectors on two blocks of one multiblock). The port engine dedupes by explicit identity at
  network-add time (see section 3).
- Handling failures: `NetworkView.insertFluid` catches per-connector exceptions; `drainFluid` and
  `countFluid` do **not** wrap each connector in `try/catch` in the 1.7.3 source. A throwing
  handler can therefore abort a drain/count in the original; the port puts the catch around every
  tank call on both directions.

### 1.5 Filters

- `ItemFilter` (`network/ItemFilter.java`) supports fluid entries encoded as `f:<registry id>`
  (`ItemFilter.fluidEntry`/`fluidOfEntry`), and treats an item that contains fluid as a fluid rule
  when its container resolves to a fluid (`fluidIn` using `FluidUtil.getFluidContained`).
- `ItemFilter.acceptsFluid(Fluid)` implements whitelist/blacklist over fluid rules: with no fluid
  rules it accepts everything; a matching deny rule returns the blacklist flag; otherwise the
  result is `blacklist != matchedNonDeny`. `prefersFluid(Fluid)` is true only for a non-blacklist
  filter with a non-deny matching fluid rule (used for insertion ordering).
- A connector can use its filter as a partition (`filterReads` / `setFilterReads`): entries not
  accepted are hidden from `getStackInSlot`/`iterable`? For fluids, `collectFluids` does not check
  the filter directly (it checks `allows` lock); filter acceptance is enforced in `fillFluid`
  (`filter.acceptsFluid`), in `voidsFluidOverflowOf`/`prefersFluid`, and by the `OutsideTank`
  wrapper for SCC fluid storage (`isFluidValid`, `fill`, `drain`). A connector with
  `filterReads` and a filter hides/disallows the non-matching entries for its outside view.
- `StorageConnectorScreen` draws fluid filter entries as fluid icons
  (`ItemFilter.fluidOfEntry` + `SccGui.fluidIcon`); report #166 (newer version) complains that
  dragging fluids from JEI into the whitelist and void overflow for fluids do not work.

### 1.6 Full tank and void overflow

- `StorageConnectorBlockEntity.fillFluid(FluidStack, simulate)` checks `flow.writes()`,
  `filter.acceptsFluid` and `allows`. It asks the handler to fill, and if the accepted amount is
  less than the offered amount it only reports the full amount if the connector either void-overflows
  this fluid (`voidsFluidOverflowOf`: `voidOverflow && prefersFluid(fluid)`, i.e. requires a
  whitelist filter with the fluid) or `kindTankFull` says the tank is a special voiding tank.
  `kindTankFull` returns false in the base connector class; SCC storage `OutsideTank.fill` uses the
  same rule and then calls `noteVoidedFluid` for the difference. Otherwise it returns the amount
  the tank really accepted.
- `scc.storage`'s `SccFluidStore.fill` fills existing matching stacks up to `capacity`, then opens
  new entries up to `maxTanks`; it returns the number of mB actually stored. `totalAmount` sums
  all entries; `usedTanks` is `content.size()`. Report #234 ("fluid storage actually have a type
  limit") says a newer SCC fluid storage stopped accepting a second full tank of the same fluid
  while another fluid worked; in 1.7.3 `SccFluidStore.fill` loops over all matching entries and
  adds new ones up to `maxTanks` (GUESS: the reported limit is a tier/config limit or a regression
  in the newer storage, not this 1.7.3 loop).
- `NetworkView.fillNow`/`sccFill` reports total used/capacity of SCC fluid storage blocks for the
  terminal's "full" percentage. In 1.7.3 an SCC fluid storage with negative/zero total capacity is
  flagged as unlimited (`var9 = true`, returning capacity 0).
- Report #166 (newer) says void overflow is not working for fluid storages; in 1.7.3 it requires a
  non-blacklist filter that explicitly lists the fluid (`voidsFluidOverflowOf`), and the connector
  menu warns `scc.msg.connector.void.needfilter` when void is enabled without a filter
  (`StorageConnectorMenu.clickMenuButton`, button 4).

### 1.7 Terminal display and clicks with buckets, cells and other containers

- The terminal builds `TerminalBlockEntity.fluidSnapshot`: a list of `Fluids(fluid, amount)` from
  `NetworkView.fluidContents()`, sorted by amount descending and then by registry key. It is only
  refreshed when the snapshot changes by more than 50 mB or the list/fluid changes
  (`TerminalBlockEntity.refreshSnapshot` around the `fluidSnapshot` comparison); the terminal
  additionally shows the SCC fluid-storage fill percentage (`fluidFill`, tooltip key
  `scc.gui.terminal.full.fluid`).
- `TerminalBlockEntity.Entry` is a single row type for items, fluid (`isFluid`, `fluid != null`),
  source and chemicals. `SccGui.fluidIcon` draws a 16x16 tinted still icon:
  `IClientFluidTypeExtensions.of(fluid).getStillTexture()/getTintColor()` (NeoForge) with a
  fallback colour and the amount via `shortNumber` (no bucket unit); the same helper is used in
  recipe and monitor screens. `SccGui.chemAmount` uses mB for <1000 and buckets on top, but fluid
  icons show `shortNumber(amount)`.
- Fluid row tooltip (`NetworkTerminalScreen`, around line 1921): fluid name, a tip line
  `scc.gui.terminal.fluid.tip`, "tank" line, and an order hint when `bucketKey(fluid) != null`.
- **Left click a fluid row** (`NetworkTerminalScreen.mouseClicked`, fluid branch) calls
  `sendFluid(fluid, hasShiftDown())`, which sends `TerminalItemPayload` with mode 4 (carry) or 5
  (to inventory). The server handler `FluidBuckets.fill(menu, player, terminal, fluidKey,
  toInventory)`:
  1. resolves the fluid by registry name (`FluidBuckets.parse`);
  2. needs a bucket item for the fluid (`FluidBuckets.filledBucket(fluid)` -> `fluid.getBucket()`
     in NeoForge; if none, message `scc.msg.fluid.nobucket`);
  3. requires at least 1000 mB in the network (`NetworkView.countFluid`) or tells
     `scc.msg.fluid.toolittle`;
  4. refuses when the player carries something and not `toInventory` (`handfull`);
  5. takes one empty bucket from storage with `NetworkView.extractFree(StackKey.of(Items.BUCKET),
     1, false)`; if none, sends `OrderHintPayload` for the empty bucket to the player and tells
     `noempty`;
  6. drains 1000 mB, and if the drain returns less, puts the drained fluid back and returns the
     empty bucket to the network/drop; otherwise puts the filled bucket on the cursor or in the
     inventory (`toInventory`, shift click).
- **Right click a fluid row** opens the order dialog for the fluid's bucket key
  (`orderKey(SubstanceItem.fluidKey(...))`) or directly the fluid order dialog
  (`orderFluid(fluid)`). The dialog sends `FluidOrderPayload(terminalPos, fluidId, amount)` where
  amount is buckets * 1000 capped at int. On the server `FluidOrderPayload.handle` checks reach and
  order permission, then calls `JustTransformationCalculatorBlockEntity.order(fluidId, amount)`
  (which only accepts fluids for `once`/keep targets and caps at `maxKeep`), answering `ordered`
  or `noroom`.
- **Clicking while carrying a container** (`NetworkTerminalScreen.mouseClicked`, carried branch):
  - with a fluid row under the mouse and `sendFillCarried(entry, button)` returning true when
    `FluidBuckets.canFill(carried, fluid)` (the item exposes `IFluidHandlerItem` and filling 1000 mB
    simulates > 0), it sends mode 7; `FluidBuckets.fillCarried` pumps from `NetworkSource` (which
    drains only that fluid) into the held item via `pump` up to 1000 mB (or `Integer.MAX_VALUE`
    when shift? `fillCarried` uses `var4 ? 1000 : Integer.MAX_VALUE` where `var4` is
    `amount == 1` from `TerminalItemPayload`: amount 1 means shift), returns the container and
    places it on the cursor/inventory or drops it;
  - left click with a carried container on the grid sends `ACTION_INSERT_CARRIED` (2000005) which
    tries to insert the carried item into the network; right click sends
    `drainAction(shift, control)`: 2000009 (drain carried by `FluidBuckets.empty`), 2000015 (drain
    at most 1000 mB), 2000016 (drain into storage without hand replacement? controlled by
    `hasShiftDown`/`hasControlDown`). `FluidBuckets.empty` uses the item's `IFluidHandlerItem`
    capability on a single copy, pumps from the item into `NetworkTank`, loops up to 512 times so
    buckets/containers empty in steps, returns/puts the output container on the cursor/inventory/
    network/drop; if nothing moved it tells `scc.msg.fluid.notank`.
  - So **vanilla buckets, GT cells, EnderIO/OpenBlocks/Railcraft tank items and any other item with
    the fluid item capability all go through the same `IFluidHandlerItem`/item-container code** in
    1.7.3; there is no hard-coded cell list. In 1.7.10 the equivalent split is
    `IFluidContainerItem` + `FluidContainerRegistry` (see section 2).
- `StorageMonitorBlockEntity` has the same pattern for one watched fluid: right-click with a filled
  container empties it into the network (`fluidUse`), `fillBucketFromStorage` fills a bucket from
  the network when used with an empty container, and its `Tank` view implements the handler for the
  watched fluid.
- **Crafting with fluid** in 1.7.3:
  - `calc/SccExtraRecipes.addContainers` scans every registered source fluid, checks that its
    bucket item has an `IFluidHandlerItem` that drains 1000 mB and refills back to the same filled
    item, and adds a `scc:fill_bucket/<fluid>` recipe taking the empty container and 1000 mB of
    fluid. `addFluidCrafts` then rewrites normal crafting recipes that consume filled containers
    (returning an empty container) into `scc:fluid_craft/<recipe>` recipes that take the fluid
    directly from the network. `withoutBuckets` merges duplicate fluid requirements, keeps `alts`,
    rejects recipes where a filled container option would not return an empty container, and
    handles a recipe whose fluid comes from a bucket recipe.
  - `CraftJob` checks required fluids against `NetworkView.countFluid`, drains them when executing
    a step (`tickDirect`), tracks `fluidCredit`/`fedFluid` for machine-fed fluids, returns/exchanges
    drained fluid on some failures, and `ProcessingCalculatorBlockEntity` feeds liquids into
    machine tanks directly rather than through buckets (`resultTank`, `pushFluids`, `fluidInMachine`,
    `MachineDrain`).
  - Report #81 and #363 ask for exactly this direct-fluid crafting; it exists in 1.7.3 but reports
    against newer versions say some fluids/tags/recipes are missed (see section 4).

### 1.8 Sub-networks and interfaces

- If a Storage Connector faces an `InterfaceBlockEntity` (and is not an SCC storage/creative
  connector, see `bridgesSubnets()`), `fluidHandler()` returns a `SubnetPort.Fluids` view instead
  of reading the interface tile's own capability. `SubnetPort.remote` asks the interface for its
  `network()` (guarded by `BridgeGuard` to avoid recursive bridge walks) and checks
  `InterfaceBlockEntity.mayTakeWhole(view)`; if the remote view is offline/empty or contains the
  calling connector site, it returns null.
- `SubnetPort.Fluids` exposes one handler tank per fluid present in the remote network plus one
  extra empty tank (`getTanks() = kinds.size() + 1` when the view is non-null, otherwise 0),
  reports each remote fluid amount clamped to int, and delegates `fill` to remote `insertFluid` and
  `drain` to remote `drainFluid`. It caches per game tick (`at`) and refreshes `kinds`/`amounts`
  from `remote.fluidContents()`. This means a subnet is represented as a virtual multi-tank block
  to a connector on the other side; a connector facing the interface can import/export all
  remote fluids it is allowed to see, and loops are prevented by `BridgeGuard`.
- `InterfaceBlockEntity.Fluids` on the exported side presents only the fluid kinds listed in its
  filter slots (`exportedFluids`, entries parsed by `ItemFilter.fluidOfEntry`), rejects
  `isFluidValid`? (`isFluidValid` returns true for non-empty stacks in 1.7.3; `drain` restricts to
  `exportedFluids.contains`), and delegates `fill` to its own `NetworkView.insertFluid`.
- Report #253 says a newer Storage Connector ignored Fortron fluid in Functional Storage drawers
  behind a controller: the 1.7.3 connector only queries the block capability in front of it (plus
  AE2/RS hooks), so a storage controller that does not expose a fluid handler on that face is not
  seen. **GUESS** the fix is an optional adapter/wrapper for drawers/controllers or documenting the
  missing capability; the port's connector plan must decide whether to add a drawer fluid adapter.
- Report #201 asks for a Transfer Calculator option to put collected fluid straight into the
  network instead of only filling buckets; 1.7.3's `TransferCalculatorBlockEntity` does have
  `moveFluids` (drain into the network and fill from it) and `unpackFluidContainer` (unpack filled
  containers from a machine into network fluid), but if the target machine exposes only item slots
  or no fluid handler, containers are used. Its `flowMode` (0 import, 1 export, 2 both) and
  `tankTarget` are cached; see also bug #214 below.

### 1.9 Known bugs and reports that matter

| Report | What is reported | What the 1.7.3 code shows | Status in this port |
|---|---|---|---|
| #214 | A machine's output tank stops being drained; title says "Fluid machines randomly stop outputting fluid". The task description summarises it as "a machine's output tank was taken for an input tank". | `MachineDrain.isFluidOutput` calls `FluidTankRole.of(handler, tank, fluid)` to decide whether a tank is an output (0), an input (1) or unsure (2). `MachineDrain` caches tank indices in `inputTanks`: once `isFluidOutput` returns false after seeing role 1, that `side*64+tank` index is added to `inputTanks` and later calls return false immediately without asking again. `FluidTankRole.of` bases its decision on a simulated `fill` and guesses by comparing returned amounts with the capacities of the other empty tanks; a tank can therefore be classified as input while it is an output, and the cache makes the mistake permanent for that machine's `MachineDrain` instance. `drained`/`fedFluids` caches add more state (`fedFluids`, `idleLongEnough`). **GUESS** the exact trigger in the report is a transient tank state (empty vs full / two tanks / void mode) that makes the heuristic pick input, then `inputTanks` never clears it; the source clearly allows a one-time wrong classification to stick. | Engine does not classify tanks as input/output at all; a Tank view is drained/filled by explicit caller request. Transfer/Processing Calculator plan must not cache a wrong role and must offer a way to re-evaluate a tank when its fluid changes (see plan). |
| #166 | Void overflow does not work with fluid storages, cannot drag fluids into filter. | 1.7.3 requires `voidOverflow` plus a non-blacklist filter that lists the fluid (`voidsFluidOverflowOf`/`prefersFluid`), and fluid filter entries are `f:...`; SCC storage `OutsideTank.fill` uses the same rule. | Engine supports filter/void as an explicit connector policy; no UI yet. |
| #234 | SCC fluid storage accepts only one full virtual tank of one fluid. | `SccFluidStore.fill` loops existing matching content, then opens new entries up to `maxTanks`; `tanks`/`perTank` come from the storage tier (`StorageTier`, `SccStorageBlockEntity.followLimits`). **GUESS** the report is a tier/config cap or a newer-version regression; the 1.7.3 loop itself allows multiple tanks up to `maxTanks`. | Engine uses long amounts and does not impose a per-fluid single-tank cap. |
| #253 | Fluid in Functional Storage Fluid Drawer behind a controller is ignored. | Connector only queries the facing block's fluid capability (+ AE2/RS); drawers/controllers are item storages unless wrapped. | Not yet integrated; plan lists optional drawer/controller fluid adapter or explicit limitation. |
| #201 | Transfer Calculator fills buckets instead of inserting fluid directly into network. | `TransferCalculatorBlockEntity.moveFluids`/`unpackFluidContainer` can move fluid directly when the target exposes a fluid handler; container unpack path handles filled containers in item slots. | Transfer plan keeps direct fluid import/export first; container conversion only when explicitly requested/needed. |
| #312 | Process Calculator simultaneously inserts and extracts water, emptying machine tank repeatedly. | `ProcessingCalculatorBlockEntity.pushFluids` and `MachineDrain` run independently; `MachineDrain.fedFluids` tries to skip recently fed fluids, but both directions can see the same tank in a tick. | Engine performs only the requested direction; Transfer/Processing plan must not drain a tank it just filled in the same cycle without a clear rule. |
| #194, #391 | Same-tag fluids/XP fluids are chosen wrongly. | 1.7.3 network keys fluids by `Fluid` only (drops NBT/components), but tag alternatives in recipes come from `SccRecipe.Fluid.alts`; `fluidFor` picks the alternative with most stock. | Engine keys fluids by fluid + NBT, so same fluid with different NBT is distinct; recipe tag equivalence is a planner concern (see plan). |
| #338, #363, #370 | Order preview misses fluids; direct fluid crafting; empty-out fluid storage. | 1.7.3 has `fluidSnapshot` in terminal/order data, direct `fluid_craft` recipes, and storage API; newer versions regressed some UI/recipe cases. | Terminal/Transfer plan includes fluid rows, icons, numeric input and fluid-only recipe payment through the engine; no empty-out button yet. |

## 2. Minecraft 1.7.10 / Forge and mod tanks

### 2.1 Forge 1.7.10 fluid API

Original SCC 1.7.3 is MIT-licensed (XxRonaldxX); this note and the port's engine follow the
behaviour described above and do not copy original source files.

All file references in this subsection are under
`net/minecraftforge/fluids/` in the Forge 1.7.10 source.

- `IFluidHandler` (`IFluidHandler.java`):
  - `int fill(ForgeDirection from, FluidStack resource, boolean doFill)`
  - `FluidStack drain(ForgeDirection from, FluidStack resource, boolean doDrain)`
  - `FluidStack drain(ForgeDirection from, int maxDrain, boolean doDrain)`
  - `boolean canFill(ForgeDirection from, Fluid fluid)`
  - `boolean canDrain(ForgeDirection from, Fluid fluid)`
  - `FluidTankInfo[] getTankInfo(ForgeDirection from)`
  The side is part of every call. Unlike NeoForge's capability handler, there is no `getTanks()`/`getFluidInTank()`/`fill(stack, action)`; a handler reports tanks only through `getTankInfo(from)`, whose array and contents may differ per side. A connector must query the side facing the connector (`facing.getOpposite()` when the connector points at the block).
- `FluidTankInfo` is `{ public final FluidStack fluid; public final int capacity; }` (no getters). `fluid` may be null for an empty tank; an empty restricted tank may return a `FluidStack` with amount 0. Capacity is an `int`.
- `FluidStack` stores `int amount` and a nullable `NBTTagCompound tag`. `isFluidEqual(other)` compares `getFluid() == other.getFluid()` and `tag` equality (null vs non-null matters; an empty `NBTTagCompound` is not equal to null); `equals` uses `isFluidEqual` and **ignores amount**; `isFluidStackIdentical` includes amount. `FluidStack(Fluid, int)` throws if the fluid is null or not registered in `FluidRegistry`; this is why plain unit tests cannot construct Forge `FluidStack`s through the normal constructor without bootstrap (the autocraft tests use a test helper for that reason). `FluidStack.loadFluidStackFromNBT`/`writeToNBT` preserve `tag`.
- `FluidTank` (`FluidTank.java`) is the reference `IFluidTank`: `fill` checks `fluid == null` or `fluid.isFluidEqual(resource)`, simulates with `doFill=false` without mutating, clamps to capacity; `drain` drops to null when amount reaches 0. `TileFluidHandler` (`TileFluidHandler.java`) is a one-tank `TileEntity` that ignores the side in `fill`/`drain`/`getTankInfo`, and `canFill`/`canDrain` return true.
- `Fluid` (`Fluid.java`) identity is the fluid object (`getName` registry name); `getColor`, `getStillIcon`, `getFlowingIcon`, `getTemperature`, `getRarity`, `isGaseous` are available for terminal icons/tooltips. Icons can be null.
- `FluidContainerRegistry` (`FluidContainerRegistry.java`) is the legacy item-container registry:
  - `BUCKET_VOLUME = 1000`, `EMPTY_BUCKET`, `EMPTY_BOTTLE`; static registration of water bucket, lava bucket and water bottle.
  - `registerFluidContainer(FluidStack stack, ItemStack filled, ItemStack empty)` stores `FluidContainerData`; `registerFluidContainer(Fluid, filled, empty)` assumes 1000 mB; the two-argument overload registers without an empty container (`nullEmpty = true`).
  - Lookup keys (`ContainerKey`) compare only item identity, item damage and the `Fluid` object (no NBT, no stack size): **the registry cannot distinguish two NBT fluids** and registers at most one filled item per (fluid, empty container). `fillFluidContainer(FluidStack fluid, ItemStack container)` returns a copy of the registered filled stack when `fluid.amount >= data.fluid.amount`; `drainFluidContainer(container)` returns the registered empty stack. With no real empty container the constructor substitutes `NULL_EMPTY_CONTAINER` (an empty bucket sentinel); callers must not treat that as a real output container unless filling it back round-trips (the autocraft branch's `FluidContainerInfo` does this check).
  - `getFluidForFilledItem` returns a copy of the registered `FluidStack`; `getContainerCapacity(FluidStack, ItemStack)` returns the registered amount; `isEmptyContainer`/`isFilledContainer`/`isContainer`/`isBucket` are the corresponding predicates.
- `IFluidContainerItem` (`IFluidContainerItem.java`): items can implement `FluidStack getFluid(ItemStack)`, `int getCapacity(ItemStack)`, `int fill(ItemStack, FluidStack, boolean)`, `FluidStack drain(ItemStack, int, boolean)`. The interface expects NBT on the stack; `ItemFluidContainer` (`ItemFluidContainer.java`) is the reference implementation. Unlike `FluidContainerRegistry`, it supports partial amounts and arbitrary NBT (via the item's own NBT). A fresh/empty container can return null or a zero-amount `FluidStack`; callers should treat amount <= 0 as empty while still respecting capacity/restrictions.
- Both mechanisms coexist in 1.7.10: buckets/bottles and GregTech cells use `FluidContainerRegistry`; EnderIO tank items, OpenBlocks tank items and Railcraft containers use `IFluidContainerItem` (some mods use both). Any port code must check `IFluidContainerItem` first when present and otherwise fall back to `FluidContainerRegistry`, and must not assume `getFluid()` null means "empty unrestricted" (restriction lies).

### 2.2 GregTech 5 Unofficial (GT5U)

- **Cells** (`gregtech.common.items.GTItemCell`): each cell is an `Item` with a fixed `Fluid` field, registered in its constructor with `FluidContainerRegistry.registerFluidContainer(fluid, new ItemStack(cell), ItemList.Cell_Empty.get(1))` – i.e. a fixed 1000 mB registry container, not an `IFluidContainerItem`. `GTItemCell.getFluid()` returns its fixed fluid; stack size matters: `GTUtility.convertCellToFluid(ItemStack)` multiplies the fluid amount by `itemStack.stackSize`; `GTUtility.getFluidForFilledItem(stack, true)`, `fillFluidContainer`, `getContainerForFilledItem`, `getContainerItem` and `isCellEmpty` handle cells and other GT containers (`GTUtility.java`). Cells stack, and the registry key ignores NBT, so a cell cannot carry per-item NBT fluid variants.
- **Basic tanks / hatches** (`gregtech.api.metatileentity.implementations.MTEBasicTank`): one `mFluid` field; `fill(FluidStack, boolean)` clamps to `getCapacity`, refuses a different fluid (`isFluidEqual`), respects `canTankBeFilled`/`isFluidInputAllowed`; `drain(int, boolean)` removes from the drainable stack and returns a copy; `getTankInfo(ForgeDirection)` returns one `FluidTankInfo` via `new FluidTankInfo(this)` (or two when `isDrainableStackSeparate()`: fillable and drainable). `MTEBasicTank` itself is an abstract meta tile; the `BaseMetaTileEntity` wrapper implements `IFluidHandler` and delegates only when `mTickTimer > 5`, the machine is input/output enabled, `mMetaTileEntity.isLiquidInput(side)`/`isLiquidOutput(side)` and the cover on that side `letsFluidIn`/`letsFluidOut` (`BaseMetaTileEntity.fill`, `drain`, `canFill`, `canDrain`, `getTankInfo`). `MTEBasicTank` exposes `canFill`/`canDrain` through `MetaTileEntity.canFill(side, fluid)` which is implemented as `fill(side, new FluidStack(fluid, 1), false) == 1` (a simulation-based check; `MetaTileEntity.java`), and `BaseMetaTileEntity` applies the same side/cover guards.
- **Digital / super / quantum tanks** (`MTEDigitalTankBase`, `MTESuperTank`, `MTEQuantumTank`): single meta-tile blocks with a configurable tier capacity (`getRealCapacity()` = `commonSizeCompute(mTier)`, e.g. 4,000,000 mB tier 1 up to `Integer.MAX_VALUE` at high tiers). They keep fluid in `mFluid` (basic tank) and have lock/void/output modes:
  - `isFluidInputAllowed` rejects a fluid different from `lockedFluid`; `setLockedFluid`/`lockFluid` implement locking (NBT `lockedFluidName`, `mLockFluid`); `onEmptyingContainerWhenEmpty` locks to the fluid when empty;
  - `fill` returns `aFluid.amount` (instead of the real stored amount) when `mVoidFluidPart` or `mVoidFluidFull` is enabled, and `getCapacity()` returns `Integer.MAX_VALUE` in those void modes; `getInfo`/`getTankInfo` report `getCapacity()`, so a void tank reports far more capacity than it stores. `getRealCapacity`/`getRealTankInfo` exist for callers that need the real capacity.
  - `onPostTick` auto-outputs up to `autoOutputLimit(tier)` when `mOutputFluid` is on, simulating a drain into the facing tank's `fill(..., false)` and then doing the real fill/drain; `mAllowInputFromOutputSide` controls input from the output face.
  - `MTEHatchOutput` (`MTEBasicTank`, `IFluidStore`, `IFluidLockableMui2`) has its own `lockedFluid`, filter (`canStoreFluid`, `isFiltered`), `storePartial` (fill with `!simulate` then subtracts the accepted amount from the input stack), and capacity `8000 << tier`; `MTEHatchInput` is the input hatch with a recipe-map filter and `capacityPerTank`. Both are still single meta-tile `IFluidHandler`s; the multiblock controller is not a fluid handler itself.
- **Multiblocks**: GT5U multiblock machines hold fluids in hatches; the controller does not expose the machine's fluid tanks as one `IFluidHandler`; a connector must touch a hatch (`MTEHatchInput`/`MTEHatchOutput`), and a hatch's usable side is filtered by `BaseMetaTileEntity`/covers (`isLiquidInput`/`isLiquidOutput`). `GTFluidTank` (`gregtech/api/fluid/GTFluidTank.java`) is a long-capacity internal tank with `mVoidExcess`; its `fill(FluidStack, boolean)` returns `aFluid.amount` when `mVoidExcess` even if only part was stored, and its `drain(int, boolean)` respects the flag. **It lies in simulation/void modes**: `MTEBasicTank.drain` at the end unconditionally does `if (getDrainableStack().amount <= 0 && isFluidChangingAllowed()) setDrainableStack(null)` even when `doDrain == false` (so a simulated drain can mutate a zero-amount stack), and `MTEBasicTank.fill`/`MTEDigitalTankBase.fill`/`GTFluidTank.fill` report the full input in void modes while storing less. `MetaTileEntity.canFill` also asks `fill(..., false) == 1`, so a tank whose simulation lies can misreport its side acceptance.
  - For the port: use `mFluid`/`GFluidTank` changes only through `fill`/`drain` on the side and verify by reading `getTankInfo`/`getRealTankInfo`; never trust the return in void mode; treat a tank's reported `Integer.MAX_VALUE` capacity as potentially unlimited/voiding and use actual deltas.

### 2.3 Ender IO

- **Tank block** (`crazypants.enderio.machine.tank.TileTank`, `BlockTank`): implements `IFluidHandler`. One `SmartTank` (`crazypants.enderio.tool.SmartTank extends FluidTank`) with a capacity 16,000 or 32,000 mB (`loadTank`), a `restriction` fluid, and `voidMode`. `TileTank.fill`/`drain` first check `getIoMode(from)` (not PUSH/DISABLED for fill, not PULL/DISABLED for drain), then call `SmartTank.fill/drain`. `TileTank.canFill(from, Fluid)` checks only direction and `tank.getFluid().getFluidID() == fluid.getID()` when non-empty (it **ignores NBT**); the actual `SmartTank.fill(FluidStack)` checks `FluidStack.isFluidEqual` (so NBT mismatch still returns 0). `getTankInfo(from)` reports one `FluidTankInfo(tank)`. `TileTank` has item slots that fill/empty buckets/cells/tanks automatically up to `IO_MB_TICK = 100` mB/tick, and pushes/pulls to neighbour `IFluidHandler`s through `canFill/getTankInfo/...`; `TileTank` has a `voidMode` for hot fluids (>973 K) that can void incoming items/fluids.
- `SmartTank.getFluid()` returns `new FluidStack(restriction, 0)` when `fluid == null && restriction != null` (a non-null zero stack); `canFill`/`canDrainFluidType` use `FluidStack.isFluidEqual` (NBT-aware); `fill` refuses a different fluid; `writeCommon`/`readCommon` persist the restriction.
- **Tank item** (`BlockItemTank`): implements `IFluidContainerItem`, stores the tank in stack NBT under `tankContents` (`TileTank.saveTank/loadTank`). `getCapacity` is 16,000/32,000; `getFluid` returns the loaded tank's fluid; when the stack has no NBT, `loadTank` constructs `new SmartTank(FluidRegistry.WATER, 16000)`, so a fresh tank item **reports a water restriction and a zero-amount water stack**. `fill`/`drain` call `loadTank`, mutate a copy, and call `saveTank` **unconditionally** (even when `doFill`/`doDrain` is false), so using the item directly for simulation can rewrite its NBT; the port always works on item copies and measures actual NBT/fluid changes.
- **Reservoir** (`crazypants.enderio.machine.reservoir.TileReservoir`): 3×3×3 multiblock of water storage. `TileReservoir` implements `IFluidHandler`; `getController()` returns the master (or itself when not multiblock), `doFill` only accepts `WATER_BUCKET` (`FluidRegistry.WATER`), fills a regeneration buffer (`regenTank`) then `tank`; `doDrain` drains `tank`; `getTankInfo` -> `getController().doGetTankInfo`. Source `fill` returns 0 when `isMultiblock()` is true and otherwise delegates to `getController().doFill`; `drain`/`drain(resource)` and `getTankInfo` always delegate to `getController()`. `updateEntity` auto-ejects into neighbours. So a multiblock reservoir must be represented once by its controller identity; touching a non-controller block may return 0 for fill (and the same tank for drain/info).

### 2.4 Railcraft

- **Iron/steel/advanced tanks** are multiblocks (`mods.railcraft.common.blocks.machine.beta.TileTankBase extends TileMultiBlock`). The master holds `TankManager`/`StandardTank`; `StandardTank extends FluidTank` (`getFluidType`, `isFull`, `getRemainingSpace`, `fill` rejects null/<=0, `drain` rejects <=0). `TileTankBase.getTankManager()` returns the master's `tankManager` or null; `getTank()` is the master's first tank; `onPatternLock` computes capacity from interior volume × `CAPACITY_PER_BLOCK_IRON` (16 buckets) / `CAPACITY_PER_BLOCK_STEEL` (32 buckets). `TileTankBase.updateEntity` on the master processes item containers in its 2-slot inventory every `BUCKET_FILL_TIME` ticks (`FluidHelper.processContainers`).
- **Only the valve block exposes `IFluidHandler`**: `TileTankIronValve extends TileTankBase implements IFluidHandler` (steel and generic valves extend it); `TileTankIronWall` and `TileTankIronGauge` extend `TileTankBase` but do **not** implement `IFluidHandler`. A connector pointing at a wall/gauge sees no tank; it must point at a valve. Thus Railcraft is *not* a tank that answers through every block.
- Valve behavior (`TileTankIronValve`): `fill(from, resource, doFill)` returns 0 unless `canFill(from, null)`, which is `getPatternPositionY() - masterOffsetY > 0` (valve in a layer above the master); then `tankManager.fill(0, resource, doFill)`. `drain` returns null when the valve is more than one layer above the master (`getPatternPositionY() - masterOffsetY > 1`); otherwise `tankManager.drain(0, ...)`. `canFill`/`canDrain` ignore the side and only look at the vertical layer. `getTankInfo` returns `tankManager.getTankInfo()` (hides hidden tanks) or `FakeTank.INFO`; `TankManager` itself implements `IFluidHandler` (`fill`/`drain` delegate to `StandardTank`, `getTankInfo` skips hidden tanks, `canFill`/`canDrain` always true; `outputLiquid` pushes from the bottom layer; `tankCanDrain`/`tankAcceptsFluid` use simulated standard-tank calls). `FakeTank` returns 0/null. The valve also has a small visual `fillTank` of 20 mB; `setFilling` copies the resource and clamps it to 20 for rendering, not storage.
- Railcraft containers (`FluidItemHelper`, `FluidHelper.handleRightClick`): handles `IFluidContainerItem` first and `FluidContainerRegistry` otherwise; `fillContainer`/`drainContainer` work on copies; `TileTankIronValve`/`TileTankBase` use `FluidHelper.handleRightClick` and `processContainers` with simulate-then-real calls.

### 2.5 BuildCraft

- **Tank block stack** (`buildcraft.factory.TileTank`, `BlockTank`): a `TileTank` implements `IFluidHandler` and has one `Tank` (`buildcraft.core.lib.fluids.Tank extends FluidTank`, capacity `BUCKET_VOLUME * 16`). A vertical column of tank blocks is one logical tank:
  - `getBottomTank()` walks down through adjacent `TileTank`s; `getTankAbove` walks up.
  - `fill(from, resource, doFill)` checks the bottom tank's fluid with `isFluidEqual` (NBT-aware) and refuses a different fluid; then loops from the bottom upward, calling `tankToFill.tank.fill(resourceCopy, doFill)` and subtracting the used amount, up to the stack top. It returns the total used.
  - `drain(from, maxEmpty, doDrain)` drains only the bottom tank (`getBottomTank().tank.drain`); `drain(from, resource, doDrain)` checks `resource.isFluidEqual(bottom.tank.getFluid())` and then drains the amount. `drain` sets `hasNetworkUpdate` on the bottom tank even in simulation and updates comparators.
  - `getTankInfo(from)` builds one composite `FluidTankInfo`: it starts with the bottom fluid (or empty), sums capacities/amounts upward while the fluid stays `isFluidEqual`, and stops at a different fluid. Capacity is the sum of the included tanks.
  - `canFill` is true when the bottom tank is empty or its fluid matches (`fluid == tankFluid` — compares Fluid object only); `canDrain` is true when the bottom tank is non-empty and matches; both ignore the side.
  - Every block in the stack has its own `TileTank` implementing `IFluidHandler`, and all delegate to the same bottom/column (`getBottomTank`), so **the stack answers through every block**. `updateEntity` moves fluid down (`moveFluidBelow`), and `BlockTank.onBlockActivated` handles registry and `IFluidContainerItem` containers against the bottom tank (`bottom.fill`/`drain`; it drains the cell only by the amount the tank really accepted).
- **Container items**: BuildCraft uses `FluidContainerRegistry` for buckets/bottles and `IFluidContainerItem` for cells/large fluid cells (`BlockTank.onBlockActivated` IFCI branch); `TileTank` itself persists its `Tank` NBT (`Tank.writeToNBT`/`readFromNBT`) and item tank items? The block item is not an `IFluidContainerItem` unless another mod adds one; machine blocks inventory fill/empty via `BlockTank`.

### 2.6 Open Blocks

- **Tank block column** (`openblocks.common.tileentity.TileEntityTank`, `BlockTank`): each tank block has a `SyncableTank` (`openmods.sync.SyncableTank`, a `FluidTank`-like capacity) and exposes an `IFluidHandler` through `@IncludeInterface(IFluidHandler.class) GenericFluidHandler(tank)`. A column of tank blocks is one logical tank:
  - `fill(from, resource, doFill)` copies the resource and calls `fillColumn(copy, doFill)`: `fillColumn` checks `accepts` (empty or `isFluidEqual`, NBT-aware), adds to the current tank, then recurses up to `y+1` while it is a `TileEntityTank`; returns the amount actually moved.
  - `drain(from, resource, doDrain)` copies the request and calls `drainFromColumn`, which drains from the top of the column downwards (recursing up first, then `internalDrain`), returning the drained stack; `drain(from, int, ...)` builds a fluid stack of the current fluid with `maxDrain`. `internalFill`/`internalDrain` mark contents updated only when `doFill`/`doDrain` is true.
  - `GenericFluidHandler.fill` checks `canFill(from, fluid)` (always true in the base `GenericFluidHandler` used here), `drain` checks `resource.isFluidEqual(tank.getFluid())` and `canDrain` (always true), `getTankInfo` returns one `FluidTankInfo` from `tank.getInfo()`.
  - `updateEntity` balances horizontal neighbours of the same fluid (`tryBalanceNeighbors` averages amounts over connected side-adjacent tanks above a threshold) and fills the block below (`tryFillBottomTank`); these run on the server and mutate the column outside any connector call, so a connector can see amounts change between its simulate and real calls.
  - Every block of the column is a `TileEntityTank` implementing `IFluidHandler` via the included interface and delegates through `fillColumn`/`drainFromColumn`, so the column answers through every block (within one vertical column; horizontal balancing merges neighbours over time).
- **Tank item** (`openblocks.common.item.ItemTankBlock`): implements `IFluidContainerItem` and stores `tank` NBT; capacity `TileEntityTank.getTankCapacity() * stackSize`; `getFluid(container)` multiplies the stored amount by `container.stackSize`; `fill` divides the requested amount by `stackSize` (`amountPerTank = resource.amount / count`, returns 0 if <1), fills one tank's worth and multiplies the filled amount back by count; `drain` divides `maxDrain` by count, drains one tank and multiplies the result by count; `saveTank` writes NBT only when the tank has fluid; an empty stack clears NBT. Partial and stacked tank items therefore behave specially; `TileEntityTank.tryEmptyItem` only accepts `FluidContainerRegistry` filled containers on right-click (not `IFluidContainerItem`).
- `BlockTank` comparator output is fluid ratio; item block drop stores tank NBT (`getItemNBT`), light value uses fluid luminosity.

### 2.7 Summary: tanks that answer through every block and tanks that lie

- Answer through every block of a multiblock/stack/column:
  - BuildCraft tank stack: every `TileTank` implements `IFluidHandler` and delegates to `getBottomTank()`/stack (`TileTank.fill/drain/getTankInfo`).
  - OpenBlocks tank column: every `TileEntityTank` has the included `IFluidHandler` and recurses the vertical column (`TileEntityTank.fillColumn/drainFromColumn`).
  - EnderIO reservoir: every block is a `TileReservoir` with `IFluidHandler`; `drain`/`getTankInfo` delegate to `getController()`; `fill` returns 0 when `isMultiblock()` is true (so use the controller identity and verify fill availability).
  - Railcraft tank: **only valve blocks** implement `IFluidHandler`; walls/gauges do not (`TileTankBase` subclasses). Connector must target a valve.
  - GregTech super/quantum tanks are single meta-tile blocks (`MTESuperTank`/`MTEQuantumTank`); multiblock GT machines expose fluid only through their input/output hatches, not the controller.
- Tanks that lie or misbehave in simulation:
  - GT5 `MTEBasicTank.drain(int, false)` clears a zero-amount drainable stack even on simulation; `MTEDigitalTankBase.fill` returns the full input in void-part/void-full mode while storing less; `getCapacity()` returns `Integer.MAX_VALUE` in void mode; `GTFluidTank.fill` returns the full input with `mVoidExcess`; `MetaTileEntity.canFill` uses a simulated 1 mB fill.
  - EnderIO `SmartTank.getFluid()` returns a non-null zero-amount `FluidStack` for a restricted empty tank; `BlockItemTank.fill/drain` saves NBT even on `doFill/doDrain == false`; `TileTank.canFill(from, Fluid)` ignores NBT while the actual fill checks NBT.
  - BuildCraft `TileTank.drain` mutates update/comparator flags even when `doDrain == false`; OpenBlocks `TileEntityTank` balances horizontally in its own tick, changing between simulate and real; Railcraft `TileTankIronValve.fill` updates its visual `fillTank` when real fill succeeds and ignores sides.
  - Generic lesson: **do not trust the boolean/amount returned by a tank's simulated call or even by its real call.** Take a snapshot before, do the real change, take a snapshot after, and use the measured delta; cap by requested/available; attempt to undo excess; never assume `fill(..., false)` is side-effect free. The port's engine follows this rule (section 3).

## 3. The port's `fluid` engine (this branch)

Package `io.github.miguelsilvaporto.sccport.fluid` is pure logic: it has no world, screen, packet or block code and uses only Forge fluid/item stacks plus the port's `ItemKey`/`StorageLogic`.

- **`FluidKey`**: immutable `(Fluid, NBTTagCompound)` identity, copying the NBT on construction and on `getTag()`. `equals`/`hashCode` compare fluid identity and exact NBT (`null` differs from an empty compound, matching Forge `FluidStack.isFluidEqual`); `matches(FluidStack)` uses the stack's fluid and tag; `toStack(int)`/`toFluidStack(long)` build the Forge stack (clamped to int). This is the port answer to the original's `Fluid`-only key and makes two NBT variants distinct everywhere (list, count, fill, drain, lock).
- **`TankState`**: immutable sanitized `(FluidKey fluidOrNull, long amount, long capacity)` reported by a `FluidSide`.
- **`FluidSide`**: the low-level view of one handler touched from one side:
  - `Object identity()` (default `this`; `ForgeFluidSide` returns the underlying `IFluidHandler` so two sides of one handler count once; callers can supply a canonical identity via `FluidNode`/`FluidNetwork`, e.g. the master of a multiblock);
  - `List<TankState> tanks()` (the snapshot; may throw);
  - `boolean canFill(FluidKey)` / `canDrain(FluidKey)` (default true; Forge adapter calls `IFluidHandler.canFill(side, fluid)`/`canDrain`);
  - `long fill(FluidKey, long, boolean simulate)` and `long drain(FluidKey, long, boolean simulate)` (raw foreign operations; return values are hints, the engine measures real changes).
  - `String typeName()` for once-per-type failure logging.
  - `ForgeFluidSide` implements this around `(IFluidHandler, ForgeDirection)`: `tanks()` reads `getTankInfo(side)` (null array/entries skipped, at most `FluidSide.MAX_TANKS` = 4096 entries); `canFill/canDrain` call the handler's methods; `fill/drain` construct `FluidStack`s from the key (chunked to int amounts, max 64 handler calls per side call) and call the resource overloads. It does **not** hide a handler's exceptions—`FluidNode` catches them.
- **`FluidNode`**: wraps one `FluidSide` and optional identity/lock:
  - **Lock**: `lockTo(FluidKey)`, `clearLock()`, `getLockedFluid()`, `lockToCurrent()` (first non-empty tank in snapshot order). A lock filters `list`, `count`, `fill`, `drain`; the key includes NBT. `FluidNetwork.lockTo` sets a network-wide lock in addition to per-node locks.
  - **Snapshot sanitising**: amounts/capacities < 0 become 0; a null-fluid state has amount 0 but keeps capacity; a named fluid with amount 0 keeps its key/restriction and capacity; entries beyond `MAX_TANKS` are ignored. This bounded loop is the per-node work cap.
  - **List/count**: sum the snapshot per key (skip amount <= 0, apply lock); a throwing `tanks()` fails that node for the call, logs once per side type, and returns empty/0.
  - **Simulation** (`simulate == true`): lock check, `canFill`/`canDrain` check, then only the snapshot: fill returns `min(amount, sum(capacity - amount) of empty or same-key tanks)`, drain returns `min(amount, sum(amount of same-key tanks))`. It **never calls the tank's `fill/drain` with `simulate=true`**, so a mod whose simulation returns the wrong amount or mutates state cannot corrupt the prediction or the world. This is the main departure from the original's trust in handler simulations.
  - **Real step**: snapshot before, `canFill/canDrain`, compute `want = min(request, snapshot space/amount)`, call the side once with `simulate=false`, snapshot after even if the call threw (so a tank that throws after partially changing still gets measured), and compute the accepted amount from `after - before` for that key, clamped to `[0, want]`. If the tank changed other fluid keys, the node tries to restore them (drain increases, fill decreases) with bounded direct calls and logs a failure; if a fill created more than `want`, it tries to drain the excess back; if a drain removed more than `want`, it tries to fill the excess back. A tank that throws before changing anything contributes 0; a tank that throws after changing something contributes the measured delta (up to `want`). No caller-side fluid is lost or created by the node; remaining fluid stays with the caller.
  - **Failures**: every foreign call is wrapped for `RuntimeException` and `LinkageError`, logged once per side type by `FluidFailures` (same once-per-type pattern as storage); a broken node is skipped for that call but retried next call.
- **`FluidNetwork`**: an ordered set of `FluidNode`s:
  - `add(FluidSide)` / `add(FluidSide, identity)` / `add(FluidSide, identity, priority)` / `add(FluidNode, priority)` dedupes by side object identity and by declared identity (so the same tank reached twice from two connectors, two sides of one handler, or two blocks returning the same master identity is counted once). Nodes are sorted by priority descending, stable within equal priority.
  - `list()` -> `Map<FluidKey, Long>` (LinkedHashMap) and `count(FluidKey)` scan each unique node once; a node failure is skipped. These are exact read queries (linear in unique nodes, no repeated scans per node).
  - `fill(FluidKey, long, boolean)` and `drain(FluidKey, long, boolean)` visit at most `workLimit` nodes per call (default 64, constructor/setter configurable, at least 1) starting from a per-direction round-robin cursor, so a network with 1,000 tanks does bounded calls per call and repeated calls make progress through all tanks. Simulation does not advance the cursor and real execution advances it by the number of nodes visited; both use the same order and limit, so simulate then real agree when state does not change. Each node returns its measured/predicted accepted amount; the network sums and stops when the request is met. Network lock and node locks are enforced.
  - The work limit is intentionally only on mutating `fill`/`drain` calls; `list`/`count` must see all fluids. A test with 1,000 fake tanks counts side calls: `fill`/`drain` touch at most `workLimit` nodes (and constant side calls per node), while `list` touches each node once.
- **`FluidContainers`**: container operations (`fillContainer`, `emptyContainer`) for a single item copy and inventory batches (`fillInventory`, `emptyInventory`) around a `FluidNetwork`, using `ItemKey` and `StorageLogic` for all item extraction/placement:
  - A single container is processed as a one-item copy; the input stack is never mutated. `IFluidContainerItem` items (buckets/cells/tanks if they implement it, EnderIO/OpenBlocks/Railcraft tank items) are handled by reading `getFluid/getCapacity`, applying fill/drain on the copy, and measuring the actual fluid change; `FluidContainerRegistry` containers (vanilla buckets/bottles, GT cells) are handled only when the registration round-trips to the same filled item; a no-empty-container sentinel or NBT mismatch is refused. The container's real fluid delta and the network's real drained/filled delta are reconciled by restoring the excess into the item or network or rolling back the network operation, so what cannot be accepted stays with the caller and nothing is duplicated.
  - `simulate=true` works only on local copies and network simulations (`FluidNetwork.fill/drain(..., true)`) and returns the same amount as the real step on unchanged state.
  - Inventory operations plan on a copy of the inventory using `StorageLogic.extract/insert` (so item stack limits, NBT identity and slot validity are the port's existing rules); a result container that cannot be placed is not produced (the step for that container does not happen, and leftovers stay where they were). Real execution replays the planned network operations, checks the actual amounts and applies the planned slots with read-back; if the network or inventory changed/failed, it restores the inventory and reverses the network operations and cursor, returning 0. `FluidContainers` uses a small in-memory `SimSide`/`SimNetwork` clone of the network snapshots to plan multi-container batches (including mixed fluids sharing tanks) so the simulated batch matches the real replay.
- **`FluidStoreAdapter`**: the adapter shape for the autocrafting branch's `FluidStore`: `long getAmount(FluidKey)`, `long drain(FluidKey, long, boolean)`, `long fill(FluidKey, long, boolean)`, delegating to `FluidNetwork.count/drain/fill`. The autocraft branch's own `FluidStore`/`FluidKey` files were read only and not copied; when the branches merge, a tiny adapter can map `craft.FluidKey` to `FluidKey.of(key.getFluid(), key.getTag())` and implement `craft.FluidStore` with these three calls.
- **`FluidFailures`**: once-per-side-type warn log, analogous to `StorageFailures`.

Tests for this engine cover: 1,500 deterministic random steps with a fixed seed and conservation over a network of random tanks/locks/containers; lying tanks (wrong return values, mutation on simulation, wrong capacities) and throwing tanks (before/after mutation) with conservation; the same tank exposed twice and multiblock/identity deduplication; all container cases (bucket/registry, cell-like registry, partial `IFluidContainerItem` tank items, stacks of buckets, empty/full inventory, no space); NBT-distinct fluids and locks; limited work and side-call counts on a 1,000-tank network; and simulation/real agreement.

## 4. Short plan for connector, terminal and Transfer Calculator

1. **Storage Connector / fluid access**
   - Add `FluidAccess.at(World, x, y, z, side)` next to `StorageAccess`: reject absent/unloaded/refused blocks, read only `IFluidHandler` on the block entity at the facing position queried from `facing.getOpposite()`, and create `ForgeFluidSide`. Keep identity as the handler object; for mod multiblocks pass a canonical identity where available (Railcraft valve -> master tank, BuildCraft stack -> bottom `TileTank` if exposed, OpenBlocks column -> column owner, EnderIO reservoir -> controller), otherwise two connectors on two blocks of one multiblock count twice. Add optional AE2/RS/drawer fluid adapters behind `Compat` guards like `StorageAdapters`; report #253 shows a drawer controller may need one.
   - Store per-connector lock (`FluidKey`, NBT-aware), priority/extract priority, `Flow`, filter including `f:` fluid entries, and void overflow in NBT (translate the 1.7.3 fields). Use `FluidNode` for the connector view and feed connectors into a `FluidNetwork`; connector UI shows lock/priority/filter like `StorageConnectorScreen`, locking from carried container or current first fluid.
   - Make connector fill/drain use the engine's delta checks so tanks that throw/lie/change do not lose or duplicate fluid; do not copy 1.7.3's `MachineDrain` role cache (bug #214).
2. **Terminal**
   - Add fluid rows from `FluidNetwork.list()` sorted by amount desc/registry name; render `Fluid.getStillIcon`/`getColor` with a fallback and `shortNumber` count (and optionally mB/buckets tooltip like 1.7.3); refresh on changes; show SCC-like fill percentage.
   - Left-click fluid row: fill an empty bucket or compatible held `IFluidContainerItem` from the network through `FluidContainers.fillContainer`, one container item/1000 mB at a time (or up to capacity for tank items), respecting NBT lock/key; if the output cannot be placed in the cursor/inventory, do nothing; never drop items/fluid. Handle shift for inventory placement, right-click to open the fluid order dialog (numeric input / buckets*1000 like `FluidOrderPayload`, target the Just Transformation/Requester order hook when it exists).
   - Dragging/using filled containers on rows: empty the held container / inventory containers into the network with `FluidContainers.emptyContainer/emptyInventory`, allowing partial drain for `IFluidContainerItem` and all-or-nothing for registry containers; return empty/partial containers to cursor/inventory only when they fit.
   - Update filter/material screens to display `FluidKey` fluids (NBT shown distinctly) and recipe/order previews to list fluid requirements with mB.
3. **Transfer Calculator**
   - Import/export machine fluids directly through `ForgeFluidSide` + `FluidNode`/`FluidNetwork`: read `getTankInfo(side)` from the touched face, drain to network (`moveFluids`-equivalent), fill from network, using measured deltas and work limits. Respect `flowMode`/side IO and covers; do not drain a tank that was just filled in the same cycle (#312). Do not classify a tank permanently as input/output (#214); evaluate the role per transfer or keep a re-checkable hint with expiry.
   - Prefer direct fluid movement over filling buckets/cells (#201). Container unpack/repack is an explicit option using `FluidContainers` (`IFluidContainerItem` partial + `FluidContainerRegistry` buckets/cells); never put an unexpected filled bucket into an item-only machine slot unless selected.
   - Use `FluidKey` NBT identity for filters/fluids and support multiple key variants separately; keep tags/alternatives as planner-level aliases, not aliases in the network key. Handle full destination by stopping/rolling back instead of voiding (unless connector void-overflow policy is enabled), and log/fail safely when a foreign tank throws.
