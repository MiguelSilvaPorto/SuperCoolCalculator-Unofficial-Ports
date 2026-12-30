# Wrench

The Wrench ports Super Cool Calculator 1.7.3's `WrenchItem` behavior to every block registered by the
mod. Source of the original: `de/scc/calculator/network/WrenchItem.java`, `FrontTurn.java` and
`CableBusBlock.java` in the 1.7.3 source.

## Rules

- **Shift + right click** dismantles any block of this mod. The block's own drops are taken while its
  tile entity is still present (`getDrops`), then `setBlockToAir` runs the normal `breakBlock` side
  effects; ground drops made by those side effects are captured and given with the other drops.
  Nothing is dropped twice and nothing is lost.
- **Right click** turns any block with a front. A block with no front says `scc.msg.wrench.noturn`.
- Items go through `container/PlayerItems.give`: into the inventory first, to the ground only when
  the inventory is full. Creative mode still yields the drops; a full creative inventory drops the
  remainder rather than swallowing it.
- The break is posted once as a Forge `BlockEvent.BreakEvent` by `PartProtection.canBreak` with the
  real player. If the event is cancelled the block, tile entity, inventory and world are untouched.
- A block with hardness below 0 (Bedrock-like, for example `BlockStarlight`) is never broken by the
  wrench.
- On a cable, Shift + right click on a connector/terminal/monitor plate removes only that part (with
  its settings and, for a crafting panel, its grid contents) and leaves the cable in place. Clicking
  the cable itself dismantles the cable and all parts still attached to it.
- Other mods' blocks are refused with `scc.msg.wrench.nothing`. The wrench never intercepts another
  mod's item.

### Settings and item rules

- Every block with settings carries **settings only** in its block item, never contents. A block
  with all settings at their defaults drops the plain block item with no NBT, so it stacks with a
  freshly crafted item. Contents that are inventories, slots, modules or tools drop as separate item
  stacks; vaults keep their contents in the item (`BlockEntityTag.store`), split when needed, as the
  original does.
- New settings hosts use `BlockEntityTag.settings`. Existing item formats are preserved for the
  Storage Connector (connector keys at the root, facing omitted), Transfer Calculator
  (`TransferSettings` at the root), Processing Calculator (`settings`, `recipes`, `activeSlot` at
  the root), Breaking Calculator (tier, filters and settings at the root) and Wireless Receiver
  (`scc_link`, `scc_link_dim` at the root). Legacy `scc_parts:be` items still restore their whole
  tile once, including contents, and are not applied twice.
- Controller energy and upgrade-run extra data and Star Quarry energy are carried as
  `BlockEntityTag.energy` / `BlockEntityTag.upgradeRun` alongside the settings subcompound.
- Breaking, hand-breaking by a player and explosions all drop the block item while the tile still
  exists and run the same `breakBlock` content drops. `SettingsBlockContainer` centralises this;
  `harvestBlock` is a no-op because the item was already dropped.
- Creative pick-block returns settings only (never contents, energy or a vault store) and leaves the
  original block untouched.
- A picked-up Calculator Controller is placed as an ordinary controller: the new network elects its
  leader by dimension and position. Its own settings and energy come back, but it only supplies
  network rules (recipe rules, standing orders, timeout, compression) when it is the elected leader;
  otherwise it rests while keeping its own configuration.
- Items carrying real saved settings show the `scc.tip.settings_saved` line (gray) through a
  client-only `ItemTooltipEvent` handler, in both `en_US` and `pt_BR`. Store-only vault items, items
  carrying only energy and plain renamed items do not show it.

## Every block's item and drop behavior

The table lists every registered block instance family (132 instances in total). “Original 1.7.3”
is what the 1.7.3 source/loot tables actually do: every loot table copies `custom_name` and adds
facades; only the Requester stores `scc_quiet` in `custom_data`, the Wireless Receiver copies
`scc_link`/`scc_link_dim` from `custom_data`, `SccStorageBlock` attaches `BlockEntityTag.store`, and
`NetworkAntennaBlock`/`WirelessTransmitterBlock` drop upgrade items in `onRemove`. Only
`RequesterBlockEntity`, `TransferCalculatorBlockEntity` (custom name), `MiniSunBlockEntity` and
`WormholeGateBlockEntity` override implicit item components in the 1.7.3 jar; most original blocks
do **not** carry their settings in the item. This port deliberately goes further and preserves
every settings field listed below, while keeping default items plain.

| Block (registered instances) | Original 1.7.3 item / drop behavior | This port before task 107 | This port now (required) | Drops, contents and turn notes |
| --- | --- | --- | --- | --- |
| Cable (`BlockCable`, 1) | Plain cable item + custom name/facade. `CableBusBlock.getDrops` adds the cable item when present and each part/panel through its own block drops; crafting grid items drop separately. No cable settings on the cable item. | Cable/connector/panel items dropped separately; connector state was carried in its item, monitor panel items were plain, crafting grid dropped. | Cable item stays plain (no whole-cable settings); connector part item keeps its connector state; monitor panel items carry `BlockEntityTag.settings`; crafting panel items stay plain because grid stacks drop separately. | Hand/wrench/explosion collect the same part, panel and grid items. A part removed alone drops only that part (and its grid for a crafting panel). Not turnable. |
| Storage Connector (`BlockStorageConnector`, 1) | Plain block item + custom name/facade; original connector settings were tile NBT, not item components. | Connector root NBT (flow, priority, extraction priority, filter, filter-reads; facing omitted) and plain default. | Same root NBT format, default item plain; restore applies settings once; legacy `scc_parts:be` also restores. | Drops as connector item while tile exists; turns all six faces; tile facing follows metadata. |
| Storage Terminal (`BlockStorageTerminal`, 1) | Plain block item + custom name. No stored items. | Plain item; no settings. | Plain item; no settings. | No contents; turns horizontally north/south/west/east (`2→3→4→5→2`). |
| Calculator Controller (`BlockCalculatorController`, 1) | Plain block item + custom name; controller settings/energy were not item components. | Plain item; settings and energy lost on pickup. | `BlockEntityTag.settings` (recipe rules, standing orders, compression mode, order timeout, upgrade priority) plus `BlockEntityTag.energy` and `BlockEntityTag.upgradeRun` extras; default item is plain. Creative pick-block omits energy/run. | On placement settings and energy/run restore; join rules follow `ControllerRules`/`ControllerElection` (see Rules). Not turnable. |
| Transfer Calculator (`BlockTransferCalculator`, 6 tiers) and Wall Transfer Calculator (`BlockWallTransferCalculator`, 6) | Plain block item + custom name (Transfer block entity only preserves a custom name component; settings stayed in tile NBT). | Root `TransferSettings` NBT (mode, sides, redstone, blacklist, filters, craft exports, order loud, energy); default item plain. | Same root format; every setting kept and default item plain. | Active bit not kept in the drop; turns all six faces keeping active metadata; `wake()` called. |
| Processing Calculator (`BlockProcessingCalculator`, 6) and Wall Processing Calculator (`BlockWallProcessingCalculator`, 6) | Plain block item + custom name; original `ProcessingCalculatorBlock` drained machine/workstation contents on remove; settings/recipes were not item components. | Root `{settings, recipes, activeSlot}`; default state still wrote NBT before this task. | Root format kept; settings and taught recipe book preserved; default state now drops the plain item. Pending returns drop as items via `onBroken()`. | Active bit is not kept; turns all six faces keeping active bit; running task finishes at its original machine. |
| Breaking Calculator (`BlockBreakingCalculator`, 6) | Plain block item + custom name; `BreakingCalculatorBlock.onRemove` dropped the held tool; settings stayed in tile NBT. | Root state included settings and runtime status; tool dropped separately. | Root settings only (tier, filters, redstone, keep-tool, overdrive on/step/credit/starved); status/refusal/cooldown/active and tool excluded; default item plain. Tool still drops as an item. | Turns horizontally (`2→3→4→5→2`) keeping active bit. |
| Calculation Crafter (`BlockCalculationCrafter`, 6), Big/Huge Great Crafter (`BlockGreatCrafter`, 6+6), Crafter Lattice (`BlockCrafterLattice`, 1), Crafter Spire (`BlockCrafterSpire`, 1) | Plain block item + custom name; plans/jobs/multiblock state were not item contents; breaking unforms the structure. | Plain item; same unform behavior. | Plain item; no settings. | `unformStructure` clears formed bits only; rollback leftovers are captured if a break triggers them. Not turnable. |
| Stellar Distributor (`BlockStellarDistributor`, 6) | Plain block item + custom name/facade; `StellarDistributorBlockEntity.dropContents` dropped module/upgrade stacks; distributor settings stayed in tile NBT. | Plain item; modules dropped; distributor settings lost. | `BlockEntityTag.settings` (linked mode, include batteries, reserve, links, excluded); default item plain. Modules remain separate drops. | Modules drop as item stacks; turns? No turn rule (not in `canTurn`). |
| Starlight Lamp/Glass (`BlockStarlightLamp`/`BlockStarlightGlass`, 5+5) | Plain block item + custom name. | Plain item. | Plain item. | Normal own drop. Not turnable. |
| Starlight Path / double path (`BlockStarlightPath`, 5 half + 5 double) | Plain block item + custom name; double drops two slabs. | Plain item / two slabs. | Plain item / two slabs. | Normal slab drop. Not turnable. |
| Star Forge core (`BlockStarForge`, 1) | Plain block item + custom name; `breakBlock` unforms nearby frames/pylons and drains the five slots. | Plain item; slots drained. | Plain item; no settings; slots still drop as items. | Five slots drain to captured/ground items. Not turnable. |
| Star Forge Frame (`BlockStarForgeFrame`, 1), Focus Pylon (`BlockFocusPylon`, 1) | Plain block item + custom name; only notifies nearby core. | Plain item. | Plain item. | No settings/contents. Not turnable. |
| Star Anvil (`BlockStarAnvil`, 1) | Plain block item + custom name; `breakBlock` drops slots 0 and 1. | Plain item; slots drained. | Plain item; no settings; slots still drop. | Turns `0→1→3→2→0` preserving high bits. |
| Starlight (`BlockStarlight`, 1) | Hardness `< 0`; never broken, no drops. | Never broken by wrench/hand drops none. | Same. | Not turnable. |
| Interface (`BlockInterface`, 1) | Plain block item + custom name; `dropContents` dropped buffer/returns (or returned to network); filter/amount/owner were not item components. | Plain item; buffer/returns dropped; filter/amount lost. | `BlockEntityTag.settings` (filter templates, amounts); buffer and returns still drop as items; owner UUID is not carried. Default item plain. | Turns horizontally (`2→3→4→5→2`). |
| Requester (`BlockRequester`, 1) | Plain item + custom name + custom_data `scc_quiet` (loot table copies custom_data); row settings stayed in tile NBT. | Plain item; rows/quiet lost. | `BlockEntityTag.settings` (row item/amount/interval/batch/enabled and quiet); owner UUID not carried; default item plain. | Turns horizontally (`2→3→4→5→2`). |
| Redstone Emitter (`BlockRedstoneEmitter`, 1) | Plain block item + custom name; settings were tile NBT. | Plain item; settings lost. | `BlockEntityTag.settings` (item, amount, mode); default plain. | Lit state is not an item setting. Not turnable. |
| Wall Redstone Emitter (`BlockWallRedstoneEmitter`, 1) | Plain block item + custom name; settings were tile NBT. | Plain item; settings lost. | Same `BlockEntityTag.settings` as Redstone Emitter; default plain. | Turns all six faces preserving lit bit (`8`). |
| Toggle Bus (`BlockToggleBus`, 1) | Plain block item + custom name; does not drop cable parts. | Plain item. | Plain item. | Not turnable. |
| Item Collector (`BlockItemCollector`, 1) | Plain block item + custom name; settings were tile NBT. | Plain item; settings lost. | `BlockEntityTag.settings` (range, every, filter, blacklist); default plain. | Not turnable. |
| Constructor (`BlockConstructor`, 1) | Plain block item + custom name; settings were tile NBT. | Plain item; settings lost. | `BlockEntityTag.settings` (filter, blacklist, mode, order, every); default plain. | Turns all six faces via `PartFrontTurn`. |
| Destructor (`BlockDestructor`, 1) | Plain block item + custom name; tool dropped through `dropTool`; settings were tile NBT. | Plain item; tool dropped; settings lost. | `BlockEntityTag.settings` (filter, blacklist, every); held tool still drops as an item; default plain. | Turns all six faces via `PartFrontTurn`. |
| Sky Harvester basic/Big/Huge (`BlockSkyHarvester`, 1+1+1) | Plain block item + custom name; original dropped lens/output/contents on break; photon/hide-beams settings stayed in tile NBT. | Plain item; core slots drained; settings lost. | `BlockEntityTag.settings` (Photon, HideBeams); slots drain as item stacks; default plain. | Not turnable. |
| Harvester Mast / Mirror (`BlockHarvesterMast`/`BlockHarvesterMirror`, 1+1) | Plain block item + custom name; notifies nearby cores. | Plain item. | Plain item. | Not turnable. |
| Star Quarry (`BlockStarQuarry`, 6 tiers) | Plain block item + custom name/facade; `StarQuarryBlock.onRemove` dropped cards/buffer/overflow/fill/survey; area/running/refill/replace/energy stayed in tile NBT. | Item with facing damage; slots and overflow dropped; settings and energy lost. | `BlockEntityTag.settings` (Area, Running, Refill, ReplaceFluids) plus `BlockEntityTag.energy`; default item plain; slots/overflow/fill/survey still drop as items; facing damage kept. Creative pick-block settings only, no energy. | Turns `0→2→3→1→0` preserving active bit `4`; engine facing/sync updated. |
| Crafting Terminal (`BlockCraftingTerminal`, 1), Wall Terminal (`BlockTerminalPanel` false, 1), Wall Crafting Terminal (`BlockTerminalPanel` true, 1) | Plain block item + custom name; crafting grids dropped through original grid drops. | Plain item; crafting grid dropped; patterns forgotten. | Plain item; no settings (grid stacks drop as items, patterns are not carried). | Block crafting terminal turns horizontally (`2→3→4→5→2`); wall panels turn all six faces (`0..5`). |
| Network Antenna (`BlockNetworkAntenna`, 1) | Plain block item + custom name/facade; `onRemove` dropped range/infinite/dimensional upgrade items. | Plain item + upgrade items already dropped. | Plain item; upgrade items still drop (not item settings); default plain. | Not turnable. |
| Wireless Transmitter (`BlockWirelessTransmitter`, 1) | Plain block item + custom name/facade; `onRemove` dropped range/infinite/dimensional upgrade items. | Plain item + upgrade items already dropped. | Plain item; upgrade items still drop; default plain. | Not turnable. |
| Wireless Receiver (`BlockWirelessReceiver`, 1) | Item carries `scc_link`/`scc_link_dim` in custom_data (loot table copies custom_data). | Root `scc_link`/`scc_link_dim` item NBT. | Same root format preserved; default unlinked item is plain. | Not turnable. |
| Monitors (`BlockMonitor`: storage/crafting/calculator, 3) | Plain block item + custom name; monitor watched/report/display settings stayed in tile NBT. | Plain item; watched/report/display settings lost. | `BlockEntityTag.settings`: storage watched item/fluid + Display3d; calculator Report + Slot + Display3d; crafting monitor has no item settings (job lines are runtime). Counts/rates excluded; default plain. | Turns all six faces; `MonitorWalls.changed()`. |
| Energizing Socket (`BlockEnergizingSocket`, 1) | Plain block item + custom name; `drainRods` drops rods and releases buffered energy to the network (unaccepted remainder lost as original). | Plain item; rods drained; no item settings. | Plain item; rods still drop as items; no settings. | Not turnable. |
| Gravity Lift (`BlockGravityLift`, 1) | Plain block item + custom name; energy and beam distance stayed in tile NBT. | Plain item; beam and energy lost. | `BlockEntityTag.settings` (`LiftUp` when non-zero) plus `BlockEntityTag.energy`; default item plain. Creative pick-block is settings only, no energy. | Hand/wrench/explosion drop settings and energy; placement restores both. Not turnable. |
| Logic Calculator (`BlockLogicCalculator`, 1) | Plain block item + custom name; plan stayed in tile NBT. | Plain item; plan lost. | `BlockEntityTag.settings` (`plan` text); default item plain. Creative pick-block is settings only. | Hand/wrench/explosion drop settings; placement restores the plan, facing and owner. Not turnable. |
| Vaults (`BlockVaultStorage`, 3 kinds × 6 tiers = 18) | Item carries `BlockEntityTag.store` with contents (split when compressed NBT exceeds 28,000 bytes); original connector settings stayed in tile NBT. | Item carried store only; connector settings lost; creative pick-block copied store. | `BlockEntityTag.store` kept (conserve contents exactly once, split as before) plus `BlockEntityTag.settings` (connector flow/priority/extraction priority/filter-reads/filter); default empty vault item plain. Creative pick-block is settings only and never copies or empties store. | Hand/wrench/explosion drop store+settings; creative breaking a non-empty vault still drops its store item. Not turnable. |

Counts: 4 base network blocks + 12 transfer (full/wall) + 12 processing (full/wall) + 6 breaking +
20 crafters + 6 distributors + 20 deco + 4 forge + 1 Starlight + 1 Gravity Lift + 1 Logic Calculator +
8 parts + 11 sky + 9 terminals + 1 socket + 18 vaults = 134 registered block instances (including the
hidden double paths and all tiers).

### Direct drop capture sites

`parts/WrenchDrops` collects direct stacks during one wrench dismantle. The break paths of
`BlockCable`, `BlockStarAnvil`, `BlockStarForge`, `BlockSkyHarvester`, `BlockStarQuarry`,
`BlockEnergizingSocket`, `TileEntityStellarDistributor.dropModules`, `TileEntityInterface.dropStack`,
`PartMachineLogic.spawnDropped`, `TileEntityBreakingCalculator.dropOnGround/dropTool`,
`TileEntityProcessingCalculator.onBroken`, `CraftingDrops.drop` and `CrafterDrops.dropAt` call
`WrenchDrops.record` first; with no active wrench they behave exactly as before (entities spawned
in the world).

## Turning order

- Six-way blocks (`BlockStorageConnector`, `BlockWallRedstoneEmitter`, `BlockMonitor`,
  `BlockTerminalPanel`, `BlockProcessingCalculator`/wall, `BlockTransferCalculator`/wall,
  `BlockConstructor`, `BlockDestructor`): facing `0..5` → `(facing + 1) % 6`; metadata bits above
  `7` (lit/active) are preserved. `BlockTerminalPanel` uses this six-way order.
- Horizontal blocks (`BlockInterface`, `BlockRequester`, `BlockStorageTerminal`/crafting terminal,
  `BlockBreakingCalculator`): ForgeDirection `2→3→4→5→2`; active bit `8` preserved.
- Star Quarry metadata `0..3` (N/E/S/W): `0→2→3→1→0`; active bit `4` preserved.
- Star Anvil metadata `0..3` (S/W/N/E): `0→1→3→2→0`; bits above `3` preserved.

All of them emit `scc.msg.wrench.turned` with the translated side name; every other block emits
`scc.msg.wrench.noturn`. Turning invalidates `NetworkCache`, updates the Storage Connector tile
facing, Star Quarry engine facing, wakes Processing/Breaking/Transfer calculators and notifies
monitor walls.
