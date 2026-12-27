# Super Cool Calculator 1.7.3 — Item, Fluid and Energy Storage blocks

Research note for task **storage-blocks**. It records the values and behaviour of Super Cool
Calculator 1.7.3 (MIT, XxRonaldxX) that the 1.7.10 port implements, with source and asset
citations. It describes the original first and the port differences afterwards.

## Sources and conventions

- Java paths are relative to `fonte-1.7.3/de/scc/calculator/` (for example
  `network/StorageTier.java`). Asset/data paths are relative to `x/` (`assets/scc/...`,
  `data/scc/...`). Line numbers are from the supplied 1.7.3 tree.
- The 1.7.3 source is NeoForge/Mojmap code (block states, data components, capabilities, modern
  `ItemStack` counts). The port's 1.7.10 copies translate those to 1.7.10 Forge without changing
  the rules listed here unless stated under "Port differences".

---

## 1. Six storage tiers and their values

`StorageTier` is an enum with six entries:

| Tier | id | items | tanks | mB/tank | FE | chemical mB/tank | Source | Souls |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| Basic | `basic` | 4,000 | 4 | 4,000 | 1,000,000 | 64,000 | 40,000 | 5,000 |
| Red Dwarf | `red_dwarf` | 16,000 | 6 | 8,000 | 4,000,000 | 256,000 | 160,000 | 20,000 |
| Yellow Star | `yellow_star` | 64,000 | 8 | 16,000 | 16,000,000 | 1,000,000 | 640,000 | 80,000 |
| Blue Giant | `blue_giant` | 256,000 | 10 | 32,000 | 64,000,000 | 4,000,000 | 2,560,000 | 320,000 |
| Neutron Star | `neutron_star` | 1,000,000 | 12 | 64,000 | 256,000,000 | 16,000,000 | 10,240,000 | 1,280,000 |
| Singularity | `singularity` | unlimited | unlimited | unlimited | unlimited | unlimited | unlimited | unlimited |

Citations: `network/StorageTier.java:8-14` (the six enum constants, in that column order);
`network/StorageTier.java:16` (`UNLIMITED = -1`); `network/StorageTier.java:91-100`
(`unlimited(Kind)` treats any negative dimension as unlimited); `network/StorageTier.java:102-115`
(`total(Kind)` returns -1 when unlimited, otherwise items for `ITEM`, `tanks * perTank` for
`FLUID`, and the stored single value for `ENERGY`); `StorageTier.java:43-75` (the accessors and
the `min(Integer.MAX_VALUE, ...)` clamp on tank counts).

The port uses the built-in enum values in
`versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/tier/StorageTier.java`. The
original also lets a server config override every field:

- `SccServerConfig.java:153-194` declares `storageItems*` (4000, 16000, 64000, 256000, 1000000,
  0), `storageTanks*` (4, 6, 8, 10, 12, 0), `storageFluidPerTank*` (4000, 8000, 16000, 32000,
  64000, 0), `storageChemicalPerTank*`, `storageEnergy*` (1,000,000, 4,000,000, 16,000,000,
  64,000,000, 256,000,000, 0), `storageSource*` and `storageSouls*`; `0` means unlimited
  (`SccServerConfig.java:1343-1354` descriptions).
- `SccServerConfig.java:219-222` lists the tier suffixes and storage prefixes;
  `network/StorageTier.java:125-139` reloads those values and turns any value `<= 0` into `-1`
  (`StorageTier.java:132-133`); `SccServerConfig.java:1368` and `:1396` read the tiered
  properties for the six suffixes; `:2060-2061` clamps `storageTanks` to 1,000,000.
- **Port difference:** the 1.7.10 `StorageTier` starts with these built-in values and does not
  yet wire server-config overrides. `StorageTier.java` in the port records that deferral.

Block names follow `StorageTier.blockName(family)` (`StorageTier.java:169-171`): Basic is
`<family>` (`item_storage`, `fluid_storage`, `energy_storage`), every other tier is
`<family>_<id>` (for example `item_storage_red_dwarf`). The family names are
`SccStorageBlock.Kind` (`network/SccStorageBlock.java:131-148`). The port keeps these names and
uses `VaultKind.family()` for the same three families.

The six tier colours come from `SccTier.color()` (`network/SccTier.java:86-95`): Basic 9082280,
Red Dwarf 13781050, Yellow Star 15777324, Blue Giant 4161010, Neutron Star 14215926, Singularity
16756312. The window frame uses a special Basic colour `14722618` and otherwise the tier colour
masked to RGB (`client/screen/SccContainerScreen.java:154-156`).

---

## 2. Block and block entity behaviour

### 2.1 Block properties, state and drops

- `SccStorageBlock extends Block` (`network/SccStorageBlock.java:27`). The block properties come
  from `SccRegistry.deviceProps()`: strength 2.0 hardness / 6.0 resistance and metal sound
  (`network/SccRegistry.java:339-341`), applied to all six storage families in
  `network/SccRegistry.java:783-801`.
- The block state has `FILL` 0..4 (`SccStorageBlock.java:30-42`). `fillLevel(used, total)`
  returns 0 when empty, 1 when `total <= 0` and non-empty, otherwise
  `max(1, min(4, ceil(used * 4 / total)))` (`SccStorageBlock.java:44-50`).
- Server tick runs every 20 ticks: it recomputes the fill numbers, marks dirty and syncs only if
  they changed, then updates the fill block state (`network/SccStorageBlockEntity.java:212-238`).
  `recomputeFill()` sets used/total for each kind and converts a negative total to 0
  (`SccStorageBlockEntity.java:240-263`).
- Right-clicking without an item on the server opens `StorageConnectorMenu` with the block's
  title (`SccStorageBlock.useWithoutItem`, `SccStorageBlock.java:74-88`). With a held item the
  block does not consume the click, so tier upgrade stones and normal placement still work.
- Comparator output is enabled; empty is 0, unlimited/non-positive total is 1 for any content,
  otherwise `clamp(used * 15 / total, 1, 15)` (`SccStorageBlock.java:90-106`).
- Breaking a non-empty storage block adds its store to the dropped block item:
  `BlockEntityTag` is taken from `saveStore`, and the item only gets the tag when the store is
  non-empty (`SccStorageBlock.getDrops`, `SccStorageBlock.java:108-129`). An empty block drops
  an ordinary block item.
- The port's `BlockVaultStorage` is a full `BlockContainer` of `Material.iron` with hardness
  2.0, resistance 6.0, metal sound, fill metadata 0..4, comparator output, empty-hand right-click
  to `GuiVaultStorage`, and `Upgradable` support. It returns false from right-click when an item
  is held so upgrade stones and block placement keep their normal behavior.

### 2.2 The storage block is its own connector

`SccStorageBlockEntity extends StorageConnectorBlockEntity` (`SccStorageBlockEntity.java:30`).
It uses the same connector settings as a standalone connector and allows the network to reach
its own store without an extra connector block:

- `storagePos()` returns the block's own position instead of the neighbour (`network-blocks`
  research §1.3; port uses `ConnectorRef(..., selfTarget=true)` and `ConnectorRef.targetsSelf()`).
- `storeKey()` returns a `StoreKey(dimension, worldPosition, null)` (`SccStorageBlockEntity.java:
  383-387`), so the network deduplicates it as one storage.
- `isConnected()` is always true for a vault (`SccStorageBlockEntity.java:456-459` in the
  supplied source; port `isConnected()` returns true). Item, fluid and energy handlers exist only
  for the matching kind (`SccStorageBlockEntity.handler()`, `fluidHandler()` and `energyHandler()`,
  lines 265-269 and 389-399).
- Item summary and automation handlers are item-kind only (`SccStorageBlockEntity.java:271-290`);
  fluid automation wraps the inner tank with `OutsideTank` (`SccStorageBlockEntity.java:292-304`,
  934-982); later checks are for optional chemical/source/soul kinds not ported here.
- Connector settings: `flow` defaults to `BOTH` (`StorageConnectorBlockEntity.java:60`), priority
  defaults 0 and clamps to `[-999, 999]` (`:165-176`), `extractPriority` defaults to priority and
  has its own optional value/clamp (`:178-201`), `voidOverflow` and `voidPerKind` (`:203-265`),
  a 27-slot `ItemFilter` (`:66`), `filterReads` (`:295-308`), and `partitioned()` only for an
  ordinary connector (`:310-312`). Settings are saved/loaded with the connector (`:2050-2110`).
  The port's `ConnectorState` already has these settings and the vault reuses them.

### 2.3 Store save/load and client sync

`SccStorageBlockEntity` keeps lazy `SccItemStore`, `SccFluidStore` and `SccEnergyStore` fields
(`SccStorageBlockEntity.java:30-36`) and constructs each with the tier limits
(`:93-119`). `saveStore` writes the kind's compound under `"store"`
(`:686-706`); `saveAdditional` writes it unless serializing for a client update
(`:708-717`); `getUpdateTag` temporarily marks `forClient`, removes `"store"` from the update tag
and stores everything else (`:719-732`). `loadAdditional` reads `"store"` when present
(`:734-761`). `copySettings` copies connector settings and removes `"store"` (`:763-768`), while
a tier upgrade copies the full saved tile entity (see §5). Fill numbers are saved as
`fillUsed`/`fillTotal` (`:715-716`).

The port follows the same rule: `TileEntityVaultStorage.writeToNBT` writes `Connector` and
`store`; `getDescriptionPacket` writes only `Connector` and fill numbers; `canUpdate()` is false
and no chunk loading or per-tick work happens.

---

## 3. Item storage

Original `SccItemStore implements IItemHandler, BulkItemStore` (`network/SccItemStore.java:34`):

- **Identity and counts.** Entries are full `ItemStack` identities with modern item components
  (`SccItemStore.java:35-49`); the store keeps a `long stored` count (`:38`) and a capacity where
  negative means unlimited (`:158-166`, `capacity()/room()` at `:200-207`). The original still
  stores counts as `int` in NBT (`var6.putInt("n", var5.getCount())`, `:622`) and in `ItemStack`
  counts, because 1.7.3 uses modern stack components. The port uses `long` counts in memory and
  in NBT (`n` is written as a long: `VaultItemStore.setLong("n", entry.count)`) while keeping the
  same one-entry-per-identity model. Identity in 1.7.10 is `storage.ItemKey` (item, damage, NBT
  copy), not data components.
- **Capacity and room.** `limitPerKind` adds the optional per-kind limit used by the void-per-kind
  mode (`SccItemStore.java:172-183`); `room()` is `Long.MAX_VALUE` when unlimited, otherwise
  `max(0, capacity - stored)` (`:205-207`). The port has no void-per-kind mode; per-kind limit is
  absent, and the base capacity rules are the same.
- **Slots and insert/extract.** The original exposes one logical slot per stored stack plus an
  overflow slot while room exists (`getSlots`/`getStackInSlot`/`getSlotLimit`, `SccItemStore.java:
  482-502`). `insertItem` accepts only matching components in an occupied slot, opens a new entry
  in an empty slot, clamps to room and stack capacity, and simulates without changing anything
  (`:504-547`). `extractItem` takes up to the requested amount and stack limit, removes empty
  entries, and updates `stored` (`:588-613`). The port's `VaultItemStore` implements these rules
  through `storage.BulkStorage`/`BulkInventory`; its virtual overflow slot keeps a hopper/pipe
  able to open a new kind, and `StorageAccess.resolve` uses the tile as `BulkStorage` directly so
  `int` stack sizes cannot truncate counts.
- **Unreadable entries and save/load.** `save` writes `entries:[{n:<count>, it:<stack NBT>}]`,
  plus keeps any unreadable raw entry verbatim (`SccItemStore.java:615-643`, `saveOne`
  `:645-676`; `load` `:678-717`; the legacy `items` list is also read at `:709-716`). If an item
  cannot be parsed, the entry is kept in `unreadable` when its `it` compound has an `id`
  (`:690-702`); counts are forced to at least 1 (`:704`). `emptyStore()` checks stored count and
  unreadable entries (`SccStorageBlockEntity.java:675-679`). The port writes the same
  `entries:[{n:<long>, it:<ItemStack NBT>}]` shape, keeps unreadable rows verbatim, also reads the
  legacy `items` list, and `emptyStore()` remains false when unreadable data is present.
- **Tooltips.** The original shows the capacity line (`scc.tip.storage.size`, or
  `scc.tip.storage.endless` for unlimited), and a “Contains %s” line when the item carries stored
  data, counting entries for items (`SccTooltips.java:244-270`, `285-324`; `contentLine` counts
  `entries`/list size, plus FE/Source/Souls for those kinds). The port's `ItemVaultStorage`
  tooltip shows size/endless and filled count from the dropped item's store data.

---

## 4. Fluid and energy storage

### 4.1 Fluid storage

Original `SccFluidStore implements IFluidHandler` (`network/SccFluidStore.java:12`):

- `tanks` and `perTank` are the tier limits; negative means unlimited (`SccFluidStore.java:13-14`,
  `18-31`). Content is a list of `FluidStack` entries (`:16`); the same fluid identity can occupy
  several entries/tanks if it exceeds one tank (`:96-123`).
- `fill(FluidStack, FluidAction)` first tops up matching entries up to per-tank capacity and then
  opens new entries while `tanks` permits (`:87-130`). `drain(FluidStack, FluidAction)` drains
  matching entries from the end of the list (`:140-156`); `drain(int)` uses the first entry's
  identity (`:136-138`). `totalAmount()` is the sum of entries (`:33-41`).
- `getTanks()` reports stored entries plus one empty tank while room for another entry exists
  (`:71-73`); `getFluidInTank` returns a copy or empty (`:75-77`); `getTankCapacity` returns the
  per-tank capacity (`:79-81`); `isFluidValid` accepts any non-empty stack (`:83-85`). The port
  adds Forge 1.7.10 `canFill`/`canDrain` derived from availability.
- NBT is `tanks:[FluidStack NBT, ...]` (`SccFluidStore.save/load`, `:178-202`). The original
  ignores unparseable entries on load (`:196-200` skips empty stacks and does not re-save unknown
  fluids).
- **Port difference:** `TileEntityFluidVault` implements Forge 1.7.10 `IFluidHandler` directly
  and is a self-connector in `NetworkFluids`. Its `VaultFluidStore` keys fluid identity by
  `fluid.FluidKey` (fluid + NBT copy), keeps unknown raw rows verbatim and adds a `splitStore`
  helper for item-tag packet-size safety. Test seams pass a `FluidStackFactory` so unit tests do
  not start Forge's fluid registry; production uses `FluidStackFactory.FORGE` (`FluidKey.toStack`
  and `FluidStack.loadFluidStackFromNBT`). Normal callers use Forge's `IFluidHandler` semantics
  (`doFill=true`/`doDrain=true` execute, `false` simulates).

### 4.2 Energy storage

Original `SccEnergyStore implements IEnergyStorage` (`network/SccEnergyStore.java:6`):

- The energy unit is FE (`SccServerConfig.java:1352` description and `StorageTier.energy()`),
  stored as a `long` with capacity negative meaning unlimited (`SccEnergyStore.java:7-14`,
  `20-34`). This port maps **1 RF = 1 FE** one-to-one.
- `give(amount, simulate)` and `take(amount, simulate)` return the moved amount, clamp to room/
  stored, and only mutate/call the change callback when not simulating (`SccEnergyStore.java:
  36-70`).
- `receiveEnergy`/`extractEnergy` delegate to `give`/`take` with the same `simulate` boolean
  (`:72-78`). `getEnergyStored` caps at `Integer.MAX_VALUE`; when capacity is above that, it uses
  the original rule `max(Integer.MAX_VALUE - min(Integer.MAX_VALUE, room), min(stored,
  1073741823))` (`:80-88`), and `getMaxEnergyStored` returns `min(Integer.MAX_VALUE, capacity)`
  (`:90-92`). `canExtract` and `canReceive` are always true (`:94-100`).
- NBT is `{fe:<long>}`, and negative loaded values are clamped to 0 (`:102-110`).
- Original capability registration exposes the energy store for `SCC_STORAGE_BE` when the kind
  is energy (`network/SccCapabilities.java:38-42`); item and fluid capabilities use the same
  registration block.
- **Port difference:** `TileEntityEnergyVault` carries the same RF/FE methods at all directions
  and on its non-directional overloads, implements `canConnectEnergy` as always open, and is
  exposed to the controller battery pool through `VaultStorage.Batteries` (a
  `ControllerHooks.BatteryProvider`). Its endpoint respects connector flow reads/writes for the
  controller while direct RF in/out stays open as in the original capability. `RfEnergyBridge`
  ASM-generates a subclass that also implements the CoFH `cofh.api.energy` interfaces when that
  optional API is present at runtime; without CoFH on the classpath it implements none and still
  works. No CoFH API is a compile dependency.

---

## 5. Window, textures and texts

### 5.1 Window

The storage block reuses the Storage Connector screen (`SccStorageBlock.useWithoutItem`,
`SccStorageBlock.java:74-88`). In `client/screen/StorageConnectorScreen.java`:

- A bare/own storage block gets the rail “Empty out” action (`send(6)`): lines 187-216. A fluid
  connector (or non-item connector) gets the fluid drain action at lines 251-263. The menu
  handles action 6 as `drainIntoNetwork()` (`StorageConnectorMenu`; `SccStorageBlockEntity.java:
  481-673`). The port maps this to `ModNetwork.ACTION_DRAIN = 8` and
  `ConnectorActionMessage` → `VaultDrain.drain`, which temporarily changes the source connector
  flow to `IMPORT`, moves into the rest of the network and restores the previous flow.
- Tier frame/badge: `frameRgb()` returns `tierRgb(grade().tier())` and `frameBadge()` returns the
  tier name when the title does not already contain it (`StorageConnectorScreen.java:554-567`).
- Kind colours: `kindRgb` returns ITEM 6277624, FLUID 4164863, ENERGY 16734794, plus optional
  kinds 8116367/13073919/7332832 (`StorageConnectorScreen.java:569-578`).
- The fill display draws stored/capacity with unit text, a progress bar, a tight-fill warning at
  90% (`used * 10 >= total * 9`) and percentage (`renderFill`, `StorageConnectorScreen.java:
  719-765`). The core card draws a segmented fill column and Stored/Capacity/Free lines
  (`coreCard`, `:767-850`). Units are items/mB/FE per kind (`unit()`, `:865-874`); labels are
  `scc.gui.connector.core.stored/capacity/free`, `fill`, `fill.endless`, `fill.items`,
  `fill.mb`, `fill.fe` (`x/assets/scc/lang/en_us.json:1059-1071`; Portuguese
  `x/assets/scc/lang/pt_br.json:1059-1071`) and the drain tooltip keys at
  `en_us.json:1062-1064`, `6699` / `pt_br.json:1062-1064`, `6699`.
- The port's `vault/client/GuiVaultStorage` extends the existing 1.7.10 `GuiConnector`, keeping
  its flow, priority, filter and status widgets and adding the tier-coloured frame/title/badge,
  fill card, bar/percent and rail “Empty out” button. Client-only code stays in the `vault.client`
  package and is reached lazily from `GuiHandler.getClientGuiElement`.

### 5.2 Textures

The original assets are
`x/assets/scc/textures/block/{item,fluid,energy}_storage[_<tier>][_top|_bottom|_fill1..4].png`;
Singularity also has a `.png.mcmeta` for each animated texture (base, top, bottom and fill1..4).
These are the same naming rules as `StorageTier.blockName(family)` (`StorageTier.java:169-171`).
The port copied all 126 PNGs and 21 `.mcmeta` files for the three ported kinds to
`versions/1.7.10/src/main/resources/assets/scc_vault/textures/blocks/` (147 files) and registers
fresh icons on every resource reload in `BlockVaultStorage.registerBlockIcons`.

### 5.3 Texts

The original block names are in `x/assets/scc/lang/en_us.json:110-141` (energy `energy_storage*`,
fluid `fluid_storage*`, item `item_storage*`; Basic has no suffix) and their Portuguese
counterparts in `pt_br.json`. Tooltips use `scc.tip.storage.size` / `scc.tip.storage.endless` /
`scc.tip.storage.filled` (`en_us.json:6600-6602`, `pt_br.json:6600-6602`); fill/core/drain labels
are at `en_us.json:1059-1071`, `1062-1064`, and drain messages at `en_us.json:5688-5690`,
`6699-6700` (`pt_br.json` same lines). The port keeps these key names and texts in
`assets/scc_vault/lang/en_US.lang` and `pt_BR.lang`, covering the 18 block names, fill/core/drain
labels, tooltips and drain messages; its tests check that every block name and used key exists
in both languages and that `%s` placeholders match.

---

## 6. Recipes and upgrades

### 6.1 Crafting recipes

The three Basic storage recipes are ordinary shaped crafting recipes:

- `x/data/scc/recipe/item_storage.json:1-24`: pattern `IGI / GCG / IGI`, `I` iron ingot,
  `G` glass, `C` chest, result `scc:item_storage` x1.
- `x/data/scc/recipe/fluid_storage.json:1-24`: pattern `IGI / GBG / IGI`, `I` iron ingot,
  `G` glass, `B` bucket, result `scc:fluid_storage` x1.
- `x/data/scc/recipe/energy_storage.json:1-24`: pattern `IGI / GRG / IGI`, `I` iron ingot,
  `G` glass, `R` redstone block, result `scc:energy_storage` x1.

The port registers these three through `tier.SccRecipes.definitions(cable, connector,
itemStorage, fluidStorage, energyStorage)` / `SccRecipes.register(..., 6 args)` (called from
`SccPort.postInit` with `VaultStorage.baseItem(...)`). The existing 2-arg definitions overload
keeps the original nine cable/connector/tier-item recipes unchanged; tests assert both the
old 9 and the new 12 definitions.

### 6.2 Tier recipes and storage upgrades

- Higher tiers in 1.7.3 come from the Star Forge, not the crafting table:
  `x/data/scc/recipe/forging/{item,fluid,energy}_storage_red_dwarf.json:1-18` (input previous
  tier, matter `scc:red_dwarf_ember` x2 at lines 7-10, energy 20000 at line 15, tier `red_dwarf`
  at line 16, event `normal` at line 17), `_yellow_star.json:7-17` (`sun_core` x2, energy 80000,
  tier `yellow_star`, event `normal`), `_blue_giant.json:7-17` (`blue_plasma` x2, energy 320000,
  tier `blue_giant`, event `normal`), `_neutron_star.json:7-17` (`neutronium` x2, energy
  1,280,000, tier `neutron_star`, event `supernova`), `_singularity.json:7-17` (`dark_matter` x4,
  energy 5,120,000, tier `singularity`, event `collapse`). All three kinds (`item`, `fluid`,
  `energy`) use the same 15 file values.
  The port has no Star Forge or star-matter items yet, so those 15 forging recipes are not
  craftable in this task; only the three Basic recipes are in `SccRecipes`.
- The original also registers a `scc:storage_upgrade` shaped recipe serializer
  (`SccRegistry.java:102-103`) that copies `BLOCK_ENTITY_DATA` from any `SccStorageBlock` input to
  the result (`network/StorageUpgradeRecipe.java:15-39`). No supplied recipe JSON uses
  `"type": "scc:storage_upgrade"` (checked in `x/data/scc/recipe`), so no crafting-table storage
  upgrade recipe exists to port from the supplied data.
- In-game tier upgrades use the tier upgrade stones/`TierUpgradeItem`: it finds the same block
  family at the target tier (`SccRegistry.sameFamily`, `SccRegistry.java:646-690`), checks the
  current tier and stone cost (`TierUpgradeItem.java:42-90`), then calls
  `TierUpgrades.swap` (`:92-106`). `TierUpgrades.swap` saves the old block entity without
  metadata, replaces the block, loads the saved data into the new tile entity and verifies
  `contentSurvived` before accepting the swap (`TierUpgrades.java:76-130`); on failure it reverts
  the old block and data and returns false (`:117-130`). `SccStorageBlockEntity.copySettings` itself drops `store`
  (`SccStorageBlockEntity.java:763-768`) because settings copies are not content copies; the
  upgrade path uses the full saved tile entity.
- The port's `BlockVaultStorage` implements `Upgradable` for the same kind family and every
  tier, and its `TierUpgrades` full-NBT copy preserves contents, connector settings and filters,
  with the larger target tier capacity applied after load. `VaultUpgradeTest` covers item, fluid
  and energy upgrades and confirms contents/settings survive; `TierUpgrades` tests cover the
  existing stone/swap rules.

---

## 7. Port differences and not covered

- Only **Item**, **Fluid** and **Energy** storage are ported. The original also has Chemical,
  Source and Soul storage kinds (`SccStorageBlock.Kind`, `SccStorageBlock.java:131-148`); those
  kinds and their optional mod integrations are intentionally out of scope for this task.
- The original's server-config storage limits are not wired to the port yet; the built-in values
  in `StorageTier.java` match `SccServerConfig.java:153-194`.
- The original ticks storage blocks every 20 ticks to recompute fill; the port has no ticker
  (`canUpdate=false`) and recomputes fill on changes/load/validate and syncs the small connector
  packet from `ConnectorStatus` polls. This is a deliberate 1.7.10 performance choice, not an
  original behaviour.
- The original stores item counts as `int` (`SccItemStore.java:622`); the port stores `long`
  counts to satisfy the task's huge-count requirement. NBT `n` is correspondingly a long in the
  port, while legacy `int` values are accepted when reading.
- Packet-size protection: the original relies on the NeoForge update-tag mechanism (which strips
  `store`, `SccStorageBlockEntity.java:719-732`) and does not split dropped-item NBT. The port
  also strips `store` from `getDescriptionPacket`, and additionally splits an oversized dropped
  item's compressed `BlockEntityTag.store` into several valid block drops (`VaultStorage.dropStacks`,
  split threshold 28,000 compressed bytes) so 1.7.10's packet/NBT size limits cannot truncate a
  huge store.
- The original's exact server-config clamp lines and other optional kinds were only read where
  cited above; no game, dedicated server or client rendering was run for this research/testing
  task. Unit tests cover the store rules, NBT save/load, upgrade copy, network integration,
  drain, resources and recipes, but not the in-game GUI/renderer, real Forge fluid registry,
  CoFH runtime bridge, or chunk/network packet transport on a live server.
