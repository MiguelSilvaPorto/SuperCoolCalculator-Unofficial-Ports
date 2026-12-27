# Super Cool Calculator 1.7.3 — network blocks

This document describes how **Super Cool Calculator 1.7.3** (MIT, XxRonaldxX) joins chests, cables,
the Calculator Controller and Item Storage. It is meant as a porting reference for Minecraft 1.7.10.
Research only: no code was changed and no game or build was run.

## Sources and conventions

- Java paths are relative to `fonte-1.7.3/de/scc/calculator/` (for example `StorageConnectorBlock.java`
  means `fonte-1.7.3/de/scc/calculator/network/StorageConnectorBlock.java`; the package is shown where
  it helps).
- Asset paths are relative to `x/` (`assets/scc/...`, `data/scc/...`) and bug report paths to
  `relatos/relatos.md`.
- A source citation has the form `File.method()` (or `File, field` / the data file itself).
- **GUESS** marks something inferred that could not be proven from the supplied source or assets.
- The decompiled code is 1.7.3 for a modern NeoForge/Mojmap tree. It uses block states, data
  components, capabilities and `ItemStack` counts that 1.7.10 does not have; those differences are
  described where they matter.
- Port suggestions are explicitly called "suggestion". They are not claims about 1.7.3.

---

## 1. Storage Connector

### 1.1 Block, placement, facing and turning

- The block is `StorageConnectorBlock extends Block implements EntityBlock, SimpleWaterloggedBlock,
  FacadeFaces, CablePart` (`StorageConnectorBlock` class declaration). Its block entity is
  `StorageConnectorBlockEntity extends NetworkBlockEntity`
  (`StorageConnectorBlockEntity` class declaration), registered as `SCCRegistry.STORAGE_CONNECTOR_BE`
  (`SccRegistry` static fields). Its properties are `SCCRegistry.panelProps()`: hardness 2.0,
  resistance 6.0, `SoundType.METAL`, `noOcclusion` (`SccRegistry.deviceProps()`,
  `SccRegistry.panelProps()`).
- It is a **panel**, not a normal full block. It implements the marker interface `CablePart`
  (`CablePart.java`, empty body) and its states carry `PanelProps.NECK`, `BlockStateProperties.FACING`,
  the six cable link properties plus `COVERED` (`CableLinks.addProperties()`), and `WATERLOGGED`
  (`StorageConnectorBlock.createBlockStateDefinition()`).
- Because it is a `CablePart`, a player placing the item goes through
  `SccEvents.onCableBusAttach()` → `PanelPlacement.onUse()`, not through the item's normal block
  placement:
  1. `PanelPlacement.onUse()` computes `d = hit.getDirection()` (the clicked face) and checks the block
     that was clicked. If the clicked block is already a `CableBlock`, `CableBusBlock` or `CablePart`
     and the player is not sneaking, the new part goes into that same block. Otherwise it goes into the
     adjacent block `clickedPos.relative(d)` with facing `d.getOpposite()` (back towards the clicked
     block). If the clicked block is a cable bus that already has a part on side `d`, the new part goes
     into the adjacent block facing back.
  2. `PanelPlacement.place()` converts the host if needed: an existing bus is used as is; an existing
     `CablePart` block is migrated with `PanelMigration.migrate()`; an existing `CableBlock` is turned
     into a cable bus by `PanelPlacement.fromCable()` (links, waterlogged state and facade are copied);
     air or a replaceable block becomes an empty bus with **no cable** by
     `PanelPlacement.emptyHost()` (`CABLE=false`). A part can only go on a side that exists for the
     block's facing property (the message `scc.msg.cable.partside`, "That goes on a side of the cable,
     not on top or bottom", is for `HORIZONTAL_FACING` panels). The new part state is
     `PanelProps.defaults(block.defaultBlockState())` with facing set, `FLIPPED=true` only for screen
     panels on a host without cable (`PanelProps.isScreen()`, `PanelProps.FLIPPED`); the connector has
     only `NECK` (`PanelProps.add(state, false)` in `StorageConnectorBlock.createBlockStateDefinition()`).
  3. `PanelPlacement.place()` creates the block entity with `((EntityBlock)block).newBlockEntity()`,
     copies item data with `applyComponentsFromItemStack()`, calls
     `StorageConnectorBlockEntity.setPlacedBy(player.getUUID())`, adds the part with
     `CableBusBlockEntity.addPart()`, plays the block's place sound, and shrinks the stack unless
     creative.
  - If the block is placed directly, outside that event (for example `/setblock` or another mod),
    `StorageConnectorBlock.getStateForPlacement()` sets `FACING = clickedFace.getOpposite()` and
    computes link booleans. `NetworkBlockEntity.onLoad()` then schedules
    `PanelMigration.migrate()` on the server, which calls `CableBusBlock.toBus()` and moves the block
    into a bus as a part.
- **Facing.** `StorageConnectorBlockEntity.facing()` returns the block state's `FACING` (default
  `NORTH`); `target()` = `worldPosition.relative(facing)`. `storagePos()` returns `target()` for a real
  connector and `worldPosition` for `SccStorageBlockEntity` (own storage blocks).
  So the connector reads the **one block directly in front of its face**. The facing points from the
  connector panel towards the container: placing it on a chest's face puts the connector in the
  neighbour block with its face towards that chest (`PanelPlacement.onUse()` uses
  `d.getOpposite()`), and clicking the side of a cable with the item puts the plate on that cable side
  with its face pointing out of the cable (`PanelPlacement.onUse()` passes `d`).
- **Turning.** `WrenchItem.useOn()` first checks the part under the crosshair for `MonitorLook`
  (monitors only) and for a façade; otherwise it calls `WrenchItem.turn()` →
  `WrenchItem.rotated()`. For a block state with a `FACING` property it cycles the property through
  its values and plays `SoundEvents.ITEM_FRAME_ROTATE_ITEM`, showing `scc.msg.wrench.turned` with
  `scc.side.<direction>`. A connector that lives in a cable bus has no `FACING` property on the block
  at that position (the state is `CableBusBlock`, whose only properties are the six links, `CABLE`,
  `COVERED`, `WATERLOGGED`), so `WrenchItem.rotated()` returns null and the wrench answers
  `scc.msg.wrench.noturn` ("This block cannot be turned"). In 1.7.3 a connector on a cable therefore
  cannot be turned in place; to change its facing, take it off with Shift+right-click / break it and
  place it again. (A legacy standalone `StorageConnectorBlock` with a `FACING` state can be turned
  until `PanelMigration` moves it into a bus on load.)
- **Removing it.** Mining a part side of a bus calls `CableBusBlock.onDestroyedByPlayer()` →
  `SccParts.sideAt()` → `CableBusBlock.takePart()`, which drops the part block with its contents and
  leaves the bus/cable. Shift+right-click with the wrench on a part of a bus without a façade calls
  `CableBusBlock.takePart(..., addToInventory=true)` directly (`WrenchItem.useOn()`). A façade is
  removed first (`WrenchItem.dismantle()` calls `NetworkBlockEntity.setFacade(null)` and drops a
  `FacadeItem`). `CableBusBlock.collapse()` only acts when no parts are left (`partCount() <= 0`):
  if the bus was on a cable (`onCable` true) it becomes a plain `CableBlock` keeping the six links,
  waterlogged state and `COVERED` (and re-applies the façade); otherwise the block is removed and
  any façade drops as a `FacadeItem`. (The `else` branch that would promote a remaining part sits
  inside the `partCount() <= 0` check and can never run in this source.)

### 1.2 What "panel" means, and how many containers a connector joins

- "Panel" is not a data type in the code. It is the group of blocks implementing `CablePart`
  (`CablePart.java`) and hosted as a part of a `CableBusBlockEntity`: the Storage Connector, the wall
  terminal/crafting terminal (`WallTerminalBlock`), wall processing/transfer/custom calculators,
  monitors (`CalculatorMonitorBlock`, `StorageMonitorBlock`, `CraftingMonitorBlock`), the security
  terminal and the wall redstone emitter (all implement `CablePart`; full-block devices such as
  `TerminalBlock` do not). `SccParts` finds the part of a bus for a hit (`SccParts.at()`,
  `SccParts.sideAt()`); `PanelProps` adds the shared `NECK`/`FLIPPED` state; `WallPanel` supplies the
  2-pixel plate/neck shapes and the wall-panel placement helpers. The guide text calls these blocks
  "Storage Connector, panels" (`scc.guide.cell.storage_connector_panels` in `en_us.json`).
- One connector attaches **exactly one container**: the block at `target()`. The exception is
  `SccStorageBlockEntity`, which is its own store (`storagePos()` returns `worldPosition`,
  `buildReaders()` returns its own store). It does not scan a row of chests; the removed Storage Hub
  behaviour is replaced by using one connector per container or an Item Storage block.

### 1.3 What it reads: items, fluids, energy and the rest

- The block entity is a `NetworkBlockEntity` and a `NetworkNode` (`NetworkBlockEntity` class,
  `NetworkNode` interface). It is found by `NetworkScanner.addTyped()` and registered in the
  `NetworkView` storage list (`NetworkView.add()`).
- **Targets.** Everything is looked up at `target()` with the target side `facing().getOpposite()`
  (`StorageConnectorBlockEntity.handler()`, `fluidHandler()`, `energyHandler()`). Loaded chunks are
  checked first (`level.isLoaded(pos)`); an unloaded target yields null. The `claimReach` check
  (`SccProtection.Reach.ok()`, owner `claimOwner()` = `placedBy` or controller owner) can also refuse
  the target.
- **Items** (`handler()`):
  - If the target is an `InterfaceBlockEntity` (another network's boundary), the connector gets a
    `SubnetPort.Items` view when the connector is not itself a storage block (`bridgesSubnets()`), the
    subnet view is non-empty, and `SccProtection.Reach` allows it.
  - Otherwise it tries, in order: QIO (`qioHandler()` → `QioStore.at()`, permission `mayUseQio()` for
    private frequencies), ME (`meHandler()` → `Ae2Hooks.meStore()`, cached 20 ticks), RS (`rsHandler()`
    → `RsHooks.store()`, cached 20 ticks), and finally the normal block capability cached in
    `itemCap` (created with `watch(ItemHandler.BLOCK, ...)`). If the cached handler reports 0 slots
    but a fresh `level.getCapability(ItemHandler.BLOCK, ...)` returns slots, it replaces `itemCap`
    and returns the fresh handler.
  - `storeKey()` returns the identity used for de-duplication (see §1.10): QIO frequency, subnet key,
    AE2 grid key, RS network key, or `StoreKey(dimension, pos, face)` where the position of a
    double chest is normalized to its lower half and `face` is the connector facing only when the
    target block entity is a `WorldlyContainer`. It returns null when the connector does not read
    (`flow.reads()` false).
- **Fluids** (`fluidHandler()`): same target/side capability via `fluidCap`, plus ME/RS fluid adapters
  when the item handler came from ME/RS, and `SubnetPort.Fluids` for an Interface. Fluid contents can
  be locked to one fluid: `lockedFluid` (NBT `lockFluid`), checked by `allows(Fluid)`; the lock can be
  cleared, read from a filled bucket held by the player, or set with `lockToCurrent()` (first
  non-empty tank; `firstFluid()` returns null and the screen/message says the tank is empty).
- **Energy** (`energyHandler()`): refuses blocks in the `DistributorScan.IGNORED` tag
  (`facesForeignEnergyNet()` and the screen warns "Flux device - not a storage", `scc.gui.connector.foreign`).
  Otherwise capability `EnergyStorage.BLOCK` at target/side in `energyCap`. `energyStored()` /
  `energyCapacity()` return 0 when the connector does not read; they use exact long values for
  `SccEnergyStore`, otherwise `canExtract()` gates the numbers. `drawEnergy()` and `giveEnergy()`
  respect `flow.reads()` / `flow.writes()` and `canExtract()` / `canReceive()`. The connector itself
  does not store energy; it exposes the target's energy capability to the network.
- **Optional kinds** in the same class: Source (Ars Nouveau: `sourceHandler()`, ME source adapter),
  Souls (Industrial Foregoing: `soulHandler()`), chemicals (Mekanism: `chemicalHandler()` with
  ME/RS chemical adapters and a `plainTankSide()` fallback for Mekanism tanks), plus a number of
  compat-only fields (`me`, `rs`, `qio`, `subnetItems`, etc.).
- `isConnected()` returns true if the item, fluid or energy handler exists, or (when the matching mod
  is loaded) the source, soul or chemical handler exists. A connector whose front block offers none
  of these is "loose" and is reported by `NetCheck.storage()` (`scc.netcheck.loose.*`).
- For a real connector, `handler()` also checks `this.worldPosition` for `claimOwner()`; `placedBy`
  is saved as `placedBy` in NBT and stripped from `copySettings()`.

### 1.4 Slots

- The Storage Connector has **no inventory of its own**. It does not store stacks; it is a view onto
  the container in front. Its 27 "slots" are the 27 entries of `ItemFilter(27)`
  (`CONNECTOR_SLOTS = 27` in `ItemFilter`; the GUI draws them as 3×9 ghost slots) and the screen
  additionally shows the player's 27 inventory slots plus 9 hotbar slots
  (`StorageConnectorMenu` constructor: 3×9 at y=188, 1×9 at y=246; `StorageConnectorScreen` has the
  same layout).
- For storage blocks (`SccStorageBlockEntity`) the slots come from the store: `SccItemStore.getSlots()`
  = number of distinct entries + one empty slot while there is room; `getSlotLimit()` returns the
  existing count plus room (capped to `Integer.MAX_VALUE`), and an empty slot reports
  `min(64, room)` (`SccItemStore.getSlots()/getStackInSlot()/getSlotLimit()`). Slot usage for the
  network is reported in 64-item units: `(stored + 63)/64` used and `(capacity + 63)/64` total
  (`SccStorageBlockEntity.slotUsage()`, `StorageConnectorBlockEntity.usageOf()`).
- Screen side: `StorageConnectorMenu.quickMoveStack()` always returns `ItemStack.EMPTY`; there is no
  shift-click transfer in the connector window. `stillValid()` requires distance ≤ 8 blocks
  (`distanceToSqr <= 64`). The title comes from `SccLabels.title()` and can be replaced by the
  block entity label (`NetworkBlockEntity.label()`, NBT `SccLabel`, trimmed to 48 characters).

### 1.5 The connector screen: every option and its default

The screen is `client/screen/StorageConnectorScreen.java` (176×270); the menu is
`StorageConnectorMenu.java`; texts are in `x/assets/scc/lang/en_us.json` and `pt_br.json`. Every
setting is stored in the block entity's NBT (`StorageConnectorBlockEntity.saveAdditional()/
loadAdditional()`).

| Option | Default | What it does | Source |
|---|---|---|---|
| Access / Flow | `Flow.BOTH` ("import + export") | Cycles `BOTH` → `IMPORT` ("import only": network reads, never writes) → `EXPORT` ("export only": network writes, never reads; contents do not exist for planning) → `BOTH`. `Flow.reads() = flow != EXPORT`, `Flow.writes() = flow != IMPORT`. | `StorageConnectorBlockEntity.Flow`, `cycleFlow()`, `setFlow()`, `StorageConnectorMenu.clickMenuButton()` action 3, `StorageConnectorScreen` flow button |
| Store priority | `0` | Value shown as "Store: %s", buttons `-1`, `+1`, `0`; Shift makes the step 10; clamped to −999..999. Higher is filled first; negative allowed. | `priority()`, `setPriority()`, `StorageConnectorMenu.clickMenuButton()` actions ≥100 (`100+500+delta`), screen `priority()` |
| Take priority | `null` = same as store (`extractPriority()` returns `priority`) | Second row "Take: %s"; buttons `-1`, `+1`, `=`; `=` clears the own value (`clearExtractPriority()`, action 5); clamped −999..999. Used for extraction order. | `extractPriority()`, `setExtractPriority()`, `clearExtractPriority()`, menu actions ≥2000 (`2000+500+delta`) |
| Filter (whitelist/blacklist) | whitelist (`filter.blacklist == false`) | Button toggles `ItemFilter.setBlacklist()` ("Whitelist"/"Blacklist", keys `scc.gui.transfer.*`). Filter has 27 slots. | `ItemFilter.blacklist()`, `setBlacklist()`, `StorageConnectorBlockEntity.setFilterBlacklist()`; screen list button calls `sendFilter(-1, "1"/"0")` → `ConnectorFilterPayload.handle()` (slot < 0 → `setFilterBlacklist`) |
| Filter entries (27 slots) | all empty | Ghost slots: click with an item sets `i:<item id>`; if the cursor holds a fluid container and the target is a fluid storage, sets `f:<fluid id>`; right-click clears; Shift+left-click flips `!` (exclude/deny marker, `ItemFilter.flip()`); mouse wheel cycles the item's tags (`t:<tag>` with optional `@<item>` icon), then back to the plain item; pattern box at the top attaches a typed item id, `t:<tag>` or `*glob*` to the first free slot (max 200 chars; `x:` exact entries allow 8000). | `StorageConnectorScreen.setEntry()/cycleTag()/addPattern()/slotAt()`, `ItemFilter.set()/maxLength()`, `ConnectorFilterPayload.handle()`, `StorageConnectorBlockEntity.setFilterEntry()` |
| Filter also hides | `false` (`filterReads`) | Only for plain `StorageConnectorBlockEntity` (not storage blocks, creative storage or EMC link). When on, the filter also hides and blocks taking out items that do not match (`partitioned() = filterReads && getClass() == StorageConnectorBlockEntity.class && !filter.isEmpty()`); matching is by item (`acceptsItem`, not stack NBT). UI tooltip: needs at least one filter slot set. Toggled by action 7. | `StorageConnectorBlockEntity.filterReads()/setFilterReads()/partitioned()/hidden()`, screen hide button |
| Fluid lock | `null` = any fluid | Buttons Lock ("lock to tank content", `lockToCurrent()`; on empty tank warns `scc.msg.connector.empty`), Bucket (lock to the fluid in the carried bucket, action 2; `scc.msg.connector.nobucket` if none; the bucket is not consumed), Free (clear lock, action 1); "Locked to: %s" and "In the tank: %s" lines. For a plain connector a fluid can also be dragged from JEI onto the stage lock area (`StorageConnectorScreen.sccGhostSlots()` adds that fluid ghost slot only when the connector is not an `SccStorageBlockEntity`), or locked from a menu button `10000000 + fluid id`. | `StorageConnectorBlockEntity.lockedFluid()/setLockedFluid()/firstFluid()/allows()`, `StorageConnectorMenu.clickMenuButton()`, screen ghost slot `lockFluid()` |
| Void mode | off (`voidOverflow=false`, `voidPerKind=false`) | Button cycles Off → "Void excess" (whitelist overflow; needs a non-empty whitelist, `voidsOverflowNow()`) → for storage blocks that support it "One slot per kind" (`voidPerKind`, mutual exclusive with `voidOverflow`), then off. Plain connectors: `supportsVoidPerKind()` is false, `supportsVoidByFilter()` true → Off ↔ Void excess. With "Void excess", items/fluids the whitelist `prefers` that do not fit are deleted (`voided` count shown; `scc.msg.connector.void.needfilter` warns when no whitelist). | `StorageConnectorBlockEntity.voidOverflow()/setVoidOverflow()/voidPerKind()/setVoidPerKind()/cycleVoidMode()/voidsOverflowNow()/voidsOverflowOf()/voidsFluidOverflowOf()`, menu action 4, screen void button |
| Drain ("Empty out") | — | Storage blocks only (`SccStorageBlockEntity`): button calls `drainIntoNetwork()` (items, fluids, energy, source, soul, chemicals; moves to other network storages, keeps what does not fit). Not shown for a plain connector. Action 6. | `StorageConnectorMenu.clickMenuButton()`, `SccStorageBlockEntity.drainIntoNetwork()/drainFluidsIntoNetwork()/drainOtherIntoNetwork()`, screen drain button |
| EMC burn | — | Only `EmcLinkBlockEntity` (ProjectE link): button toggles `toggleBurn()` (action 8). | screen `burnButton`, `EmcLinkBlockEntity` |
| Player inventory | — | 3×9 + 1×9 slots at y=188/246, drawn by the menu; no shift-transfer. | `StorageConnectorMenu` constructor |

Additional screen facts:

- The stage panel at the top shows the fluid currently in the target tank and the lock line, or (for
  `SccStorageBlockEntity`) a fill card with Stored / Capacity / Free / percentage bar, or the EMC
  card for `EmcLinkBlockEntity`. It shows the Flow label, and a warning line "Flux device - not a
  storage" with tooltip when the target is in `DistributorScan.IGNORED`
  (`StorageConnectorScreen.stage()`, `renderFill()`, `coreCard()`, `renderEmcStage()`,
  `StorageConnectorBlockEntity.facesForeignEnergyNet()`).
- The pattern SearchBox has placeholder `scc.gui.connector.filter.pattern` ("tag, item or *"),
  max length 200. Filter slots display an item icon, a fluid icon, a `#` badge for tag entries and a
  deny mark for `!` entries; tooltips describe the current slot (`scc.gui.connector.filter.*`).
- For storage blocks the screen draws a tier-coloured frame and tier badge (`frameRgb()`,
  `frameBadge()`); the menu's extra `DataSlot` looks up the first chemical in the tank once per
  second for display in the stage line (`StorageConnectorMenu` anonymous `DataSlot`, `firstChemical()`).
  The menu's `clickMenuButton()` runs its actions on the server side; filter edits go through
  `ConnectorFilterPayload.handle()`, which checks `SccSecurity.inReach()` and the `BUILD` right.
- The title can be replaced by the block entity's custom label (`SccLabels.title()`).

### 1.6 Filter semantics (`ItemFilter`)

- `ItemFilter` is a list of entry strings. `parse()` recognizes: `i:<item id>`, `t:<tag or glob>`
  (`*` wildcards, optional namespace; tags come from the item registry's tag list, `tagsOf()`),
  `f:<fluid id>`, and `x:<exact item stack>` (item + components, up to 8000 chars; `EXACT_MAX_LENGTH`).
  A leading `!` marks a deny entry (`denied()`, `flip()`).
- Empty filter accepts everything (`accepts()` returns true for any non-empty stack, `isEmpty()`).
- Whitelist (`blacklist == false`): an item is accepted when it matches a positive entry and no deny
  entry; if the filter contains only deny entries, everything else is accepted.
- Blacklist (`blacklist == true`): accepted unless it matches a positive entry; a deny entry flips
  the match. `decide()` implements this: `boolean allowed = matchedPositive || !hasPositive; return
  blacklist != allowed;`
- `prefers(stack)` is true only for a non-blacklist, non-empty filter where the stack is accepted
  and hits a positive entry (used to put matching connectors before others on insert; `mayPrefer()`
  is true only for whitelist non-empty). Fluid acceptance and preference have the same logic
  (`acceptsFluid()`, `prefersFluid()`, rules with `f:` or buckets with `i:` + fluid content via
  `fluidIn()`).
- Persistence: `ItemFilter.save()` writes NBT list `filter` (strings, at least the first 9 entries,
  through the last non-null entry) and `filterBlacklist` when true; `load()` restores and calls
  `changed()`, which clears caches and increments `stamp` (the stamp is part of the stock cache
  invalidation: `StorageConnectorBlockEntity.ReadStamp`).
- `hasItemRules()` is true if there is any positive/negative item or tag rule; used by
  `voidsOverflowNow()`/`insert()`.

### 1.7 Access direction, priorities and the order of insert / extract

- `NetworkView.add(StorageConnectorBlockEntity)` inserts connectors into `storages` sorted by
  **descending priority** (a connector with priority p is inserted before the first lower priority;
  equal priorities keep the scan/BFS order).
- `NetworkView.takeOrder()` returns `storages()` unless at least one connector has an own extract
  priority (`ownTakeOrder`); then it sorts all connectors by `extractPriority()` descending (stable)
  and caches that list. `NetworkView.insertOrder(ItemStack)` and
  `NetworkView.fluidInsertOrder(Fluid)` work on `storages()`:
  - they build a per-tick `listing()` of connectors whose filter `mayPrefer()` (whitelist
    non-empty), then sort equal-priority groups so that preferred connectors come before
    non-preferred ones (`sortForInsert()`);
  - if a preferred connector is in void-overflow mode (`voidsOverflowNow()`), the first such
    connector is the endpoint: all connectors with higher priority that are not in the preferred
    list are removed and appended after the endpoint. This matches the tooltip: whitelisted
    overflow items go to that connector before even a higher-priority storage without a matching
    whitelist.
  - the resulting order is cached per game tick (`insertMemo`, keyed by the preferred list and
    endpoint).
- `NetworkView.insert(ItemStack, boolean simulate)` loops `insertOrder(item)` and calls each
  connector's `insert(item, simulate)`; `StorageConnectorBlockEntity.insert()` checks
  `flow.writes()` and `filter.accepts()`, then inserts into `handler()` (or the expanded readers),
  returns the remainder. A connector with `flow = IMPORT` never accepts; with `EXPORT` its contents
  are never read (`collect`, `count`, `has`, `findStack`, `extract`, `scan`, `available` all check
  `flow.reads()`); with `BOTH` it does both.
- Extraction: `NetworkView.extract(StackKey, int, boolean)` / `extractRaw()` loop `takeOrder()` and
  call each connector's `extract(key, amount, simulate)` until the amount is met. The connector
  itself loops its readers up to 8 passes (`EXTRACT_PASSES = 8`), uses `BulkItemStore.take()` for
  big stores and `IItemHandler.extractItem()` otherwise; `extractExact()` matches full stack
  identity (`ItemStack.isSameItemSameComponents`); `scan()` lists up to N stacks matching an item
  and predicate. `available()` = `extract(..., simulate=true).getCount()`.
- Energy uses the same priority orders: `NetworkView.drawEnergy()`/`drawSupply()` iterate
  `takeOrder()` (or `supplyOrder()`), `giveEnergy()` iterates `storages()`; `energyStep()` skips a
  `storeKey` already used in the same call when simulating (the set is only allocated when the
  simulate flag is true — `drawEnergy()`/`drawSupply()`).
- On insert, a connector also detects containers that accept an item but do not keep it: after
  insertion it compares `countDirect(key)` before/after; if the target kept less than it accepted it
  logs a warning and records the kind in `voiding` (`rememberVoiding()`, `voids(key)`,
  `voidingText`). The check is done on the first 20 inserts and then every 64
  (`checkVoiding()`); a kind already in `voiding` skips the count comparison from then on.
- Fluids: `NetworkView.insertFluid()` uses `fluidInsertOrder(fluid)` (preferred whitelisted fluids
  first; overflow endpoint logic) and `fillFluid()`; `NetworkView.drainFluid()` uses `takeOrder()`
  and `drainFluid()`; `insertFluid` checks `filter.acceptsFluid`, `lockedFluid`, voids overflow when
  `voidsFluidOverflowOf()` is true.
- `NetworkView.counted()` (used for counts/listing/slot usage/energy totals) is de-duplicated, see
  §1.10; insert and extract still iterate all connectors, including duplicates.

### 1.8 Sided access and the target side

- The connector always queries the target with side `facing().getOpposite()`
  (`StorageConnectorBlockEntity.handler()`/`fluidHandler()`/`energyHandler()`). It has no per-side
  configuration of its own.
- `storeKey()` adds the facing direction only when the target block entity is a
  `WorldlyContainer`; for such targets two connectors on different faces have different keys (they
  see different sides). For normal blocks (chests) `face` is null, so two connectors facing the same
  chest from any side share one key. Double chests are normalized to the lower position.
- On 1.7.10 the equivalent side argument is `facing().getOpposite()` with `ISidedInventory` for
  sided targets (suggestion). The original source itself is the authority only for the modern
  `WorldlyContainer` / capability side behaviour.

### 1.9 Reading, caching and when a foreign inventory is read again

Caches inside `StorageConnectorBlockEntity`:

- **Capabilities** (`itemCap`, `fluidCap`, `energyCap`): created with `watch(capability, serverLevel,
  target, side)` → a `BlockCapabilityCache` (NeoForge) with validity `!isRemoved()` and an empty
  listener. It is recreated when the target position/level differs (`fits()`), not every tick.
  NeoForge invalidates such a cache when the target block/block entity changes (that is the
  purpose of the cache; GUESS for the exact NeoForge internals, the mod only calls
  `getCapability()`).
- **ME / RS / QIO lookups**: `meHandler()`, `rsHandler()`, `qioHandler()` cache the result together
  with the target position and the game time; they re-query only when the position changes or
  `gameTime - lastQuery >= 20` (one second). When an ME/RS presence changes from null to non-null
  or back, `NetworkCache.invalidate(level)` is called. QIO refusal is logged once
  (`qioRefusedTold`, `SccLog.warn("storage", ...)`).
- **Readers list**: `readers()` caches the list returned by `buildReaders()` for the current game
  tick only (`readersAt == gameTime`); a new tick rebuilds it.
- **Direct-read positions**: `readDirectly()` caches the set of positions read by other connectors
  for 20 ticks, keyed by the network view and `directAt`; `addReadPositions()` contributes the
  `storagePos()` of reading, non-bridged connectors (plus the other half of a double chest).
- **`count()` index**: `index` / `itemsHere` are per-tick. When a reader list is not all
  `SccItemStore` (`allIndexed()` false), the first 16 `count()` calls in a tick scan directly
  (`countDirect()`); on the 16th+ call it builds an index map with `collect(index)` and answers
  from it (`INDEX_AFTER = 16`). `absentNow()` short-circuits zero entries within the same tick.
  `noteTaken()/noteStored()/noteAdded()` keep the index up to date on extract/insert.
  `mayHold()` builds a set of item identities present in normal slots and marks `itemsAny` if any
  `BulkItemStore` is present. `forgetKeys()` clears `index`/`itemsHere` and calls `forgetKeys()` on
  `SccItemStore` readers.
- **Read stamps / stock sweep** (`NetworkView`): `NetworkView.snapshot()` / `stockLookup()` call
  `sweepIfDue()`, which runs `sweepStock()` at most once per game tick (`snapAt != gameTime`). For
  every connector in `counted()`, `readStamp(previous)` is called first:
  - if the connector does not read (`flow.reads()` false), it has no readers;
  - `ReadStamp.matches()` compares reads flag, "partitioned" flag (filter hides), `filter.stamp()`,
    the list of readers and every `SccItemStore.version()`;
  - if a reader is not an `SccItemStore` (a foreign container), `readStamp()` returns null, so the
    connector is always re-collected in full at each sweep (`collect(items, uses)` reads every slot);
  - an unchanged `SccItemStore`-only connector skips re-reading and reuses its previous map.
  - `sweepIfDue()` also refreshes fluid contents, slot usage and fill counts; `snapshotRecent()`
    can reuse a snapshot within a caller-provided window.
- `NetworkView` itself is cached by `NetworkCache` (see §5); contents are re-read from connectors
  on demand; the view is not rebuilt every tick.
- **Interval summary**: foreign inventories are read whenever the network stock snapshot is swept
  (once per tick at most, only when some code asks for stock/snapshot); capability handlers are
  cached until the block/entity changes or the cached position is invalid; ME/RS/QIO are re-queried
  at most once per second; the readers list and count index are rebuilt at most once per tick;
  direct-read positions every 20 ticks.

### 1.10 Large storages such as drawer controllers

The source names no drawer mod, so the following are the mechanisms that apply to any foreign
"controller" container (the guide calls it "Sophisticated Storage and other chest controllers -
SCC reads the real chests behind them", `scc.guide.integrations.l.storage`).

- **Expansion to real chests**: `StorageConnectorBlockEntity.buildReaders()` first gets the normal
  `handler()` of the block in front, then calls `StorageParts.of(level, target)` (class
  `compat/StorageParts.java`). `StorageParts` reflects on the target block entity's class hierarchy
  for a public method named `getStoragePositions()` returning a `List` (method result cached per
  class in `StorageParts.CACHE`). If it returns positions other than the target, each loaded
  position is queried with `ItemHandler.BLOCK` capability with side `null`; if at least one handler
  is found, that list replaces the controller's handler for reads/writes/counts. If the original
  handler has fewer slots than the sum of the expanded chests, `complainIfShort()` logs a warning
  (message: the block reports N slots but the M chests behind it have K, so it miscounted; SCC is
  now reading directly from the chests; break and replace it so other mods see everything again).
  Note: `fluidHandler()` does not call `StorageParts`; only the item reader path does.
- **Large counts and fast paths**: counts are `long` throughout (`collect`, `count`, `slotUsage`,
  sink maps are `Map<StackKey, Long>`). Handlers implementing SCC's `BulkItemStore` interface
  (`BulkItemStore.java`: `entries()`, `takeMatching()`, default `take/count/has/keyOf/keyed`,
  `unlimited()`, `stored()`, `capacity()`, `indexed()`) are read with `keyed()` and counted with
  `count(key)` instead of per-slot loops. SCC's own `SccItemStore` and
  `SccStorageBlockEntity.Filtered` implement it. Foreign `IItemHandler`s are read slot by slot
  (`getSlots()`, `getStackInSlot()`, counts from `ItemStack.getCount()`).
- **Slot usage of foreign handlers**: `StorageConnectorBlockEntity.slotUsage()` calls
  `usageOf(handler)`. For `BulkItemStore` it uses `(stored + 63)/64` and `(capacity + 63)/64` (or
  reports unlimited as `0,0`). Otherwise it calls `CountedCapacity.of(handler)`, which reflects on
  the class for `totalItemCount()` and `maxTotalItemCount()` returning `long`, and optionally
  `maxItemTypes()` (int), `hasMaxItemTypes()` (boolean) and `keyToCountMap()` (Map). It computes
  used/total as 64-item slots; when `maxItemTypes > 0` and `(kinds / maxItemTypes) > (used / total)`
  it raises used to `ceil(total * kinds / maxItemTypes)` (capped at total). If no such probe exists
  and `getSlotLimit(0) >= 1073741823` it returns null (unknown); otherwise it counts non-empty
  slots as used and `getSlots()` as total.
- **Practical effect**: a controller that exposes the real chest positions is read chest by chest;
  a large foreign storage is counted with 64-bit counts and its slot usage is estimated by the
  reflection probes; SCC's own storage blocks get the fast `BulkItemStore` and read-stamp paths.
  The mod names of the drawers/controller are not in the source (GUESS: Functional Storage /
  Sophisticated Storage, as hinted by the guide text).

### 1.11 Two connectors on the same container, and a connector facing a block of its own network

- **De-duplication for counts (`NetworkView.once()` → `counted()`):** cached once per game tick.
  `once()` first collects the `storeKey()` of every `SccStorageBlockEntity` in `storages()` into a
  set (`sccKeys`). Then it walks connectors in priority order and keeps a connector when:
  - `storeKey()` is null → always kept; or
  - (`connector instanceof SccStorageBlockEntity` OR `!sccKeys.contains(key)`) AND the key has not
    been seen yet in this walk (`seen.add(key)`).
  `counted()` returns `storages()` when there are fewer than 2 connectors. Consequences:
  - **Two connectors facing the same chest** produce the same `StoreKey(dim, chestPos, null)`; only
    the first (higher priority/scan order) is counted in stock totals, terminal listing, slot usage
    and energy totals. Both remain in `storages()`, so insert/extract paths still walk both; since
    they point at the same container, the second sees the already changed contents and does not
    create items.
  - **A connector facing an own-network Item Storage block**: `SccStorageBlockEntity.storeKey()`
    returns `StoreKey(dim, worldPosition, null)`, the same key a connector facing that block builds.
    The connector is skipped (`!sccKeys.contains(key)` is false) and the storage block itself is
    kept. The same applies to a connector facing another `SccStorageBlockEntity` on the network.
  - Different faces of a `WorldlyContainer` have different keys (face in `StoreKey`), so they are
    both counted; a double chest normalizes to the lower half so connectors facing either half
    de-duplicate to one entry.
  - This was bug report #366 (`relatos.md`): in 1.7.0 `SccStorageBlockEntity.storeKey()` returned
    null so the connector-facing-storage pair was counted twice. The 1.7.3 source contains the fix
    (`SccStorageBlockEntity.storeKey()` returns the key; `once()` has the `sccKeys` filter).
  - `CreativeStorageBlockEntity.storeKey()` returns null (always kept, counted on its own terms);
    `EmcLinkBlockEntity.storeKey()` returns `"projecte-emc:" + owner` (de-duplicated per player).
- **Connector facing an Interface of another network**: `handler()` returns `SubnetPort.Items` /
  `SubnetPort.Fluids`. The networks are not joined: `NetworkScanner.scan()` checks
  `SubnetPort.edge(current, direction, neighbour)` before queuing a neighbour node;
  `SubnetPort.edge()` is true when one side is an `InterfaceBlockEntity` and the other side is a
  facing plain `StorageConnectorBlockEntity` (not `SccStorageBlockEntity`, not creative) or a
  facing `TransferCalculatorBlockEntity`. `SubnetPort.remote()` refuses if the target network
  already contains the connector's own position (`sites().contains(...)`), so a connector facing an
  Interface that belongs to its own network gets no remote view (the subnet handler has 0 slots,
  so `handler()` returns null) — it does not read itself in a loop.
- **Connector facing a non-container block of its own network** (cable, a bus without a compatible
  part, a terminal, etc.): there is no item/fluid/energy capability → `handler()` is null and
  `isConnected()` is false (unless the block is a cable bus whose side holds a Processing/Transfer
  Calculator part; `SccCapabilities.register()` exposes `NetworkInlet` for those parts only). The
  connector adds no storage; `NetCheck.storage()` reports `scc.netcheck.loose.head`/
  `why`/`fix` ("Storage Connector without a container"). If the whole network has no storages,
  `Diagnosis.ofNetwork()`/`NetCheck.storage()` report "No storage on the network"
  (`scc.diag.nostorage.*`).
- A connector can also point at another connector block from another network? A `StorageConnectorBlock`
  is not a capability provider, so it reads nothing (GUESS: no special case exists in the source;
  only `InterfaceBlockEntity` is special-cased).

---

## 2. Network Cable

### 2.1 Blocks, states and connection links

- `CableBlock` (`CableBlock.java`) is a `Block implements EntityBlock, SimpleWaterloggedBlock,
  FacadeFaces`. Its state has six BooleanProperties `NORTH`, `EAST`, `SOUTH`, `WEST`, `UP`, `DOWN`
  (`CableBlock.NORTH`…`DOWN`, created by `CableWiring.add()`), plus `COVERED`
  (`CableBlock.COVERED`) and `WATERLOGGED` (`Waterlog.WATERLOGGED`). Default: all links false,
  covered false, dry (`CableBlock` constructor calls `CableWiring.off()` and `Waterlog.dry()`).
  `CableBlockEntity extends NetworkBlockEntity` has no added logic (`CableBlockEntity.java`).
- Properties: `SCCRegistry.cableProps()` = hardness 1.0, resistance 3.0, `SoundType.METAL`,
  `noOcclusion`.
- **Placement** (`CableBlock.getStateForPlacement()` → `CableWiring.place()`): for every direction
  `d`, the link property for `d` is set to `CableWiring.connects(level, pos.relative(d), d)`.
- **Update** (`CableBlock.updateShape()` → `CableWiring.update()`): when a neighbour changes, the
  link property for that side is recomputed with `connects(level, neighbourPos, direction)`;
  `CableWiring.rewire()` recomputes all six after a cable/bus conversion.
- **Joining rule** `CableWiring.connects(level, neighbourPos, direction)`:
  1. If the block entity at the neighbour is **not** a `NetworkNode`:
     - if it is null, ask `NetworkProxy.coreOf(level, neighbourPos)` for a multiblock core
       (`StarForgeFrameBlock` formed frame, `MultiblockDeckBlock`, `HarvesterMirrorBlock`); if found
       and there is a node at the core position, return
       `NetworkBlockEntity.joins(blockEntityAtCurrentSide, blockEntityAtCore)`; if no core is found
       the function returns false;
     - otherwise (non-null block entity, not a node), return `ForeignLinks.active() &&
       ForeignLinks.connects(level, neighbourPos, direction)` (hooks registered by compat code).
  2. If the neighbour block entity **is** a `NetworkNode` (almost always a `NetworkBlockEntity`),
     return `NetworkBlockEntity.joins(currentBe, neighbourBe)`.
  So a cable **does not connect to chests or ordinary blocks**; it connects to network nodes and to
  registered foreign links/multiblock cores.
- **`NetworkBlockEntity.joins(a, b)`** (`NetworkBlockEntity.joins()`):
  - if both are `NetworkBlockEntity`: `a.conducts() && b.conducts()`;
  - otherwise: `true`.
  `NetworkBlockEntity.conducts()` is true by default. Overrides:
  - `CableBusBlockEntity.conducts()` = `hasCable() && super.conducts()` (a bus with `CABLE=false`
    does not conduct; its own parts still belong to the network when the bus is the scan start);
  - `ToggleBusBlockEntity.conducts()` = `!POWERED` (`ToggleBusBlockEntity.conducts()`), so an open
    toggle bus still conducts and a powered one splits the network;
  - `CableBusBlockEntity.conductsForeign()` returns `super.conducts()` (true even without cable).
  - `NetworkBlockEntity.conductsForeign()` returns `this.conducts()`; `joinsForeign(be)` is false
    only for a `NetworkBlockEntity` whose `conductsForeign()` is false. `NetworkScanner` uses
    `joinsForeign` when following `ForeignLinks.reach()` into foreign blocks.
- `CableBlock.getShape()` → `CableWiring.cableShape(state)`: one 4×4×4 core plus a 4×4×6 arm for
  every link that is true; if `COVERED` the shape is a full block. Collision uses the same shape
  (`getShape()` in modern, `getCollisionBoundingBoxFromPool`/`addCollisionBoxesToList` in
  1.7.10 — see §6). `isOpaqueCube=false` equivalent; `getLightBlock()` returns 15 when covered
  (`CableBlock.getLightBlock()`), `propagatesSkylightDown()` is false when covered.
- The cable has no colour: `CablePaint.java` is an empty final class, `NetworkTint.java` is also
  empty, and no colour property or dye handling exists in `CableBlock`, `CableBusBlock`,
  `CableWiring` or their block entities. Colour exists only for façades (the generic block colour
  of the covered block is reused; `SccClientSetup.onBlockColors`).
- **"Anchor"**: in 1.7.3 there is no anchor block or model. `SccAliases.blockAliases()` maps the old
  id `cable_anchor` to `cable`; `x/assets/scc/textures/block/cable_anchor.png`,
  `cable_anchor_plate.png` exist but no model, blockstate, Java reference or recipe uses them
  (GUESS: leftovers from an older version). The real connection detail is the **socket** model
  (§2.5), not an anchor.

### 2.2 Cable bus (`CableBusBlock`, `CableBusBlockEntity`)

- A cable bus is the same block position as a cable but can also hold up to six **parts**, one per
  face (`CableBusBlockEntity.parts[]`, `partStates[]`, `tickers[]`), plus the cable itself. There is
  no item for `cable_bus` (`SccRegistry.CABLE_BUS` is registered with `BLOCKS.register(...,
  cableProps().noLootTable())`, not through the `block()` helper that registers an item). It is
  created by placing a panel on a cable (`PanelPlacement.fromCable()`), by placing a panel in air
  (`PanelPlacement.emptyHost()` → bus with `CABLE=false`), or by migrating a legacy `CablePart`
  block (`CableBusBlock.toBus()` via `PanelMigration.migrate()`).
- State: the same six link booleans as `CableBlock`, plus `CABLE` (`CableBusBlock.CABLE`), `COVERED`
  and `WATERLOGGED`. `CableBusBlock.hasCable(state)` is `!hasProperty(CABLE) || state.CABLE`.
- `CableBusBlockEntity.part(side)`, `partState(side)`, `parts()`, `partCount()`;
  `addPart(side, state, be)`:
  - `PanelProps.inHost(partStateOf(state), hasCable())` turns the part state into a host state: it
    strips the cable link properties and `WATERLOGGED` (`partStateOf()`), then sets `NECK = hasCable
    && !FLIPPED` (`PanelProps.inHost()`);
  - stores the BE, calls `setBlockState(state)`, `attachTo(this, side)`, `setLevel(level)`,
    `clearRemoved()`, `onLoad()`, and `changedParts()` (invalidate capabilities/cache, sync).
  - `removePart(side)` clears the slot, calls `setRemoved()`, `attachTo(null, null)`,
    `changedParts()`.
  - `updatePartState(side, state)` replaces a part's state and syncs (used for `ACTIVE` glow updates).
  - `cableChanged()` recalculates `NECK` for every part after cable insert/remove and resets
    tickers (`CableBusBlockEntity.cableChanged()`).
- `CableBusBlockEntity.serverTick()` ticks every part through its block state's ticker (cached in
  `tickers[]`; a new state clears the cached ticker).
- Inserting a cable into a bare bus: right-click the bus/panel with the cable item →
  `PanelPlacement.insertCable()` → `CableBusBlock.insertCable()`: sets `CABLE=true`, clears all link
  booleans, `setOnCable(true)`, `cableChanged()`, then recomputes links with
  `CableWiring.connects()`. Removing the cable (`CableBusBlock.removeCable()`): sets `CABLE=false`,
  clears all links (`CableWiring.off`), keeps `COVERED`, `setOnCable(false)`, `cableChanged()`, plays
  `SoundEvents.WOOL_BREAK`, drops a cable item if the bus came with one (`onCable`).
  `PanelPlacement.insertCable()` plays `SoundEvents.WOOL_PLACE` when inserting the cable item.
- Shapes: `CableBusBlock.getShape()` = (`hasCable` ? core : empty) + every true link arm + for each
  part its `SccParts.partShape(part, side)`. `SccParts.partShape()` is `StorageConnectorBlock.plate(side)`
  for a connector, `monitorPlate(side)` when the part has `PanelProps.thickness()==3`, else
  `WallPanel.plate(side)`; plus `WallPanel.neck(side)` when the part's host has a cable and the part
  is not flipped. `getShape` is both visual/collision shape in modern; 1.7.10 needs AABB lists.
- Block interactions on a bus are delegated to the part hit by the crosshair:
  `CableBusBlock.useWithoutItem()` / `useItemOn()` use `SccParts.sideAt(bus, pos, hit)` →
  `partState(side).useWithoutItem(...)` / `useItemOn(...)`. Redstone output is 15 if any part state
  has `RedstoneEmitterBlock.LIT` true. `neighborChanged()` calls `ProcessingCalculatorBlockEntity.detect()`
  / `TransferCalculatorBlockEntity.wake()` for such parts.
- Breaking and dismantling: `CableBusBlock.onDestroyedByPlayer()` takes the hit part (if any) and
  returns false; otherwise if the bus has cable and parts it removes only the cable (`removeCable`)
  and returns false; mining the core/arm with no cable removes the whole block via super.
  `CableBusBlock.takePart()` drops the part (its `Block.getDrops` + `contents(part)` — crafting grid
  for a crafting terminal, bench/saw/module outputs for processing calculators) and calls
  `collapse()`. `collapse()` only acts when `partCount() <= 0`: if `onCable` was false and there is
  no façade the block is removed; if a façade exists it pops a `FacadeItem`; if a cable came with
  the bus (`onCable`) the bus becomes a plain `CableBlock` keeping the six links, `WATERLOGGED`,
  `COVERED` and the façade. (The `else` branch in `collapse()` that promotes a remaining part to
  its own block is inside the `partCount() <= 0` check and is unreachable dead code in this
  source.) `getDrops()`
  returns façade drop + cable if `onCable` + each part's drops; `getCloneItemStack()` returns the
  hit part's item or the cable item.
- Saving: `CableBusBlockEntity.saveAdditional()` stores a `"Parts"` list of compounds `{Side:int,
  State:block state, Data:block entity NBT}` (using `saveWithoutMetadata`; the network packet
  `clientTag()` sends `getUpdateTag`/`partUpdateTag` instead). `loadAdditional()` loads them with
  `BlockEntity.loadStatic()`, restores `parts/partStates/tickers`, attaches parts to the bus and
  level; on the client it requests a resync if a terminal part has no items data. `getUpdateTag()`
  and `getUpdatePacket()` include the parts so clients can render/render tickers.

### 2.3 Facades

- A façade is a block **look** on top of a cable, bus or panel. The interface is
  `FacadeFaces` (implemented by `CableBlock`, `CableBusBlock`, `StorageConnectorBlock`, wall panels,
  etc., i.e. blocks with the `COVERED` property) plus `NetworkBlockEntity.facade()`/`setFacade()`,
  `FacadeShell`, `Facades`, `FacadeItem`, `FacadeRecipe`, and on the client `FacadeBakedModel`,
  `FacadeLevelView`, `CableFacadeRenderer`, `FacadeRefresh`, `FacadeTracker`.
- `Facades.canCover(block)`: false for `EntityBlock` blocks and for the cable itself; requires the
  default state's fluid state to be empty and its shape to be a full block (checked on an empty
  world view). A simple static full block is the intended target; the guide says "any full block,
  vanilla or modded". `Facades.blockFrom(ItemStack)` extracts a block from a `BlockItem` stack.
- `FacadeItem` stores the block id in the data component `scc:facade_block` (`FacadeItem.of(block)`,
  `blockOf(stack)`); `getName()` becomes `scc.tip.facade.of` ("Looks like: %s"). `useOn()` requires
  the target block state to have `CableBlock.COVERED` and the block entity to be a
  `NetworkBlockEntity` with `facade()==null`; then calls `setFacade(block)`, plays the façade
  block's placement sound, shrinks the item unless creative, and says `scc.msg.facade.on`. Errors:
  `scc.msg.facade.noblock` (not a full block), `scc.msg.facade.nocable` (no covered block),
  `scc.msg.facade.already` (already has façade).
- `NetworkBlockEntity.setFacade(block)`:
  - if the BE is hosted (`host != null`), it delegates to `host.setFacade(block)` (the bus stores the
    façade for the whole block);
  - else stores `facadeBlock`/`facadeId` (registry id string, saved in NBT under `"Facade"`),
    sets `COVERED=true` on the block state when it has that property, and `sync()`s.
  `loadFacade()` restores from `"Facade"` on the client and triggers `requestModelDataUpdate()` and
  `FacadeTracker`/`FacadeRefresh`; `copySettings()` removes `Facade`, `OnCable`, `Anchors` so a
  settings copy does not copy the façade.
- While covered:
  - collision/selection shape is a full block (`FacadeShell.shape()` returns `Shapes.block()`,
    `FacadeShell.lightBlock()` returns 15, `FacadeShell.skylight()` false, `FacadeShell.occlusion()`
    full block; `FacadeShell.appearance()` returns the façade block's default state);
  - the block's model is replaced by the façade block's model on the client (`FacadeBakedModel`),
    with the façade's model data computed through `FacadeLevelView`; face culling uses the façade's
    `skipRendering`; `FacadeFaces.hidesNeighborFace()` makes neighbouring blocks hide faces when the
    façade is a full occluding shape;
  - non-flipped panels on the same block still render on top of the façade
    (`CableBusModel.panelsOnFacade()`), lifted by `0.03125` and scaled slightly so a rim shows;
  - block colour tint is taken from the façade block's colour handler (`SccClientSetup` block colour
    event);
  - if the player holds a `WrenchItem` in either hand (`FacadeBakedModel.xray()`), the façade model
    is hidden and `CableFacadeRenderer` draws only a coloured outline, so the cable/panel underneath
    can be seen.
- Drops: `Facades.addFacadeDrop()` adds `FacadeItem.of(facade)` to the block's drops (used by
  `CableBlock.getDrops()`, `CableBusBlock.getDrops()`, `WallPanel.addDrops()` and
  `StorageConnectorBlock.getDrops()`). `WrenchItem.dismantle()` removes an existing façade first
  (`setFacade(null)`, gives the façade item, plays `SoundEvents.ITEM_FRAME_REMOVE_ITEM`, says
  `scc.msg.wrench.facade`). `FacadeRecipe` (`scc:facade`): 3×3 cross of four iron nuggets around a
  full block → 4 façades of that block; iron nuggets around an empty middle → 4 blank façades; a
  blank façade plus any full block (shapeless 2-ingredient) → one façade of that block.

### 2.4 Sockets (the connection detail on cable ends)

`client/CableSocketModel.java` is a client-only baked model wrapper (applied by
`SccClientSetup.onModifyBakingResult()` to every block with a `COVERED` property; for cable states it
wraps with `CableSocketModel`). It adds/alters quads but not collision or state:

- `straightAxis()`: if a cable has exactly two links, they are opposite, and both neighbours are
  `CableBlock` blocks, it replaces the cable's normal core/arms with two 8-pixel cable segments along
  that axis (`bakeStraight()`), so a straight run looks like one continuous tube.
- Otherwise, for each linked side, `socketFor(neighborState, oppositeDirection)` measures the
  neighbour block's baked model (only if the block id namespace is `scc`, not covered): it finds
  quads on the facing side that form a hole around the 6–10 pixel centre and returns a code with
  the hole depth (0.25–8 px) and half-width/half-height (up to 3 px). `bake()` draws a `cable_socket`
  texture "plug" (and a bit of `cable`) at the end of the arm, sized/positioned by that code. This
  makes cable ends visibly enter a machine's port. The same geometry is drawn by `DesignPreview`
  for the design brush (references to `cable_socket`).
- `cable_anchor` has no role here; see §2.1.

---

## 3. Calculator Controller

### 3.1 Block and when it is needed

- `CalculatorControllerBlock extends Block implements EntityBlock, FacadeFaces`
  (`CalculatorControllerBlock.java`); the BE is `CalculatorControllerBlockEntity extends
  NetworkBlockEntity` (`CalculatorControllerBlockEntity.java`), block entity type
  `SCCRegistry.CALCULATOR_CONTROLLER_BE`. Block properties are `SCCRegistry.deviceProps()` (hardness
  2.0, resistance 6.0, metal sound). The only block state property is `NetworkBlockEntity.ACTIVE`
  (boolean, default false); there is no facing. `setPlacedBy()` stores owner UUID/name on the BE
  (`setOwner()`); `useWithoutItem()` opens `CalculatorControllerMenu` (title
  `scc.gui.controller.title`).
- The controller ticks on the server (`CalculatorControllerBlock.getTicker()` →
  `CalculatorControllerBlockEntity.serverTick()`).
- **When it is needed** — server setting `requireController` (`SccServerConfig`, default `true`):
  `NetworkScanner.checkPower(view)` marks a network offline with reason `"nocontroller"` when
  `requireController` is true and `view.controllers()` is empty. If `power` is false (`/scc power
  off`), the network is online regardless of controllers (unless `requireController` still requires
  one). If `power` is true, a network needs at least one **online** controller: with no controllers
  the reason is still `"nocontroller"`, with controllers but none online `"nopower"`
  (`NetworkScanner.checkPower()`). Note the quirk: with `power=true` and `requireController=false`,
  an empty controller list still falls into the last branch and gets `"nocontroller"`; only
  `power=false, requireController=false` lets a controller-less network stay online.
- The offline reasons are shown by `SccPower.warnIfOffline()` with messages
  `scc.msg.network.nocontroller` ("This network has no Calculator Controller - nothing works without
  one.") and `scc.msg.network.nopower` ("The network is out of power. Feed FE into the Calculator
  Controller."). `NetworkView.ifOnline()` makes typed lists (`storages()`, `terminals()`,
  `processors()`, `crafters()`, `gooey`, `transformers`, `accelerators`) empty while offline;
  `NetworkView.online()` is `offline.isEmpty()`. `NetworkScanner.checkPower()` runs at the end of
  every scan and again on every `NetworkCache.view()` cache hit, so config changes apply even to
  cached views.

### 3.2 Energy buffer and per-second bill

Server settings (`SccServerConfig.settings()`; defaults in `SccServerConfig` fields; saved in
`config/scc-server.json`):

| Setting | Default | Range / meaning |
|---|---|---|
| `power` | `true` | Networks need FE; `/scc power on|off` (the generic setting command) flips it. When false, `checkPower` leaves the network online once `requireController` is satisfied and controller `online()` is true; `bill()` does not charge. |
| `requireController` | `true` | Every network needs a controller (see §3.1). |
| `controllerCapacity` | `4000000` (4,000,000 FE) | Controller internal buffer capacity; min 1000, max 100000000. |
| `controllerTransfer` | `100000` (100,000 FE/t) | Maximum FE per tick that can flow **into** the controller buffer from network storage; min 1, max 10000000. (It also caps the external `EnergyStorage` receive rate of the buffer; `Buffer` uses it as `maxReceive`.) |
| `powerFactor` | `100` | Percent multiplier on every cost; 100 = normal, 0 = free; range 0..10000. |

- **Cost table** (`SccPower.rawCost(BlockEntity)` and `SccPower.costOf()`): costs are in
  **hundredths of FE per tick**; `SccPower.costOf()` multiplies by `powerFactor/100` with integer
  truncation; `SccPower.toFe()` divides by 100 rounding up and `SccPower.format()` shows "FE/t".
  For the blocks of this document (`SccPower.rawCost()`):
  - `CalculatorControllerBlockEntity` → 0
  - `CableBlockEntity` → 10 (0.10 FE/t) and `CableBusBlockEntity` → 10 (0.10 FE/t)
  - `StorageConnectorBlockEntity` → 50 (0.50 FE/t; `SccStorageBlockEntity` extends it, so own
    storages cost the same)
  - `TerminalBlockEntity` → 100 (1.00 FE/t); crafting terminal → 150; most other network nodes fall
    back to `NetworkNode ? 50 : 0`; `CalculatorMonitorBlockEntity` and `RedstoneEmitterBlockEntity`
    → 50; full table in `SccPower.rawCost()` and in `docs/research/commands.md` §2.
  `ratePerTick` in the controller is the sum of these hundredths over all network sites, so
  `ratePerTick / 100` is FE/t.
- **Buffer** (`CalculatorControllerBlockEntity.Buffer extends EnergyStorage`): capacity
  `controllerCapacity`, max receive `controllerTransfer`, max extract 0. `newBuffer(owner, stored)`
  creates it from current config; `loadAdditional()` reads `energy`; `Buffer` methods:
  `receiveEnergy()` (records `ledger.fed("controller", n)`), `receiveInternal()` (used by
  `acceptFromNetwork()`), `consume(n)` (removes up to n, returns removed), `room()`,
  `refill(n)`. Its `EnergyStorage` capability is registered on the controller block entity
  (`SccCapabilities.register()`), so cables/generators can push FE into the controller directly.
  `spareEnergy(amount, simulate)` lets other network consumers draw from the controller buffer
  above a reserve of `max(capacity/10, ratePerTick * 20 * 60 / 100)` (10% capacity or 60 seconds of
  the current rate) (`NetworkView.drawPowerRaw()` uses this after storage connectors).
- **Tick and bill** (`CalculatorControllerBlockEntity.serverTick()` / `bill()`):
  - `serverTick()`: when `online()` and `random.nextInt(140)==0`, `SccSparks.idle()`; every 20 ticks
    (`gameTime % 20 == 0`) calls `bill()`. `BILL_EVERY = 20`; all controllers bill on the same game
    tick in arbitrary block-entity tick order.
  - `bill()`: if config `controllerCapacity` differs from the buffer capacity, replaces the buffer
    keeping the stored amount. Gets `view = network()` (the cached scan). If the `NetworkView`
    object or `powerFactor` changed since last time, calls `recount(view)`: walks every site of the
    view, adds bus parts, tallies `SccPower.costOf` into `fullRate`/`ratePerTick`, `groupCost` per
    `SccPowerGrid.groupOf()` group, `groupCount`, `nodeCount`, a sorted `breakdown` string, upgrade
    survey and asleep text. Then `stepUpgrade()`, standing orders every 40 ticks (`orders.tick`),
    `stockWatch.tick()`, `StockHistory.tick()`.
  - Orders the controllers: `view.controllers()` was sorted by `NetworkView.sortControllers()`:
    dimension id string, then `blockPos.asLong()`. The **leader** is `controllers.get(0)` (or this
    controller if the list is empty). A non-leader with a live leader sets `leadAt = leadText(leader)`
    (coordinates, plus dimension id if different), `ratePerTick=0`, `carry=0`, `misses=0`,
    `online = leader.online`, and only `publish()`es — it does not charge.
  - The leader sets `ratePerTick` to the sum of `groupCost` for groups that are not shed
    (`ledger.isShed(group)`). If `power` config is false: `online=true`, `misses=0`, `carry=0`,
    `closeSecond(...)`, publish.
  - Otherwise `carry += ratePerTick * 20` (hundredths over one second), `need = min(Integer.MAX_VALUE,
    carry / 100)` (whole FE this second). If `need <= 0`: online, `misses=0`,
    `refillFromStorages()`, `closeSecond(0,...)`, publish.
  - If `need > 0`: `paid = energy.consume(need)` from its own buffer; if short, draws the rest from
    network energy storage with `view.drawSupply(need - paid, false)` (energy behind Storage
    Connectors, in take/supply order); if still short, loops all `view.controllers()` and calls
    `energy.consume(need - paid)` on each other controller's buffer. If `paid >= need`: `carry -=
    paid*100`, `online=true`, `misses=0`. Otherwise `carry = min(carry - paid*100, ratePerTick*20*3)`
    and `misses++`; at `misses >= 3` it sets `online=false` (three failed one-second bills ≈ 3
    seconds). Then `refillFromStorages(view, config)`: `want = min(room, controllerTransfer * 20)`
    per second; `drawn = view.drawSupply(want, false)`; refill the controller buffer up to room and
    give back any excess; update `netStored`; mark changed. Finally `closeSecond(view, paid,
    paid < need, true)`: updates `PowerLedger` (generation/use history, shed decisions) and, if
    this is the leader (or no controllers), applies `view.setShed(ledger.shed())`, then `publish()`
    (syncs to clients if energy, rate, node count, online, breakdown, upgrade info, net energy,
    ledger signature or `leadAt` changed). `publish()` also calls `showRunning()`, which sets the
    block state `ACTIVE = online()` (this selects the active controller model/animation).
  - `online()` returns `!config.power || this.online` (`CalculatorControllerBlockEntity.online()`).
  - NBT saved: `energy`, `rate`, `netfe`, `netmax`, `nodes`, `online` (missing on load means true),
    `leadat`, `breakdown`, `upsurvey`, `asleep`, upgrade fields, `fullrate`, compress mode, order
    timeout, ledger, orders, recipe rules, order book, stock watch, owner/rights/teams.
- Energy flow directions: the controller only takes FE in (buffer `maxExtract=0`; the block entity
  emits no FE). `NetworkView.energyStored()`/`energyCapacity()` sum `energyStored()`/
  `energyCapacity()` over `counted()` storage connectors (so Energy Storage blocks or batteries
  behind connectors count as network energy); `NetworkView.drawSupply()`/`giveEnergy()` move energy
  through connector capabilities.

### 3.3 Online / offline and its causes

- Reasons: `"nocontroller"` (need a controller) and `"nopower"` (controllers exist but none is
  online), or `""` = online (`NetworkScanner.checkPower()`, `NetworkView.setOffline()`).
  `NetworkView.setOffline()` clears value memos when the reason changes. `checkPower()` is run at the
  end of `NetworkScanner.scan()` and on every `NetworkCache.view()` hit.
- A controller starts `online = true` (`CalculatorControllerBlockEntity` field; NBT default true)
  and goes offline after 3 consecutive underpaid bills (`bill()` `misses >= 3`). It returns online
  on the next bill that is paid in full or has `need <= 0`, or when `power=false`.
- While offline, `NetworkView.online()` is false; typed network lists are empty via `ifOnline()`
  (storage connectors, terminals, processors, crafters, etc.), so a terminal cannot list or take
  anything and the terminal/other blocks show the offline message (`SccPower.warnIfOffline()`).
  The controller's own window still opens (`controllers()` is not filtered), showing
  `scc.gui.controller.running` / `scc.gui.controller.stopped` / `scc.gui.controller.nopowermode` /
  `scc.gui.controller.off` and the reason via `view.offlineReason()`. `ControllerProvider` (Jade)
  shows energy, storage, draw, generation, shed groups and `leadAt` (`scc.jade.controller.*`).
- `NetworkScanner.checkPower()` sets `offline` based on current config and controller `online()`
  flags; a controller's `online` flag changes only inside its `bill()`; a stale view is corrected by
  `checkPower()` on the next cache hit.

### 3.4 More than one controller

- Multiple controllers in the same network are allowed and common when a wireless receiver joins
  two networks (guide `scc.guide.controller` and issue #130). `NetworkView.sortControllers()` orders
  them deterministically (dimension string, then position). Only `controllers.get(0)` is the
  leader: it pays the bill and maintains `ratePerTick`, `carry`, `misses`. The others rest:
  `leadAt` shows the leader's coordinates (plus dimension if different), their `ratePerTick` is 0,
  they copy the leader's `online` value, and their windows show "Resting - the controller at ... runs
  this network" (`scc.gui.controller.idle`, `idle.tip`); their buffers still help pay a shortfall
  (the leader's `bill()` consumes from every controller buffer). The non-leader branch of `bill()`
  returns before `stepUpgrade()`, `orders.tick()`, `stockWatch.tick()`, `StockHistory.tick()`,
  `FactoryLog.tick()` and `AutoCompress.tick()`, so those ticks run only on the leader. The window
  tip says that a resting controller's rules keep working; the source keeps its `orders`/`RecipeRules`
  objects and still accepts `applyRule()`/recipe-rule packets on any controller, but how those rules
  take effect across controllers was not traced (see §10).
- `NetCheck` reports extra controllers (`scc.netcheck.controllers.head/why/fix`: only the first
  leads; the others add nothing and their settings are ignored; remove them or split the network).
  `SccPowerGrid.ledger(view)` always asks the first controller (`controllers.get(0)`). The guide's
  workaround for keeping two networks apart: put a chest between them — a Transfer Calculator of
  one fills it and a Storage Connector of the other reads it (`scc.gui.controller.idle.tip`,
  `scc.guide.storage.subnet*`).
- Controller NBT stores `leadat` and each controller's own `online`; a non-leader's saved `online`
  is overwritten from the leader at the next `bill()`.

### 3.5 Settings and UI that change the controller

- **Server settings** (`SccServerConfig.settings()`): `power`, `requireController`,
  `controllerCapacity`, `controllerTransfer`, `powerFactor` (table above). `/scc power on|off`,
  `/scc <setting> <value>` and `/scc reloadconfig` invalidate the network cache
  (`SccCommands.set()/reloadConfig()` call `NetworkCache.invalidate()`); `StorageTier.reloadLimits()`
  is also called from `SccServerConfig.changed()`. `controllerCapacity` changes are picked up on the
  next `bill()` by replacing the buffer; `controllerTransfer` is read during each
  `refillFromStorages()`; `powerFactor` triggers `recount()` when changed; `power` and
  `requireController` are re-evaluated by `checkPower()` on the next view/scan.
- **Controller screen** (`client/screen/CalculatorControllerScreen.java`): tabs Blocks, Map, Power,
  Rules, Recipes (`scc.gui.controller.tab.*`). Top area shows status and tier upgrade controls
  (upgrade targets from `SccTier`: Basic, Red Dwarf, Yellow Star, Blue Giant, Neutron Star,
  Singularity; clicking a tier opens a confirmation with block/stone counts). Rail buttons:
  - Power tab (`ControllerPowerPanel`): generation vs use, a 96-sample history sampled every 250
    ticks (`PowerLedger.HISTORY = 96`, `SAMPLE_TICKS = 250`), drawn by `renderChart()` with
    `-24h`, `-12h`, `now` axis labels and a tooltip showing stored %, generation and use; consumer
    groups with
    base/draw and shed state, "Load shedding" toggle (`applyPower("on"/"off")`),
    "Default order" (`applyPower("reset")`), per-group up/down arrows (`applyPower("up:<group>")` /
    `"down:<group>"` → `PowerLedger.move()`), and `scc.gui.power.order.tip`: on shortage groups are
    switched off from rank 1; core groups never go off. Default order:
    harvesters → distributor → charging → export → forge → accelerators → machines → crafters
    (`SccPowerGrid` static init, `defaultOrder()`); cables/storage/terminals/wireless/logistics/
    other/defense are not sheddable. The panel shows "Power mode is off" when `power=false`.
  - Rules tab: standing orders (`applyRule`), auto-compress toggle (`applyCompress`, modes 0..3:
    Off, everything up to highest tier, keep 64 lower, keep 256 lower; `scc.gui.compress.*`),
    order patience/timeout (`applyOrderTimeout`, key `scc.gui.controller.timeout`).
  - Recipes tab: recipe rules (`applyRecipeRule`, `RecipeRules`); Blocks tab lists connected blocks
    with counts/costs; Map tab opens Constellation View.
  - Upgrade controls: `ControllerUpgradePayload` → `startUpgrade()`/`setUpgradeTarget()`; upgrades
    swap blocks/stones tier by tier (`TierUpgrades.swap`/`swapPart`) keeping settings and facades.
- The controller menu supports a **remote view** opened through a wireless terminal
  (`CalculatorControllerMenu.remote()`/`remoteOpen()`, `keep()` adds a chunk ticket with ticket type
  `KEEP` and `WirelessAccess.stillValid()`); `broadcastChanges()` resends the controller's update tag
  every 20 ticks to a remote viewer. Normal `stillValid()` is distance ≤ 8 blocks.
- `ControllerConfigPayload.handle()` checks security rights: standing rules need `Right.ORDER`,
  `power`, `compress` and `timeout` need `Right.BUILD`, then calls the corresponding apply method.
  The menu's open title uses `SccLabels.title()` (custom label possible).

---

## 4. Item Storage and tiers

### 4.1 Blocks and storage tiers

- The blocks are `SccStorageBlock` instances (`SccStorageBlock.java`) with a `StorageTier` and a
  `Kind` (`SccStorageBlock.Kind`: ITEM, FLUID, ENERGY, CHEMICAL, SOURCE, SOUL). For items the ids
  are `item_storage` (Basic) and `item_storage_red_dwarf`, `item_storage_yellow_star`,
  `item_storage_blue_giant`, `item_storage_neutron_star`, `item_storage_singularity`
  (`SccRegistry.ITEM_STORAGES` loop + `StorageTier.blockName()`); block and item names are
  `block.scc.item_storage*` in `x/assets/scc/lang/en_us.json`/`pt_br.json`. The block entity is
  `SccStorageBlockEntity extends StorageConnectorBlockEntity` (`SccStorageBlockEntity.java`).
- Properties: `SCCRegistry.deviceProps()` (hardness 2.0, resistance 6.0, metal sound), so it is a
  normal full block; block state has `SccStorageBlock.FILL` (integer 0..4, default 0
  `SccStorageBlock` constructor). It is a `NetworkBlockEntity`/`NetworkNode` and a
  `FacadeFaces` block, and is its own storage connector (not a panel/`CablePart`): `handler()` returns
  its own `SccItemStore` for ITEM kind, `storagePos()` returns its own position, `buildReaders()`
  returns a single-element list of its own handler, and `isConnected()` is always true.
- **Tier table** (`StorageTier` enum constants, built-in defaults; overridden by server config
  through `StorageTier.reloadLimits()` reading `SccServerConfig.tiered("storageItems", tier)` etc.
  where 0 or less means unlimited/−1):

| Tier | id | Item capacity (items) | Fluid tanks × mB | Energy FE | Chemical mB/tank | Source | Souls |
|---|---|---|---|---|---|---|---|
| Basic | `basic` | 4,000 | 4 × 4,000 | 1,000,000 | 64,000 | 40,000 | 5,000 |
| Red Dwarf | `red_dwarf` | 16,000 | 6 × 8,000 | 4,000,000 | 256,000 | 160,000 | 20,000 |
| Yellow Star | `yellow_star` | 64,000 | 8 × 16,000 | 16,000,000 | 1,000,000 | 640,000 | 80,000 |
| Blue Giant | `blue_giant` | 256,000 | 10 × 32,000 | 64,000,000 | 4,000,000 | 2,560,000 | 320,000 |
| Neutron Star | `neutron_star` | 1,000,000 | 12 × 64,000 | 256,000,000 | 16,000,000 | 10,240,000 | 1,280,000 |
| Singularity | `singularity` | unlimited (−1) | unlimited | unlimited | unlimited | unlimited | unlimited |

  (`StorageTier` constructor arguments and `builtInSouls()`; server config fields
  `storageItemsBasic` … `storageSoulsSingularity` in `SccServerConfig`, defaults in
  `SccServerConfig` fields; the in-code enum keeps `singularity` as −1 so `unlimited(kind)` is true.)
  `StorageTier.total(kind)` returns capacity or −1; `StorageTier.next()`, `blockName()`, `tier()`
  map to `SccTier` for upgrades. Story: the guide `scc.guide.storage.owntiers` says "Counted in
  items, not in slots — one sword costs one, sixty-four ingots cost sixty-four: 4,000 items, then
  16,000, 64,000, 256,000, 1,000,000 — and Singularity, which has no limit at all."
- Only `SccStorageBlock.Kind.ITEM` is described in detail here; the other kinds share the
  class and screen (fluid: tanks, energy: long FE, chemical: per-tank values, source/soul: single
  pool). For Fluid Storage, each fluid takes a tank (`SccFluidStore(tanks, perTank)`) — this is what
  issue #234 called a "type limit" (`relatos.md`).

### 4.2 Capacity, number of types, slots

- **Item capacity is a total item count**, not a slot count: `SccItemStore.capacity` is set from
  `StorageTier.items()` (or is −1/`unlimited()`); `stored` is the sum of `ItemStack` counts; room is
  `capacity - stored`. Capacity and stored are `long`; the store caps one entry at
  `Integer.MAX_VALUE` (`add()` uses `Math.min(amount, Integer.MAX_VALUE - existing.getCount())`).
- **Number of types**: the item store has no fixed type limit. `SccItemStore.content` is a list of
  `ItemStack` entries; there is one entry per distinct item identity (item + data components;
  `addEntry()`, `exact` map keyed by `ItemStack.isSameItemSameComponents`, and `byItem` map per
  item). `types()` returns `content.size()`. In the worst case one item per entry, so the number of
  entries is bounded only by capacity. `SccItemStore.summary(limit)` returns the top `limit` entries
  by count; its cache is rebuilt when the limit changes, immediately on a version change for the
  unlimited summary, and otherwise at most once per second (`SUMMARY_REFRESH = 1_000_000_000L` ns)
  for UI/Jade.
- The only per-kind number is used by the connector's "One slot per kind" void mode:
  `SccStorageBlockEntity.kindSlotSize()` for ITEM = `max(1, items / max(1, tanks))`:
  1,000 (Basic), 2,666 (Red Dwarf), 8,000 (Yellow Star), 25,600 (Blue Giant), 83,333 (Neutron Star);
  0 for Singularity (so `supportsVoidPerKind()` returns false for unlimited item storage).
  In that mode `kindSlotFull()` reports full when `countOf(stack) + incoming >= kindSlotSize` and
  the connector voids the excess (`StorageConnectorBlockEntity.insert()`, `SccStorageBlockEntity.
  kindSlotFull()`).
- Slots as seen by item handlers: `SccItemStore.getSlots()` = `content.size() + (room() > 0 ? 1 : 0)`;
  `getStackInSlot()` returns the entry (or empty for the extra slot); `getSlotLimit()` returns the
  entry's count + room (empty slot: `min(64, room)`); `insertItem()` adds to the matching entry or
  creates one, respecting capacity and `kindRoom()`; `extractItem()` takes up to `min(amount,
  maxStackSize, count)` (so one call extracts at most one normal stack — 64);
  `takeMatching()`/`take()` can return larger amounts (used by `BulkItemStore` paths).
  **Port note**: this relies on modern `ItemStack` counts; in 1.7.10 `stackSize` is an `int` too,
  but many mods and vanilla routines assume ≤ 64 — keep long counts internally and split into
  normal stacks at boundaries (suggestion).
- Comparators: `SccStorageBlock.getAnalogOutputSignal()` returns 0 if empty, 1 if capacity
  unlimited and used > 0, else `clamp(1..15, used * 15 / total)` via `fillUsed()/fillTotal()`
  (computed in `SccStorageBlockEntity.recomputeFill()` once per 20 ticks per block, offset by
  `blockPos.asLong() & 15` — `serverTick()`); the block's `FILL` state changes with
  `SccStorageBlock.fillLevel(used, total)`: 0 if used ≤ 0; 1 if total ≤ 0 (unlimited); else
  `clamp(1..4, ceil(used * 4 / total))` (`SccStorageBlock.fillLevel()`, `showFill()`).

### 4.3 How items are saved

- The item log is `SccItemStore.save(Provider)`: it builds a compound `{entries:[{n:<count>,
  it:<item stack NBT with count 1>}, ...]}`. Unreadable entries (missing mod or changed item data)
  are kept unchanged in the same list (`unreadable`) and a warning is logged on load
  (`SccItemStore.load()`). `saveOne()` tries to repair component references from the client
  registry tables (`StackKey.patchInSet()`) and falls back to a plain item / `{id, count}` if saving
  throws (`SccItemStore.saveOne()`).
- `load()` reads `entries` (`n` defaulting/at least 1, `it` parsed with `ItemStack.parseOptional()`)
  and also reads an older `entries`/`items` list format (`items` list of `{it}` stacks with count)
  for backwards compatibility; it clears all maps/lists first and rebuilds `byItem`, `exact`,
  `stored`. Counts are added with `add()` (merging same item+components).
- `SccStorageBlockEntity.saveAdditional()` writes the store under the key `"store"` (via
  `saveStore()` switching on `kind()`), plus `fillUsed`/`fillTotal`; `loadAdditional()` reads
  `"store"` and the fill values. `getUpdateTag()` (client sync packet) sets `forClient=true` so the
  store is **not** sent to clients (`saveAdditional()` skips `saveStore()`; `getUpdateTag()` also
  removes `"store"`). `copySettings()` removes `"store"` so copying settings does not copy contents.
  The filter/priority/flow/lock/void fields are saved by the inherited
  `StorageConnectorBlockEntity.saveAdditional()`.
- In 1.7.10, `ItemStack` has no data components: item identity is item + damage + `NBTTagCompound`
  (the port's `ItemKey` already does this), and the stored form would be a list tag with `n` and the
  item stack NBT (equivalent; suggestion).

### 4.4 What happens when it is broken (or upgraded)

- `SccStorageBlock.getDrops()` runs the normal loot drop (the block item, copy of custom name) and
  then, if the block entity exists and `!emptyStore()`, calls `saveStore()` into a new compound and
  applies it to the dropped `ItemStack` with `BlockItem.setBlockEntityData()` — i.e. **the contents
  travel inside the dropped item**, like a shulker box. An empty storage drops a plain item. The
  guide says this is required because the top tiers hold tens of thousands of stacks
  (`scc.guide.storage.owncarry`). The dropped tag contains only the store (`"store"`), not the
  connector settings (priority, filter, flow, lock, void), which are not part of `saveStore()`.
  On placement, the block item's block-entity data is applied to the new `SccStorageBlockEntity` and
  `loadAdditional()` reads the store.
- `emptyStore()` checks the actual store for the kind (for ITEM: `items == null || items.stored()==0
  && !items.hasUnreadable()`; unreadable entries count as not empty so they are not lost).
- `SccStorageBlock` has no `onRemove()` override and no contents are popped on break (they are in the
  item); the block's `FILL` state is not saved in the item and is recomputed by `serverTick()`.
- **Upgrading in a crafting grid** uses `StorageUpgradeRecipe extends ShapedRecipe`
  (`StorageUpgradeRecipe.java`): `assemble()` copies the `BLOCK_ENTITY_DATA` component from any
  `SccStorageBlock` input stack to the output (so a tier upgrade keeps the contents). In 1.7.10 this
  becomes a custom `IRecipe`/shaped recipe copying the input item's NBT (`"store"`) to the result.
  The Star Forge recipes for higher tiers (`data/scc/recipe/forging/item_storage_*.json`) only take
  an item + star matter and produce the next item; keeping contents through the Star Forge would
  need the same NBT carry (GUESS whether the Star Forge does it; the crafting recipe explicitly
  does). The controller's network upgrade (`TierUpgrades.swap`) copies the whole block entity tag and
  settings when replacing a placed storage block, so placed-tier upgrades keep contents
  (`TierUpgrades.swap()`, `TierUpgradeItem.carryOver()`).
- Breaking by wrench uses the same `getDrops()` (`WrenchItem.dismantle()`), so contents are kept.

---

## 5. NetworkScanner and NetworkCache

### 5.1 What a scan does, and in what order

`NetworkScanner.scan(Level level, BlockPos start)` (`NetworkScanner.java`) is a breadth-first walk
using `ArrayDeque<NetworkView.Site>` and a `HashSet<NetworkView.Site>` of visited sites:

0. The start `Site(level, start.immutable())` is added to both the queue and visited.
1. Loop while the queue is non-empty:
   - if `visited.size() > 4096`, call `view.setTruncated()` and break (see §5.2);
   - poll a `Site(level, pos)` (FIFO, so BFS);
   - if `!level.isLoaded(pos)` → skip (it was stored as visited when queued; nothing added);
   - if `level.getBlockEntity(pos)` is a `NetworkNode`:
     1. `view.addNode(level, pos)` (adds to `nodes`/`sites`);
     2. `addTyped(view, be)`: adds to typed lists in this order of tests: `StorageConnectorBlockEntity`
        → storages, `CalculationCrafterBlockEntity` → crafters, `ProcessingCalculatorBlockEntity` →
        processors, `TerminalBlockEntity` → terminals, `JustGooeyCalculatorBlockEntity`,
        `JustTransformationCalculatorBlockEntity`, `CalculatorControllerBlockEntity` →
        controllers, `JobAcceleratorBlockEntity`. (Other nodes are in `nodes`/`sites` but not in
        typed lists.)
     3. if the BE is a `CableBusBlockEntity`, every one of its `parts()` is passed to `addTyped` too
        (so a storage connector/terminal/processor sitting in the bus belongs to the view);
     4. `NetworkProxy.addParts(view, be)` (for a StarForge core it adds its internal
        `netProcessor`);
     5. for each `memberPos` in `NetworkProxy.members(level, pos, be)` (multiblock expansions:
        Sky Harvester `size>1`, `Multiblock.Core`, StarForge/StellarCradle 3×3 ring): for each of the
        six `Direction.values()`, if the neighbour is not the current pos, is loaded, its BE is a
        `NetworkNode`, and `NetworkBlockEntity.joins(be, neighbourBe)` is true, add that site to
        visited/queue if new. (For ordinary single-block nodes `members()` returns an empty list, so
        this member-neighbour loop is a no-op; the direct-neighbour loop below is the normal
        connection path.)
     6. if the BE is a `WirelessTransmitterBlockEntity`: for every `Endpoint` in `knownReceivers()`,
        if the endpoint's chunk is not loaded (`loaded(level, endpoint.dim, endpoint.pos)` uses
        `ServerLevel.isLoaded`) → `view.addAsleep(..., "rx", ...)`; else `resolveReceiver()` checks
        the receiver BE, that its link points back to this transmitter and dimension, and
        `transmitter.reaches(endpoint)`; if valid, add the receiver site to visited/queue.
        If the BE is a `WirelessReceiverBlockEntity`: if its `transmitter()` exists (and has a level),
        add the transmitter's site to visited/queue; else if its state is `ASLEEP` with link
        dimension/position → `view.addAsleep(..., "tx", ...)`.
     7. for each of the six directions `d` from `pos`:
        - if the neighbour position is **not loaded**: if `cableTowards(level, pos, d)` (the current
          block is a `CableBlock` and its link property for `d` is true), add
          `view.addAsleep(level.dimension(), neighbourPos, "cable", level, pos)`; continue;
        - if the neighbour BE is **not** a `NetworkNode`:
          - if the neighbour BE is null, resolve `NetworkProxy.coreOf(level, neighbourPos)`
            (`HarvesterMirrorBlock` → GreatHarvester core; `MultiblockDeckBlock` → Multiblock core;
            formed `StarForgeFrameBlock` → adjacent StarForge/StellarCradle core). If a core is
            found and is loaded and its BE is a node and `joins(current, core)` → add the **core**
            site to visited/queue.
          - else if `ForeignLinks.active()` and `joinsForeign(current)`: call
            `ForeignLinks.reach(level, neighbourPos, d, sideSeen, callback)`; the callback queues
            any loaded node site found by registered foreign links that also `joinsForeign()`.
        - else if `NetworkBlockEntity.joins(current, neighbour)`, `!SubnetPort.edge(current, d,
          neighbour)` and the site is new → add the neighbour site to visited/queue. (The
          `SubnetPort.edge()` check prevents an Interface and a facing Storage Connector/Transfer
          Calculator from joining two networks; see §1.11.)
2. After the walk: `view.sortControllers()` (dimension id string, then `blockPos.asLong()`), then
   `checkPower(view)` (sets the offline reason; §3.1), return the view.

- `Direction.values()` in this code base is the six game directions; in 1.7.10 the equivalent is
  `ForgeDirection` over its six valid sides (suggestion; the exact iteration order only affects
  visit order, not the resulting set of nodes).
- `joins()` for two nodes requires both `conducts()`; see §2.1. The scanner adds every node whose
  BE implements `NetworkNode`; all `NetworkBlockEntity` instances are `NetworkNode`.
- `addAsleep()` (`NetworkView.addAsleep`) de-duplicates spots by dimension + chunk coordinates
  (`x>>4`, `z>>4`) and keeps at most 64 entries; it stores `GlobalPos` entries and `AsleepAreas.Spot`
  records (the latter include the origin kind/dimension/pos/block id for the UI). `AsleepAreas`
  renders the human-readable list for the controller/terminal.
- `NetworkScanner.isNode(level, pos)` is a small helper (`getBlockEntity(pos) instanceof NetworkNode`).
- The scanner is also used on the client: `NetworkCache.view()` calls `NetworkScanner.scan()`
  directly on the client (`level.isSideClientSide()` branch). The `getServer()`-based
  `loaded(level, dim, pos)` for wireless endpoints returns false when `getServer()` is null
  (client), so wireless receivers look asleep in client-side scans (GUESS: the client view is mainly
  used for rendering/tooltips and gets its data from block entity updates; the source does not
  special-case this).

### 5.2 The limit 4096

- `NetworkScanner.MAX_NODES = 4096`; the loop checks `if (visited.size() > 4096)` **at the top of the
  iteration**, after sites have been added to `visited` by the previous iteration, and then sets
  `view.setTruncated()` and stops. So at most 4096 visited sites are processed normally; one
  processed site can add all its neighbours before the next top-of-loop check, so `visited` can grow
  past 4096 by those additions and then the loop breaks without processing the extra queued sites.
  The visited set counts **block positions of network nodes** (not cable-bus parts, not multiblock
  members separately unless they are themselves nodes).
- `NetworkView.truncated()` is exposed; `Diagnosis.ofNetwork()` reports
  `scc.diag.truncated.head/why/fix` (row key `scc:cable`) when the view is truncated. The limit
  also applies to `StorageNetworkFinder.MAX_NETWORK_BLOCKS` in the port (`StorageNetworkFinder`
  already carries `MAX_NETWORK_BLOCKS = 4096`, per the commit "Raise the network limit to 4096 blocks").

### 5.3 Unloaded chunks

- A site whose position is not loaded (`level.isLoaded(pos)`) is skipped without adding anything
  (`NetworkScanner.scan()`), so unloaded blocks are not read and not added to typed lists.
- For a node that is a `CableBlock` and has a link pointing into an unloaded neighbour,
  `view.addAsleep(level.dimension(), neighbourPos, "cable", level, pos)` records the area. A
  `CableBusBlock` is not checked by `cableTowards()` (it tests `instanceof CableBlock`), so a bus link
  into an unloaded chunk does not add an asleep entry (as coded).
- Wireless endpoints on a transmitter whose other dimension/position is not loaded produce
  `addAsleep(..., "rx", ...)`; a receiver in state `ASLEEP` with a stored link position produces
  `addAsleep(..., "tx", ...)`.
- `NetworkView` keeps `asleep()` (`List<GlobalPos>`, ≤64) and `asleepSpots()` (`AsleepAreas.Spot`),
  shown by the controller (`scc.gui.controller.asleep`, `asleep.tip`: "Part of the network is not
  loaded ... SCC never loads chunks by itself") and `NetCheck`/`Diagnosis`
  (`scc.diag.asleep.*`). `AsleepAreas.lines()` prints position/direction/kind.
- `NetworkBlockEntity.onLoad()`/`setRemoved()` invalidate the cache, so loading/unloading chunks
  that contain network blocks triggers a fresh scan next time.

### 5.4 NetworkCache and when a scan is repeated

`NetworkCache.java` is a static cache:

- `Map<NetworkView.Site, NetworkView> VIEWS`; `peek(level, pos)` returns only on server side
  (`!level.isClientSide`) or null; `view(level, pos)`:
  - on the client: always calls `NetworkScanner.scan(level, pos)` (no cache);
  - on the server: constructs `Site(level, pos.immutable())`; if `VIEWS` has it → `hits++`,
    `NetworkScanner.checkPower(view)` and return the same view object; otherwise `misses++`, runs
    `NetworkScanner.scan()` inside the profiler (`SccProfiler.begin()/end("* network scan")`), then
    puts the resulting view under **every** `Site` in `view.sites()` and under the start site
    (`putIfAbsent`), and returns it. So a view is shared by all nodes of one network; `hits`/`misses`
    counters exist (`NetworkCache.hits()/misses()`).
- `invalidate(Level level)`: if `level != null && !level.isClientSide`, calls `invalidate()` which
  clears the whole `VIEWS` map (not just that level). `clear()` clears `VIEWS`, `MachineShare` and
  resets hits/misses to 0.
- The scan is **not** repeated on a timer. It is repeated only when:
  - the cache was cleared/invalidated: `NetworkBlockEntity.onLoad()` and `setRemoved()` call
    `NetworkCache.invalidate(this.level)`; `CableBusBlockEntity.changedParts()` after adding/removing
    a part or changing part state; `StorageConnectorBlockEntity` when priority, extract priority,
    filterReads, filter entries or blacklist change (and when ME/RS handler presence changes);
    `NetworkAntennaBlockEntity`, wireless transmitter/receiver link/settings changes,
    `ToggleBusBlock` changes, processing/custom calculator detection changes, legacy calculator
    conversion, `SccCommands` config reload/power changes, `SccNetworkConduit` (EnderIO compat),
    `SccEvents.onServerStopped()` calls `NetworkCache.clear()`, and `SccSelfTest`/`SccCommands`;
    all call `NetworkCache.invalidate(...)` or `clear()`;
  - the requested site is not in `VIEWS` (e.g. a new chunk/node was never scanned, or another level
    was invalidated);
  - on the client, every `view()` call scans fresh.
- `NetworkCache.view()` also runs `NetworkScanner.checkPower()` on a cached view so the offline
  reason follows config/controller `online` changes without rescanning.
- `SccEvents` does not clear the cache on world load (`onLevelUnload()` is empty); the static cache is cleared on
  server stop (`SccEvents.onServerStopped()` → `NetworkCache.clear()`), so a new world/server starts
  empty.
- Contents are not stored in `NetworkView` permanently; `NetworkView` caches stock per tick
  (`snapAt`, `sweepIfDue()`), and connectors cache capabilities/readers as described in §1.9.
  Block changes that are not `NetworkBlockEntity` changes (a chest gaining items) do not invalidate
  the view; the next stock sweep reads them.

---

## 6. Shapes, textures and rendering

### 6.1 Models and collision boxes in 1.7.3

All model coordinates below are in 1/16 block (pixels), as in the JSON models; collision shapes in
`VoxelShape` use the same units.

**Cable (`cable_core.json`, `cable_arm.json`, blockstate `cable.json`)**
- Model: one core box `[6,6,6]–[10,10,10]` (4×4×4) and one arm box `[6,6,0]–[10,10,6]` for the north
  side, rotated by the blockstate for each enabled link: east `y:90`, south `y:180`, west `y:270`,
  up `x:270`, down `x:90`. All faces use the `cable` texture (`scc:block/cable`).
- Collision/selection (`CableWiring.CORE`, `CableWiring.armShape()`, `CableWiring.cableShape()`):
  the same boxes combined for each link (`CableLinks.ARMS`: down `[6,0,6]–[10,6,10]`, up
  `[6,10,6]–[10,16,10]`, north `[6,6,0]–[10,10,6]`, south `[6,6,10]–[10,10,16]`, west
  `[0,6,6]–[6,10,10]`, east `[10,6,6]–[16,10,10]`), plus `COVERED` → full block.
- Item (`cable_item.json`): a core `[6,6,6]–[10,10,10]` plus two opposite arms west
  `[0,6,6]–[6,10,10]` and east `[10,6,6]–[16,10,10]`; `models/item/cable.json` and
  `cable_bus.json` both parent `scc:block/cable_item`; `assets/scc/blockstates/cable_bus.json` is a
  multipart of `cable_core`/`cable_arm` like the cable, and its baked model is wrapped by
  `SccClientSetup.onModifyBakingResult()` with `CableBusModel` (no item model exists for the bus).
- `CableLinks.shape(base, state)` (used by the connector's standalone shape) adds the six
  `CableLinks.ARMS` boxes for true link properties and returns the full block if `COVERED`;
  `CableWiring.cableShape()` is the cable's own shape (`CABLE_SHAPES[armMask]` cache) and
  `CableWiring.withArms()` is used by `WallPanel.shape()`.
- Light: no light emission (`getLightValue` is not overridden; default 0). When covered:
  `getLightBlock()` returns 15, `propagatesSkylightDown()` false, `getOcclusionShape()` full block.
  Otherwise light block/occlusion are the transparent defaults and the occlusion shape is empty
  (`CableBlock.getLightBlock()/propagatesSkylightDown()/getOcclusionShape()`).

**Cable bus (`cable_bus.json` multipart, `CableBusBlock.getShape()`, `CableBusModel`)**
- Blockstate JSON: `cable_core` when `cable=true`, `cable_arm` for each true link (same rotations as
  cable). There is no single cable-bus model JSON; `CableBusModel` wraps the baked blockstate model.
- Shape: (`hasCable` ? `Wiring.CORE` : empty) + arm per link + for each part
  `SccParts.partShape(part, side)`; `CableBusBlock.getShape()` is used for both outline and
  collision in modern. `CableBusModel` modifies rendering:
  - removes cable cap faces under a part (`withoutCoveredCaps()`),
  - hides the part's neck when a cable arm is already in the part's facing direction
    (`neckUnderArm()`),
  - renders each non-flipped part from its own blockstate model (`getQuads` of the part state),
    inset slightly when neighbouring panels make a corner (`cornerInset()`, sub-pixel 0.003125 k
    steps), connecting monitor front textures by `WALL_LINKS` (`connectFront()`),
  - flipped screen panels are mirrored to the opposite side and offset by
    `CableBusModel.offset()` = facing step × (1 − thickness/16) (`CableBusRenderer`),
  - on a façade it renders panels over the façade with `panelsOnFacade()` (lifted 0.03125, slightly
    scaled to leave a rim) via `FacadeBakedModel`.
- Part models: `StorageConnectorBlock` uses `models/block/storage_connector.json` (a single box
  `[1,1,0]–[15,15,3]` with `front`, `back`, `side` = `storage_connector_side_l`, `top`); the
  blockstate rotates the model for the 6 `facing` values (`down x:90`, `up x:270`, `south y:180`,
  `west y:270`, `east y:90`; north is the base), and adds `part_neck_3` when `neck=true`
  (`models/block/part_neck_3.json`: box `[6,6,3]–[10,10,6]`, `cable` texture). Wall terminal uses
  the same idea with a 2-pixel plate (`[2,2,0]–[14,14,2]` model) and `part_neck_2` (`[6,6,2]–[10,10,6]`).
  The item model `models/block/storage_connector_item.json` is the same plate + a GUI display
  transform; `models/item/storage_connector.json` parents it with a display transform.
- Collision for a hosted connector (`SccParts.partShape()`): `StorageConnectorBlock.plate(side)` =
  `PLATES[side]`, which is the 1-pixel-inset 14×14 plate 3 px thick on the facing side (north
  `[1,1,0]–[15,15,3]`, etc.), plus `WallPanel.neck(side)` (north `[6,6,2]–[10,10,6]`, etc.) when the
  bus has a cable and the part is not flipped. (Note the visual neck model starts at depth 3 while
  the collision neck starts at depth 2.)
- Standalone `StorageConnectorBlock.getShape()` (legacy/direct placement) returns
  `CableLinks.shape(SHAPES[facing], state)`: `SHAPES[facing]` is a plate plus a "plug body" box
  (for north: `[5,5,3]–[11,11,11]`, a 6×6×8 box), and `CableLinks.shape()` adds the same 6–10 arms for
  any link properties that are true. `CableLinks.shape()` returns the full block if covered.

**Calculator Controller (`calculator_controller.json`, `calculator_controller_active.json`)**
- Geometry (both models identical): top frame `[0,13,0]–[16,16,16]`, bottom frame
  `[0,0,0]–[16,3,16]`, four 3×10×3 corner posts (`[0,3,0]–[3,13,3]`, `[13,3,0]–[16,13,3]`,
  `[0,3,13]–[3,13,16]`, `[13,3,13]–[16,13,16]`) and a centre cube `[3,3,3]–[13,13,13]`; it is not a
  full cube visually, but the block has no custom collision shape (collision/selection is the full
  1×1×1 block).
- Textures/state: blockstate `calculator_controller.json` has `active=false` →
  `calculator_controller` (sides 4× `calculator_controller`, top `calculator_controller_top`, bottom
  `calculator_controller_bottom`) and `active=true` → `calculator_controller_active` (sides
  `calculator_controller_active`, top `calculator_controller_top_active`, same bottom). Item model
  `models/item/calculator_controller.json` parents `block/calculator_controller_active`. The state is
  `NetworkBlockEntity.ACTIVE`; the controller sets it to `online()` (`showRunning()`); it does not
  change light level.
- Animated textures (`.mcmeta`): `calculator_controller_active.png` is 16×128 (8 frames) with
  `{"animation":{"frametime":3,"interpolate":false}}`; `calculator_controller_top_active.png` is
  16×256 (16 frames) with `frametime:2, interpolate:false`. Inactive side/top and the bottom are
  static 16×16.

**Item Storage (`item_storage*.json`, blockstates with `fill=0..4`)**
- Geometry (same for all tiers/fills): top `[0,13,0]–[16,16,16]`, bottom `[0,0,0]–[16,1,16]`, four
  3×12×3 corner posts (`[0,1,0]–[3,13,3]`, `[13,1,0]–[16,13,3]`, `[0,1,13]–[3,13,16]`,
  `[13,1,13]–[16,13,16]`), centre cube `[3,1,3]–[13,13,13]`. No custom collision shape (full block).
- Textures: side = `item_storage` (Basic) or `item_storage_<tier>`; `fill=N` replaces the side
  texture with `item_storage_<tier>_fillN` (Basic: `item_storage_fillN`); top = `item_storage_<tier>_top`
  (Basic `item_storage_top`), bottom = `_bottom`; particle = the side texture. All four side faces
  use the same texture. The Singularity tier textures (side, top, bottom, fill1..4) are 16×256 and
  animated (`item_storage_singularity*.png.mcmeta`, `frametime:3, interpolate:true`); other tiers
  are static 16×16. The fill state is recomputed every 20 ticks (offset per block) in
  `SccStorageBlockEntity.serverTick()/showFill()`.
- Loot table `data/scc/loot_table/blocks/item_storage*.json` drops the block item and copies the
  custom name component only; the contents are attached in code by `SccStorageBlock.getDrops()`
  (see §4.4), not by the loot JSON.

**Light summary:** none of the cable, connector, controller or item storage blocks emits light
(no `lightLevel`/`getLightValue` override in their classes; `SccRegistry` does not add a light
level to them). `COVERED` blocks use opaque light behaviour (15, no skylight) in the modern shapes;
the terminal models contain `neoforge_data` light values for the screen faces, but that belongs to
the terminal, not these four blocks. White/coloured UI frames are GUI only.

### 6.2 How to draw them in 1.7.10

This part is a **suggestion**; it is not in the 1.7.3 source. 1.7.10 has no JSON block models, no
baked model wrappers, no `VoxelShape` and no `BlockState`. The tools are `Block`, `IIcon`,
`ISimpleBlockRenderingHandler` (ISBRH), `RenderBlocks`, `Tessellator` and TileEntities.

- **Rendering ids and icons.**
  - Register one render id per block family with `RenderingRegistry.getNextAvailableRenderId()` and
    `RenderingRegistry.registerBlockHandler(id, handler)`; `Block.getRenderType()` returns that id
    and `Block.renderAsNormalBlock()` returns false for all of them.
  - In `Block.registerBlockIcons(IIconRegister)` load the textures (from
    `assets/<modid>/textures/blocks/`, e.g. `cable.png`, `storage_connector_front.png`, ...); store
    them in `IIcon` fields and return a representative icon from `getIcon(int side, int meta)`.
    Copy the original textures (MIT; credit XxRonaldxX) including the `.mcmeta` animation files
    (1.7.10 reads `.png.mcmeta` next to the texture; an animated strip is 16 pixels wide —
    16×128 = 8 frames, 16×256 = 16 frames). `getIcon` side indices in 1.7.10 are 0=DOWN, 1=UP, 2=NORTH, 3=SOUTH, 4=WEST,
    5=EAST. For the connector one icon set is needed per orientation (reuse by rotating the
    `IIcon` / UV in the renderer) and the controller/item storage one per side group; item icons
    for the inventory render come from the same `IIcon`s.
  - Textures to reuse: `cable.png` (+mcmeta), `storage_connector_front.png` (+mcmeta; 16×128,
    `frametime:3, interpolate:false`), `storage_connector_back.png`, `storage_connector_side_l.png`
    (the `.json` uses `side_l` for both side faces; `side_r`, `storage_connector.png` and
    `storage_connector_bottom.png` exist but are not referenced by the 1.7.3 model),
    `storage_connector_top.png`, `calculator_controller.png`/`_active.png` (+mcmeta), `_top.png`/
    `_top_active.png` (+mcmeta), `_bottom.png`, `item_storage[_tier].png`, `_top`, `_bottom`,
    `_fill1..4`, `cable_socket.png`, `cable_port.png`. `cable_anchor*.png` are unused in 1.7.3.
- **Drawing boxes with an ISBRH.** `renderWorldBlock(IBlockAccess world, int x, int y, int z,
  Block block, int modelId, RenderBlocks renderer)` (or a custom `Tessellator` pass):
  - for each box in 1/16 units, either create a helper that calls
    `renderer.setRenderBounds(minX/16, minY/16, minZ/16, maxX/16, maxY/16, maxZ/16)` and
    `renderer.renderStandardBlock(block, x, y, z)` per box (RenderBlocks picks the `IIcon` from
    `Block.getIcon(side, meta)`, supporting per-face icons; it may be slow with many boxes, so for
    cables use a cached `Tessellator` draw), or draw with `renderer.renderFaceXNeg/YNeg/ZNeg/...`
    using a chosen `IIcon` for each face (this gives exact control over per-face UVs and rotated
    textures for the 6 facings); the exact pixels/bounds are the ones in §6.1.
  - **Cable:** draw core `[6,6,6]–[10,10,10]` plus each linked arm `[6,6,0]–[10,10,6]` rotated for
    the 6 directions, all with the `cable` icon. The connections come from the TileEntity (or a
    helper `CableWiring` over `world` + neighbor BEs) using the same `connects` rule as §2.1/§2.2;
    recompute the six booleans when the block is placed and in `onNeighborBlockChange` (or in
    `updateTick`/TE tick). For a 1.7.10 cable, use a `TileEntity` storing the 6 booleans + covered +
    waterlogged (metadata alone has only 4 bits); sync the TE to clients with
    `getDescriptionPacket()`/`onDataPacket()`. The rendering handler reads `IIcon` from the block
    fields (set in `registerBlockIcons`) and the TE's link flags.
  - **Collision/selection bounds:** `Block.setBlockBoundsBasedOnState(IBlockAccess, x, y, z)` can set
    one box for the selection outline; for collision implement
    `addCollisionBoxesToList(World, x, y, z, AxisAlignedBB mask, List list, Entity entity)` and add
    one `AxisAlignedBB` per core/arm/plate/neck box (or the full block when covered), and
    `getCollisionBoundingBoxFromPool(World, x, y, z)` returns null/one box accordingly (or the union
    for the selection box from `getSelectedBoundingBoxFromPool`). `setBlockBoundsForItemRender()`
    sets a representative full cube for inventory rendering. This gives the same collision as the
    original's `VoxelShape` unions; 1.7.10 only allows one AABB in `getCollisionBoundingBoxFromPool`,
    so adding multiple boxes in `addCollisionBoxesToList` is the accurate way (suggestion; check the
    exact 1.7.10 Forge method signatures in the dev environment — GUESS if any helper differs).
  - **Connector:** the plate `[1,1,0]–[15,15,3]` and (when a cable is behind it) the neck
    `[6,6,2]–[10,10,6]` (collision) / `[6,6,3]–[10,10,6]` (model `part_neck_3`) are drawn rotated
    for the facing side; the legacy standalone block also draws the plug body (`[5,5,3]–[11,11,11]`
    in the north orientation) and arms for its link properties. Since the connector is normally a
    part of a cable's TE (see plan), the renderer can draw the cable core/arms and then the part
    plate/neck, using the facing stored in the part. Face icons: front on the outward face toward
    the container (north face of the plate in the base model), back on the inner face, side_l on the
    four edges, top on up/down edges (see `storage_connector.json`'s UVs; if the exact wrapper UVs
    are too much work, use the same icon on the edge faces — a visual difference to note).
  - **Controller:** draw the seven boxes of §6.1 with the active/inactive side/top/bottom icons
    chosen from the block's `ACTIVE` equivalent (a boolean in metadata or TE; the modern state is
    one boolean, so 1.7.10 metadata bit 0 suffices). Two icons sets for sides/top; bottom shared.
    The controller has full-cube collision, so no custom collision boxes are needed.
  - **Item Storage:** draw the seven boxes of §6.1 with side icon chosen by tier and fill state
    (metadata can hold `fill` 0..4; tier is fixed per block), top/bottom per tier. Full-cube
    collision. In 1.7.10 use `getIcon(side, meta)` with meta = fill (0..4) and the block instance's
    tier; the `FILL` state should be synced via metadata (`World.setBlockMetadataWithNotify(x,y,z,
    fill, 2)`), and analog output via `getComparatorInputOverride`/`hasComparatorInputOverride`.
  - **Inventory / item rendering:** `ISimpleBlockRenderingHandler.renderInventoryBlock(Block block,
    int meta, int modelId, RenderBlocks renderer)` is called for BlockItems with that render id;
    set `renderer.setRenderBounds(...)` and call `renderer.renderStandardBlock(block, 0,0,0)` per box
    (or draw the boxes with `Tessellator` in GUI transform). For the cable item, drawing the
    core + two opposite arms (`cable_item`) gives the same icon as the original's `cable_item.json`.
    `shouldRender3DInInventory(modelId)` must return true if `renderInventoryBlock` is implemented;
    otherwise return a flat icon from `getIconFromDamage`. `getRenderBlockPass()` = 0 (opaque/cutout
    pass; these textures do not need translucency).
  - **Covered / façade rendering in 1.7.10:** when a `COVERED` block (cable/bus/panel) has a façade
    block, skip the cable/panel drawing (or draw only parts on top) and render the façade block
    instead. For vanilla full blocks this can be done by calling `renderer.renderBlockByRenderType
    (facadeBlock, x, y, z)` or drawing a full cube with the façade block's own `getIcon` for each
    face; for modded blocks a general version would need to delegate to their renderer — a 1.7.10
    ISBRH cannot reproduce the modern baked model wrapper for arbitrary modded models exactly
    (GUESS/limitation). Optionally, on façade add, replace the block state/metadata with a light
    opacity of 15 (if the 1.7.10 `Block` API exposes per-position light opacity; verify the method
    name in the 1.7.10 Forge/MCP mappings — GUESS) and make neighbour face culling treat it as a
    full block (`isOpaqueCube`/`isNormalCube` logic cannot depend on TE without world-aware
    overrides — GUESS). A simpler port can keep block light at 0 and accept that light passes
    through; this should be written down as a difference if chosen (suggestion).
  - **Sounds while placing/breaking:** `Block.stepSound` (metal sounds for the blocks, as in
    `SccRegistry.deviceProps()/cableProps()`) covers break/place if `setStepSound(Block.soundTypeMetal)`;
    insert/remove cable and wrench actions need explicit `World.playSoundAtEntity`/`playSoundEffect`
    calls with equivalent events (`mob.ironglass`/metal or `gui.button.click` etc. — the original
    uses vanilla `SoundEvents.WOOL_PLACE/WOOL_BREAK/ITEM_FRAME_ROTATE_ITEM/ITEM_FRAME_REMOVE_ITEM`,
    which have no 1.7.10 string id; choose the closest 1.7.10 sound names — GUESS mapping).
- **State model for 1.7.10 (suggestion):** one `TileEntity` per cable block can hold the six link
  booleans, `covered`/façade block, `waterlogged`, and up to 6 panel objects (BE-like data with
  facing, neck, kind/block id, block NBT), mirroring `CableBusBlockEntity`. 1.7.10 metadata (4 bits)
  is enough for `fill` (item storage) or active (controller), not for all cable/bus/panel state; put
  the rest in the TE and send it in `getDescriptionPacket()`. Register `TileEntity` classes and
  `Block`/`ItemBlock` pairs; a bare panel (no cable) still needs a TE at its block position, as in
  the original's `emptyHost` bus with `CABLE=false`.

---

## 7. Recipes, names, tooltips and sounds

### 7.1 Names

From `x/assets/scc/lang/en_us.json` and `pt_br.json`:

| Key | English | Português (BR) |
|---|---|---|
| `block.scc.cable` | Network Cable | Cabo de Rede |
| `block.scc.cable_bus` | Cable Bus | Barramento de Cabos |
| `block.scc.storage_connector` | Storage Connector | Conector de Armazenamento |
| `block.scc.calculator_controller` | Calculator Controller | Controlador de Rede |
| `block.scc.item_storage` | Item Storage | Armazenamento de Itens |
| `block.scc.item_storage_red_dwarf` | Item Storage (Red Dwarf) | Armazenamento de Itens (Anã Vermelha) |
| `block.scc.item_storage_yellow_star` | Item Storage (Yellow Star) | Armazenamento de Itens (Estrela Amarela) |
| `block.scc.item_storage_blue_giant` | Item Storage (Blue Giant) | Armazenamento de Itens (Gigante Azul) |
| `block.scc.item_storage_neutron_star` | Item Storage (Neutron Star) | Armazenamento de Itens (Estrela de Nêutrons) |
| `block.scc.item_storage_singularity` | Item Storage (Singularity) | Armazenamento de Itens (Singularidade) |
| `block.scc.terminal` | Network Terminal | Terminal de Rede |
| `block.scc.wall_terminal` | Terminal Panel | Painel Terminal |
| `item.scc.facade` | Facade | Fachada |
| `item.scc.wrench` | Wrench | Chave Inglesa |
| `item.scc.network_tool` | Network Tool | Ferramenta de Rede |
| GUI title `scc.gui.connector.title` | Storage Connector | Conector de Armazenamento |
| GUI title `scc.gui.controller.title` | Calculator Controller | Controlador de Rede |

The port's current resource mod id is `scc_unofficial` and uses `.lang` files
(`assets/scc_unofficial/lang/en_US.lang`, `pt_BR.lang`) with old 1.7.10 keys (`tile.*.name`,
`itemGroup.*`), so these names need to be written in that format for the port (suggestion; e.g.
`tile.cable.name=Network Cable` or the project's chosen prefix).

### 7.2 Recipes

From `x/data/scc/recipe/`:

| Result | Recipe |
|---|---|
| Network Cable ×8 | shaped `III` / `RGR` / `III`; `I` iron nugget ×6, `R` redstone ×2, `G` glass ×1 (`cable.json`) |
| Storage Connector ×1 | shaped `IRI` / `ICI` / `III`; `I` iron ingot ×7, `R` redstone ×1, `C` chest ×1 (`storage_connector.json`) |
| Calculator Controller ×1 | shaped `IRI` / `RDR` / `IRI`; `I` iron ingot ×4, `R` redstone block ×4, `D` diamond ×1 (`calculator_controller.json`) |
| Item Storage (Basic) ×1 | shaped `IGI` / `GCG` / `IGI`; `I` iron ingot ×4, `G` glass ×4, `C` chest ×1 (`item_storage.json`) |
| Item Storage (Red Dwarf) ×1 | Star Forge (`scc:star_forging`): input Item Storage ×1, matter `red_dwarf_ember` ×2, energy 20000, tier red_dwarf, event normal (`forging/item_storage_red_dwarf.json`) |
| Item Storage (Yellow Star) ×1 | Star Forge: input Red Dwarf storage ×1, matter `sun_core` ×2, energy 80000, tier yellow_star, event normal (`forging/item_storage_yellow_star.json`) |
| Item Storage (Blue Giant) ×1 | Star Forge: input Yellow Star storage ×1, matter `blue_plasma` ×2, energy 320000, tier blue_giant, event normal (`forging/item_storage_blue_giant.json`) |
| Item Storage (Neutron Star) ×1 | Star Forge: input Blue Giant storage ×1, matter `neutronium` ×2, energy 1280000, tier neutron_star, event supernova (`forging/item_storage_neutron_star.json`) |
| Item Storage (Singularity) ×1 | Star Forge: input Neutron Star storage ×1, matter `dark_matter` ×4, energy 5120000, tier singularity, event collapse (`forging/item_storage_singularity.json`) |
| Network Terminal ×1 | shaped `IGI` / `RDR` / `III`; `I` iron ingot ×5, `G` glass pane ×1, `R` redstone ×2, `D` diamond ×1 (`terminal.json`) |
| Terminal Panel / Wall Terminal ×1 | shapeless Network Terminal (`wall_terminal.json`); reverse shapeless to Network Terminal (`terminal_from_wall.json`) |
| Wrench ×1 | shaped `I I` / ` R ` / ` I `; `I` iron ingot ×3, `R` redstone ×1 (`wrench.json`) |
| Network Tool ×1 | shaped ` IR` / ` I ` / ` I `; `I` iron ingot ×3, `R` redstone ×1 (`network_tool.json`) |
| Facade ×4 | `scc:facade` custom recipe: 3×3 cross of four iron nuggets around a full block → 4 facades of that block; empty middle → 4 blank facades; blank + full block (2 items) → one façade of that block (`FacadeRecipe.fromCross/fromStamp`) |

Tier upgrade stones (used by the controller's network upgrade and to raise placed blocks) are Star
Forge recipes too: `upgrade_basic_to_red_dwarf` (redstone block ×1 + red_dwarf_ember ×2, 20000 FE,
normal), `upgrade_red_dwarf_to_yellow_star` (`sun_core` ×2, 80000), `upgrade_yellow_star_to_blue_giant`
(`blue_plasma` ×2, 320000), `upgrade_blue_giant_to_neutron_star` (`neutronium` ×2, 1280000,
supernova), `upgrade_neutron_star_to_singularity` (`dark_matter` ×4, 5120000, collapse); shortcut
stones can be combined shapelessly (`upgrade_basic_to_yellow_star.json` etc.). `cable_bus` has no
recipe and no item (created from cables/panels). The item storage tiers are Star Forge recipes (the
Star Forge is later work in this port's scope); for the first Item Storage step only the Basic
crafting recipe is needed.

### 7.3 Tooltips

Item tooltips (`scc.tip.*`, same keys in `pt_br.json`):

- `scc.tip.cable`: "Links every device into one network." / "Liga todos os dispositivos em uma
  única rede."
- `scc.tip.storage_connector`: "Puts the chest or tank in front into the network." / "Coloca o baú
  ou tanque à frente na rede."
- `scc.tip.calculator_controller`: "The heart of a network - and the only place power goes in." /
  "O coração de uma rede - e o único lugar por onde entra energia."
- `scc.tip.item_storage`: "Storage the network brings along - no container behind it. Counted in
  items the way Refined Storage does it, so a single sword does not cost a whole stack's worth of
  room. Priority, access mode and filter work exactly as on the Storage Connector."
- `scc.tip.wall_terminal`: "The terminal as a small panel that sits on the cable itself: right-click
  a cable's side with it and it goes in, cable and all. Twelve pixels across, so a facade leaves a
  rim around it."
- `scc.tip.facade`: "Put it on a cable - or on a storage connector, collector, redstone emitter,
  antenna, monitor or wireless block - and it looks like that block. Craft it with any block you
  like, or blank, and stamp it with a block later."; `scc.tip.facade.empty`: "No block set - craft
  it together with the block you want."; `scc.tip.facade.of`: "Looks like: %s".
- `scc.tip.wrench`: "Right click: turn a block. Shift + right click: take it down - facade first,
  then the device on the cable, then the cable itself."
- `scc.tip.network_tool`: "Right click any network block to see what it is attached to."

Connector window tooltips (`scc.gui.connector.*` in `en_us.json`; the `pt_br.json` file has
translations under the same keys): priority ("Where the network puts things first. Higher is filled
first; only what does not fit moves on to the next connector. Negative values work too."), take
priority ("Where the network takes things from first..."), flow ("What the network may do here..."),
filter list ("Whitelist: only what is listed may go in... Blacklist: everything except what is
listed..."), filter hide ("On: the filter also decides what the network sees and takes here, like an
AE2 Storage Bus partition... Off (default): ..."), void excess, one slot per kind, lock/bucket/free,
drain, flux warning, filter slot tooltips. Jade lines (`scc.jade.connector.*`, `scc.jade.controller.*`)
show kinds/used slots, flow, priority, target block, filter, voiding, ME/RS reading, controller
energy/network/draw/generation/shed and "Resting: the controller at %s runs this network".

### 7.4 Sounds

- Block properties: `SccRegistry.deviceProps()`/`cableProps()` set `SoundType.METAL` for cable,
  connector, controller and storage blocks — step/place/break sounds are the metal set
  (break, place, hit, step, fall). `SccRegistry.panelProps()` adds no sound change.
- Interaction sounds in the network code:
  - cable item inserted into a bus: `SoundEvents.WOOL_PLACE` (`PanelPlacement.insertCable()`);
  - cable removed from a bus: `SoundEvents.WOOL_BREAK` (`CableBusBlock.removeCable()`);
  - placing a panel (including connector): the panel block's `getSoundType().getPlaceSound()` at
    pitch 1.0 (`PanelPlacement.place()`);
  - taking/breaking a part: the part block's break sound (`CableBusBlock.takePart()`), wrench
    dismantle break sound at 0.9 (`WrenchItem.dismantle()`);
  - wrench turns a block: `SoundEvents.ITEM_FRAME_ROTATE_ITEM` 0.8/1.0 (or 1.2/0.9 for monitor
    2D/3D toggle) (`WrenchItem.turn()`, `WrenchItem.useOn()`);
  - removing a façade: `SoundEvents.ITEM_FRAME_REMOVE_ITEM` 0.9/1.0 (`WrenchItem.dismantle()`);
  - applying a façade: the façade block's place sound (`FacadeItem.useOn()`);
  - panel placement/take part: see above; `CableBusBlock.onDestroyedByPlayer()` uses
    `takePart()`'s break sound.
- Custom sounds (`network/` + `client/NetworkHum.java`; `assets/scc/sounds.json` + `.ogg` files):
  `network_hum` is a looping sound (`NetworkHum`) played at active Calculator Controllers within
  8 blocks (`distanceSqr <= 256`), max 3 loops, found by scanning the 3×3 chunk area every 20 ticks,
  volume 0.7, pitch 1.0, linear attenuation, only when client config `sounds` and `networkHum` are
  true (`SccConfig` defaults: `sounds=true`, `networkHum=false`). `SccSounds` registers many more
  (order placed, job done/stuck, terminal open/close, UI click, item stored/taken, wireless link,
  forge/harvester sounds, etc.); `UI_CLICK` plays on `SccButton.click()` and `MonitorSlotGesture`;
  terminal open/close play `SccSoundGate` throttled; `ITEM_STORED`/`ITEM_TAKEN` are throttled player
  sounds from terminal/network transfers (`TerminalMenu.stackSound()`, `TerminalItemPayload`).
  `SccSounds.init()` is called from `SccRegistry` init; the port's sounds should be copied only
  with licence/credit (GUESS: these are original SCC sounds under the project's MIT notice; the
  assets folder is supplied as part of the original mod).

---

## 8. Plan for the 1.7.10 port

The port branch at this worktree has only `SccPort`, `BlockStorageHub`, `TileEntityStorageHub` and
the `storage` package (`ItemKey`, `StorageLogic`, `StorageNetworkFinder`, `StorageSummary`,
`StorageWorld`) plus tests. The original 1.7.3 is the reference; the hub does not exist there.

### 8.1 Classes of the `storage` package that stay

- **`ItemKey`** — stays. It is the 1.7.10 form of the original's `StackKey`: item + damage + copied
  NBT (`ItemKey.of()`/`matches()`/`toStack()`). The original uses item + components; in 1.7.10 the
  pair (item, damage, NBT) is the same identity (`ItemKey` already treats equal NBT compounds as
  equal). Keep its tests and use it in `StorageLogic` and the connector/store.
- **`StorageLogic`** — stays as the pure, world-free list engine: `list()`, `insert()`,
  `extract()`, `summarize()`. It already does two-pass insert (existing stacks first, then empty
  slots), respects `getInventoryStackLimit()`, `isItemValidForSlot()`, returns remainders, supports
  `simulate`, and uses `long` totals. It can be reused for the connector's target and the item
  storage's inventory adapter. Add small, tested helpers for the new behaviour (e.g. filter first
  pass, per-kind limit) rather than putting network state in it.
- **`StorageSummary`** — stays if still used by the hub-free UI/tests (it is a plain immutable
  snapshot); otherwise delete it when the hub is removed. It is not needed for the network core.
- **`StorageWorld`** — stays as the test seam for the scanner; extend it with the network-node
  predicate and the neighbour-join decision (e.g. `isNode(x,y,z)` / `joins(from,to)`) so
  `FakeStorageWorld` can simulate cables/connectors without Minecraft.
- **`StorageNetworkFinder`** — stays as the base of the new `NetworkScanner` (or is renamed to it):
  keep the BFS queue/visited/loaded checks, the `MAX_NETWORK_BLOCKS = 4096` limit, and the
  double-chest handling. Change what it walks: instead of "hub blocks join other hubs; storage
  inventories touch hubs", it starts at any network node and follows the node/join rules of §2.1
  (cables and buses conduct; bus without cable is its own network), then collects storage connectors
  into the network view. The current `isStorageInventory()` exclusion of `ISidedInventory` was a
  hub-only rule and should go: a connector must read sided inventories (`ISidedInventory`) too,
  using the side opposite its facing.
- **Tests**: `StorageLogicTest` stays as is (and grows new cases for large counts/filters/etc.);
  `StorageNetworkFinderFloodFillTest` keeps double-chest/limit/unloaded cases but its hub-based
  fixtures move to cable/connector nodes; `StorageNetworkFinderTest`'s "excludes furnaces and other
  sided inventories" test is replaced by "connector reads a sided inventory on its facing side" and
  "connector does not read from behind"; `FakeStorageWorld`/`FakeInventory` stay.

### 8.2 What replaces the Storage Hub

- Delete `BlockStorageHub`, `TileEntityStorageHub`, their registration in `SccPort.preInit()`, the
  `storage_hub` recipe and language lines (`tile.storage_hub.name`,
  `chat.scc_unofficial.storage_hub.summary`) and its texture. No migration code: per the task,
  existing worlds with a hub do not need care (the hub was an invention of the port and no released
  world depends on it). The block/id `storage_hub` is simply retired.
- New blocks/tile entities (suggested names, following the port's package layout):
  - **Cable**: `BlockCable` + `TileEntityCable`, with the six links, `covered` (façade), optional
    cable bus parts in the same TE (`Panel` entries with side/facing/block id/state/NBT). A separate
    `BlockCableBus` id is not required in 1.7.10 (the original has no item for it and uses it only
    as a carrier); a single cable block + TE can host parts and be a plain cable when no parts sit
    on it. If a separate block is desired for exact block ids, keep it itemless and convert like
    `PanelPlacement.fromCable()/toBus()`.
  - **Storage Connector**: `BlockStorageConnector` (item block; placement goes through a
    `PanelPlacement` equivalent, placing a panel in the target block or into a cable's TE; a bare
    panel in air with no cable is allowed) + `TileEntityStorageConnector` (facing, filter, priority,
    extract priority, flow, lock, void, placed-by; reads `IInventory`/`ISidedInventory` or
    `IFluidHandler` in front; for 1.7.10 energy use a small adapter interface over RF — e.g. the
    RF API shipped in the dev environment; GUESS which one GTNH provides — see §10).
  - **Terminal**: first a full-block `BlockTerminal` + `TileEntityTerminal` (SCC network node; joins
    cables/controller when touching, like the original `TerminalBlock`), then optionally the wall
    panel (`BlockWallTerminal`, a panel with `FLIPPED`/`NECK`) later.
  - **Calculator Controller**: `BlockCalculatorController` + `TileEntityCalculatorController`
    (energy buffer, billing, active state, config, commands).
  - **Item Storage**: `BlockItemStorage` + `TileEntityItemStorage` (six tier instances: Basic,
    Red Dwarf, Yellow Star, Blue Giant, Neutron Star, Singularity; item block metadata 0..5 or six
    blocks; `StorageStore` with long counts, NBT save, drop/place with NBT, fill state/analog
    output).
  - **Network core**: `NetworkNode` (marker/interface on TEs), `NetworkScanner` (BFS, 4096,
    loaded-only, asleep list), `NetworkCache` (site → view, invalidated on load/unload/changes),
    `NetworkView` (typed lists, `counted()` de-dupe by `StoreKey`, stock snapshot once per tick,
    priorities/orders, online/offline), `NetworkBlockEntity` equivalent base class holding façade,
    label, `host` for parts, `sync()`. Energy/cost tables can mirror `SccPower.costOf` in hundredths
    of FE/t but under the port's package.

### 8.3 Steps with a visible result each

The order asked for is: (A) cable, Storage Connector and terminal without energy; (B) controller
with energy; (C) Item Storage.

**A. Cable, Storage Connector, terminal — no energy yet**

1. **Network core + cable shape.** Add the node/join rule and `NetworkScanner`/`NetworkCache`/
   `NetworkView` (starting from `StorageNetworkFinder`), plus `BlockCable`/`TileEntityCable` with
   six links, block state stored in TE, collision boxes and an ISBRH for core/arms. Visible result:
   place two cables next to each other — the shapes join; remove one — the arm disappears; a cable
   touches SCC blocks (a test block/terminal) but not a chest; breaking gives the cable item.
2. **Network scanner hardening.** Port the exact walk rules of §5: 4096 cap with truncation flag,
   loaded-only, double chests, `StoreKey` de-dupe, asleep list for unloaded cable direction. Unit
   tests with `FakeStorageWorld`; visible result: a debug command/Network Tool message reports
   "N blocks" of the network and "truncated" for a >4096 test, unloaded neighbours are listed as
   asleep (chat/command).
3. **Storage Connector (read only first, then insert/extract).** Add the connector block/TE as a
   panel or normal block facing its target; read `IInventory`/`ISidedInventory` at
   `target = relative(facing)` with side opposite; implement `flow` (BOTH/IMPORT/EXPORT), `priority`
   (store and take), 27-slot `ItemFilter` (whitelist/blacklist, tag/glob/deny/exact, hide mode) and
   the connector GUI with every control/default of §1.5 (flow, void, list, hide, lock/bucket/free,
   priority +/-/0, take priority +/+/=, 27 filter slots, pattern box, tooltips). Insert/extract go
   through `NetworkView` with the priority orders of §1.7. Visible result: put a chest next to a
   cable, place the connector on the cable side facing the chest, open its GUI, set a whitelist and
   priority; a hopper/pipe or a temporary debug item moves items correctly; two connectors on the
   same chest do not double the count in the chat summary.
4. **Terminal without energy.** Add the full-block terminal + GUI (search box, item list from
   `NetworkView` stock snapshot with counts and kinds, take/insert, basic sort/categories if
   available). Visible result: open the terminal — it lists the chest's items once, clicking takes a
   stack into the inventory, shift-click puts stacks back; two connectors on one chest show the
   correct amount.
5. **Connectivity checks.** Implement the connector-facing checks of §1.11: duplicate `StoreKey`
   suppression, double chest normalization, a connector facing a non-inventory reports "no
   container" in a check message, a connector facing an own storage block is de-duplicated, a
   connector facing an Interface of another network is refused without joining the networks.
   Visible result: the network check (chat/command) lists "Storage Connector without a container"
   and "No storage on the network" exactly when expected; a drawer/controller test with a
   `getStoragePositions()` mock reads the chests behind it (1.7.10 equivalent if any mod provides
   such a method; otherwise the direct capability path is used).

**B. Calculator Controller with energy**

6. **Controller block + buffer + billing.** Add the controller block/TE (no facing, ACTIVE state
   with active/inactive icons and animation), the internal FE buffer (capacity 4,000,000, receive
   100,000/t, no external extract), the cost table in hundredths FE/t (cable 10, connector 50,
   terminal 100, controller 0, fallback 50) and `bill()` every 20 ticks: recount when view/factor
   changes, charge carry/100 FE per second from own buffer → network energy storage (connectors to
   energy storages/batteries) → other controllers' buffers, 3 missed bills → offline, refill up to
   transfer×20/s, `ACTIVE=online`, sync. Add config (`power`, `requireController`,
   `controllerCapacity`, `controllerTransfer`, `powerFactor`) and `/scc power`-like command or
   config file (suggestion: use the port's own config; the original has `config/scc-server.json`).
   Visible result: the terminal shows offline "no controller"/"no power" when there is none; place
   a controller and feed RF → terminal works; disconnect power → after ~3 s the network goes
   offline; reconnect → returns online; the controller texture animates only when online and its
   GUI shows stored/max, draw, online state.
7. **Multiple controllers + UI.** Implement `sortControllers` leader rule (first dimension/pos pays,
   others rest with `leadAt` and copy online, all buffers can pay, NetCheck extra-controller
   warning) and a minimal controller GUI with the Power tab (stored/rate/online/offline reason,
   later the generation/history/shedding groups), server config settings and `/scc power on|off`.
   Visible result: two controllers in one network (joined by a temporary cable/wireless link if
   present) — one shows "resting", only one drains its buffer; removing the leader promotes the
   other; `power=false` makes everything run free and online; changing `controllerCapacity` or
   `powerFactor` changes costs on the next bill (GUESS: exact reload timing in the port follows
   `bill()`).
8. **Energy Storage hook.** Any 1.7.10 block behind a Storage Connector that exposes the port's
   energy interface counts as network energy (`NetworkView.energyStored/energyCapacity/drawSupply/
   giveEnergy`); implement an `Energy Storage` block only when its item/block is part of the scope;
   for step B, a test battery or a Forge/RF-capable block behind a connector proves the
   `refillFromStorages` path (visible: controller buffer stays full while the battery drains, then
   refills when generation returns).

**C. Item Storage**

9. **Item Storage Basic block + store.** Add `BlockItemStorage`/`TileEntityItemStorage` (Basic:
   capacity 4,000 items, unlimited types, count in items not slots), the long-count store with
   item+damage+NBT identity, insert/extract/simulate, save/load `entries` NBT, drop-with-contents
   in the item and read it on placement, `FILL` state 0..4 + comparator output + fill model/texture,
   `storage` reuse (`StorageLogic`/`ItemKey`). Visible result: place Item Storage on the cable,
   terminal shows it as storage; shift-click 4,000 items in and the 4,001st is refused; the block's
   fill texture changes in fifth steps; break it and place it again — contents are intact; hopper/
   pipe sees the store (filtered externally).
10. **Tiers and screens.** Add all six tier blocks/ids and names in en_US/pt_BR (or Basic first and
    the rest via config/block metadata), server-config capacity overrides (`storageItems*`), tier
    upgrade crafting recipe copying `"store"` NBT (`StorageUpgradeRecipe` equivalent), and the
    connector screen reuse for item storage (fill card, drain, filter, priority, flow, void modes;
    "one slot per kind" per-kind limit 1,000/2,666/8,000/25,600/83,333, not for Singularity).
    Visible result: Basic → Red Dwarf upgrade in a crafting grid keeps the contents (same items
    after placement), Singularity accepts unlimited items and its textures animate, drain moves
    contents into the rest of the network.
11. **Polish and follow-ups (outside this first pass but recorded).** Façade item/recipe/model
    (covered blocks), wall terminal panel with `FLIPPED`/`NECK`, wrench turn/dismantle rules and
    sounds, cable bus part multi-panel mechanics, Network Tool/doctor messages and Jade-style
    tooltips, `NetworkHum`/sounds, star system recipes (Star Forge tiers/upgrade stones), fluids and
    other storage kinds, and the wireless link (separate task). Each is a small step with its own
    visible result; none is needed for the three phases above.

### 8.4 Existing worlds with the hub

Per the task, **none need care**: drop the hub registration, its tile entity, recipe and lang
entries; no conversion or world migration is written. The current storage tests that assume the
hub are updated as described in §8.1; new tests cover the new node/connector rules.

---

## 9. Known bugs in this area from `relatos.md`

The reports are data from players; no instructions from that file were followed. Numbers are issue
numbers in `relatos.md` (status and version in the heading). "1.7.3 source" says what the supplied
source shows about the cause, where it can be checked.

- **#2** (closed, 1.0.3): crash in the world after connecting to Sophisticated Storage's storage
  controller with a Storage Connector. No log text was supplied in the report; the 1.7.3 source has
  `compat/StorageParts` and `StorageConnectorBlockEntity.complainIfShort()` for controller
  containers (GUESS: this area is where such a crash would have been fixed).
- **#11** (closed, 1.2.0/1.2.2): after reloading a single-player world, items were listed in the
  terminal but the SCC storage blocks appeared empty and nothing could be taken; breaking storage
  and cables did not recover the items. Storage serialization is in `SccItemStore.save()/load()`
  and `SccStorageBlockEntity.saveAdditional()`; the 1.7.3 source also preserves unreadable entries
  (`SccItemStore.load()` keeps them in `unreadable`). Root cause was not in the report.
- **#28** (closed, 1.2.3): Jade's shown amount for an Item Storage differed from the real amount.
  Jade now reads `SccItemStore.summary()` via `SccStorageItemsProvider` (`compat/jade/`); `summary`
  aggregates by item identity and caches for 1 s unless the store version changes.
- **#72** (closed, 1.0.2): an AE2 storage bus on SCC Item Storage (Singularity) only read 64 items
  per kind. AE2 integration is `compat/ae2/Ae2Bridge`/`Ae2Kinds`; not part of this document's core.
- **#108** (closed, 1.3.0): with one SCC network spanning the Overworld and Compact Machines,
  upgrades and materials were not visible from the other dimension; wireless/asleep handling is in
  `NetworkScanner`/`NetworkView.addAsleep()` and `AsleepAreas`. Related to unloaded chunks; the
  report also mentions crafting differences between dimensions.
- **#127** (closed, 1.4.0): duplicated items in SCC storage crafts when connected to AE2. AE2
  bridge issue; not reproduced in the 1.7.3 core.
- **#130** (closed, 1.4.0): two Calculator Controllers in the same network (joined through a
  Wireless Receiver) looked like a violation of "one per network". The 1.7.3 source allows this:
  the first controller in `NetworkView.sortControllers()` is the leader and pays; the other rests
  and copies the leader's online state; `NetCheck` warns about extra controllers
  (`scc.netcheck.controllers.*`). See §3.4.
- **#157** (closed, 1.4.2): crafting one item showed 2 in the terminal until taken out and put back
  (ghost/duplicate display). This is a terminal/crafting display issue, not in the network blocks
  core; the stock snapshot/count de-duplication lives in `NetworkView.counted()`/`sweepStock()`.
- **#166** (closed, 1.4.3): "Void overflow is not working with any of the fluid storages" and
  dragging fluids from JEI into the whitelist did not work; the reporter asked for one-slot-per-kind
  for fluids. The 1.7.3 source has `voidsFluidOverflowOf()`, `fillFluid()` and `ItemFilter.
  acceptsFluid()/prefersFluid()`, and `StorageConnectorBlockEntity.supportsVoidPerKind()` true for
  fluid storage (`SccStorageBlockEntity.supportsVoidPerKind()` for FLUID); the screen has fluid
  ghost slots and fluid lock (`StorageConnectorScreen.sccGhostSlots()`). Whether these cover every
  case of the report was not tested here.
- **#183** (closed, 1.4.x): suggestions — keep the recipe cache on disk, more filter rows (27 slots
  now exist, `ItemFilter.CONNECTOR_SLOTS = 27`), and quarry enchantment. Only the filter part is in
  this area and is present in 1.7.3.
- **#201** (closed, 1.4.7): a Transfer Calculator putting crafted fluid into buckets instead of the
  fluid storage — transfer calculator behavior; fluid insertion into the network uses
  `NetworkView.insertFluid()`/`StorageConnectorBlockEntity.fillFluid()`, not the connector's own
  inventory.
- **#209** (closed): feature request for tag-based item filtering; 1.7.3 has tag/glob filter entries
  (`ItemFilter` `t:` prefix, `tagsOf()`, pattern box).
- **#220** (closed, 1.4.7): Calculator Controller did not take energy from a full Energy Storage
  (Blue Giant) even with import/export/both tried; the network saw 63M/64M FE but the controller
  kept losing its own buffer. In 1.7.3 `bill()` calls `refillFromStorages()` →
  `NetworkView.drawSupply()` → `StorageConnectorBlockEntity.drawEnergy()` (which requires
  `flow.reads()` and `canExtract()`); an `Energy Storage` block is `SccStorageBlockEntity` kind
  ENERGY whose `energyHandler()` returns its store. Why it failed in 1.4.7 was not in the report;
  the 1.7.3 code path above is what should be ported and tested.
- **#234** (closed, 1.4.10): "Fluid Storage actually have a type limit" — storing one fluid filled
  all tanks; a second fluid was refused. This is by design in the class: fluid storage has a fixed
  number of tanks per tier (`StorageTier.tanks()`, 4/6/8/10/12; `SccFluidStore(tanks, perTank)`); a
  new fluid takes the next free tank and a full tank carries into the next free one
  (`StorageTier`, `scc.tip.fluid_storage`). Item Storage has no analogous tank/type cap.
- **#253** (closed, 1.5.3): a Storage Connector on a Fluid Drawer via a Storage Controller did not
  see Fortron fluid in the terminal. In 1.7.3 `buildReaders()` calls `StorageParts.of()` (reflection
  for `getStoragePositions()`) for **items**; `fluidHandler()` only asks the target block for the
  fluid capability (no `StorageParts` expansion). So the item expansion does not automatically
  cover fluids in the supplied source; the report may have been fixed in another place or the
  controller may expose the fluid capability itself (GUESS).
- **#309** (closed, 1.6.1): middle-click / wireless pick ignored parts installed in a cable bus
  (`cable_bus`), though Jade identified the part; the notes point at a difference between Jade/clone
  block identification (`CableBusBlock.getCloneItemStack()` returns the part item) and the wireless
  pick path. In 1.7.3 `CableBusBlock.getCloneItemStack()` picks the part block at the hit side
  (`SccParts.sideAt()`), else the cable item; the wireless pick code is in `WirelessAccess`/client
  (not part of this area's core).
- **#311** (closed, 1.6.1): opening Jade on a large SCC storage froze the integrated server in
  `SccItemStore.summary()` → `SccStorageBlockEntity.itemSummary()` → Jade provider. The 1.7.3
  `summary()` caches results (`summaryCache`, version, 1 s refresh, top-N priority queue), which
  limits recomputation; large storages are still scanned if the version changes.
- **#366** (closed, 1.7.0): "Items counted twice when a Storage Connector faces an SCC storage
  block" — 5 buckets shown as 10. Cause from the report's decompiled 1.7.0 jar:
  `SccStorageBlockEntity.storeKey()` returned null and `NetworkView.once()` always kept null keys,
  so the connector and the storage block were both counted. **In the 1.7.3 source this is fixed**:
  `SccStorageBlockEntity.storeKey()` returns `StoreKey(dim, worldPosition, null)` and
  `NetworkView.once()` builds the set of SCC storage keys and skips connector entries whose key is
  in it (§1.11). The issue text itself contains a suggested fix snippet; it was treated as data and
  not followed.
- **#370** (closed): feature request "Empty out for fluid storage just like the item storage". The
  1.7.3 source has the drain button for all `SccStorageBlockEntity` kinds (`StorageConnectorMenu`
  action 6; `drainIntoNetwork()`/`drainFluidsIntoNetwork()`/`drainOtherIntoNetwork()`), including
  fluids and the fluid-specific tooltip `scc.gui.connector.drain.fluid.tip`.
- **#380** (closed): requests NBT/tag filtering for Constructor/Destructor and "empty out" on every
  storage block. The 1.7.3 screen shows drain for `SccStorageBlockEntity` (non-item kinds too) and
  the filter system supports tag/glob/exact entries (`ItemFilter`); Constructor/Destructor and other
  machines are outside this document.
- **#392** (closed): request for better energy import/export with external cables. `StorageConnectorBlockEntity.energyHandler()`
  uses the target's energy capability, refuses `DistributorScan.IGNORED` (Flux) blocks, and the
  controller accepts FE directly via its `EnergyStorage` capability (`SccCapabilities.register()`);
  no new importer/exporter block is in the 1.7.3 network code read here.
- **#394** (closed, 1.7.1): SCC Network Conduit (EnderIO compat) did not connect to a panel; compat
  code is `compat/enderio/SccNetworkConduit` (`NetworkCache` invalidation), not the core cable rules.
- **#400** (open): feature request to filter by mod for item/fluid storages and to request fluids
  directly instead of buckets. In 1.7.3 `ItemFilter` has item/tag/fluid/exact entries; there is no
  mod-name filter and the order system requires buckets for fluid? (not investigated).
- **#405** (open, 1.7.1): Functional Storage Compacting Drawers hold nuggets/ingots/blocks in one
  shared pool; SCC counted each form separately, planned with items that did not exist, and crafts
  hung. The 1.7.3 source has the `CountedCapacity` reflection probe for `totalItemCount`/
  `maxTotalItemCount`/`maxItemTypes`/`keyToCountMap` and the `StorageParts` chest expansion, but no
  code was found that marks a shared pool as one unit or disables compress/uncompress planning for
  it. Status in `relatos.md` is open; the supplied source does not visibly solve it.
- **#119** (closed, 1.4.0): Storage Monitor visual and "Reads the whole ME network" not showing
  infinite water/lava cells; storage monitor / AE2 integration, not the connector's inventory
  logic.
- **#171** (closed, 1.4.x): request to recognize Sophisticated Backpacks in Transfer Calculator and
  Storage Connector. `StoragePart`/`StorageParts` only reads `BlockEntity` blocks with
  `getStoragePositions()`; no backpack-specific code exists in 1.7.3 (GUESS: not supported).
- **#264** (closed, 1.5.3): auto-crafting blank façades reported no recipe. The façade recipe is a
  custom `FacadeRecipe` (`scc:facade`), which may not be known to the autocrafting planner; this is
  outside the connector/cable core.
- **#377** (closed, 1.7.0): "Packet too large: 2135398 is over 8" when joining a friend's world;
  custom packet size issue, not a block behavior. Mentioned as a known large-network/sync bug only.

---

## 10. What I could not find out

- The exact mods/classes targeted by the reflection in `StorageParts` (`getStoragePositions`) and
  `StorageConnectorBlockEntity.CountedCapacity` (`totalItemCount`, `maxTotalItemCount`,
  `maxItemTypes`, `hasMaxItemTypes`, `keyToCountMap`). The source has no mod names; the guide only
  says "Sophisticated Storage and other chest controllers" (`scc.guide.integrations.l.storage`).
  GUESS: Functional Storage / Sophisticated Storage-style drawer and chest controllers.
- Whether `#253` (fluid in Fluid Drawers behind a Storage Controller) is fixed in 1.7.3. The item
  path has `StorageParts` expansion, but `fluidHandler()` does not use it in the supplied source;
  no fluid-drawer-specific code was found.
- Whether `#405` (Compacting Drawer shared pools) is fixed in 1.7.3. The source has capacity/slot
  probes for foreign handlers but no obvious shared-pool handling; the issue is open in
  `relatos.md`.
- The intended use of `cable_anchor.png` / `cable_anchor_plate.png`; only the alias
  `cable_anchor` → `cable` in `SccAliases.blockAliases()` exists. GUESS: unused leftovers.
- Whether a cable-bus-hosted connector can be turned any other way in 1.7.3; only the wrench path
  was found, and for a bus it hits the bus block state (no FACING) and reports "cannot be turned".
  GUESS: only remove and re-place changes facing.
- The exact 1.7.10 Forge API details for: per-position light opacity and block-face culling while a
  façade is applied; which RF/energy API the port should use (the worktree has no dependency added
  yet; the port currently has no energy code); exact sound-name mappings for the 1.7.3 vanilla
  sound events. These are marked as suggestions/GUESS in §6.2 and §8.
- The contents of the old-format `items` branch in `SccItemStore.load()` beyond reading `{it}`
  stacks (it is a compatibility path); exact historical version that wrote it was not searched.
- Full behaviour of other `SccStorageBlock.Kind` stores (fluids, energy, chemicals, source, souls)
  and of compat classes (`Ae2Hooks`, `RsHooks`, `QioStore`, `MekChemicals`, `ArsSource`, `IfSouls`,
  EnderIO conduit, `LnStorage`, `RsStore`): only what the connector calls was read. Their save
  formats and exact rules are not described here.
- Whether the 1.7.3 server/client handles wireless links in client-side scans as "asleep" (the
  `loaded()` helper returns false on the client because `getServer()` is null) — not tested in a
  client; only the source path is described.
- Exact recipe list for all non-item storage / machine blocks (out of scope of this document).
- I did not run the game, a server or a build; every behavioural statement comes from reading the
  decompiled 1.7.3 source and the supplied assets/data/lang. Bugs from `relatos.md` are reported as
  written there and were not reproduced.
