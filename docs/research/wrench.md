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

## Dismantle and drop table

"Contents drop" lists extra stacks spawned by `breakBlock` (captured by the wrench, or spawned on the
ground on a hand break). Every block also drops its own block item unless noted.

| Block (registered instances) | Drops and where contents go | Turn / order notes |
| --- | --- | --- |
| Cable (`BlockCable`, 1) | Cable item (if the block has a cable) plus one connector item per connector and one panel item per terminal/monitor, each while the cable tile exists. Crafting panels drop their grid through `CraftingDrops`. A part/panel removed alone drops only that part; a removed crafting panel also drops its grid. A part-only cable with no cable left removes its block without a cable drop. | Not turnable. Hand break got a `removedByPlayer` drop-before-remove hook so its drops equal the wrench. |
| Storage Connector (`BlockStorageConnector`, 1) | Connector item with its `ConnectorState` NBT (flow, priority, extraction priority, filter, reads/hides flags) from `getDrops` while the tile exists. | Turns all six faces. The tile facing follows the metadata. |
| Storage Terminal (`BlockStorageTerminal`, 1) | Block item. The storage terminal stores no items. | Turns horizontally north/south/west/east (`2→3→4→5→2`). |
| Calculator Controller (`BlockCalculatorController`, 1) | Block item only. Its energy/controller state is not item contents; `breakBlock` invalidates the network cache. | Not turnable. |
| Transfer Calculator (`BlockTransferCalculator`, 6 tiers) and Wall Transfer Calculator (`BlockWallTransferCalculator`, 6) | Block item with `TransferSettings` NBT (mode, sides, redstone, blacklist, filters, energy, etc.) captured before removal; hand break remembers the same settings in `breakBlock`. Active bit is not kept in the drop. | Turns all six faces, keeping the active metadata bit. `TileEntityTransferCalculator.wake()` is called. |
| Processing Calculator (`BlockProcessingCalculator`, 6) and Wall Processing Calculator (`BlockWallProcessingCalculator`, 6) | Block item with `TileEntityProcessingCalculator.captureState()` (settings, recipe book, active slot); pending returns from `onBroken()` are captured/ground-dropped. Active bit is not kept in the drop. | Turns all six faces, keeping the active metadata bit. `wake()` is called; a running task uses `ProcessingEngine.worksElsewhere` and finishes at the machine where it began (see `OrderSafetyTest`). |
| Breaking Calculator (`BlockBreakingCalculator`, 6) | Block item with `TileEntityBreakingCalculator.captureState()` (tool, filters, redstone, keep/overdrive settings); the held tool drops separately through `dropTool` and is captured by the wrench. | Turns horizontally (`2→3→4→5→2`) keeping the active bit. |
| Calculation Crafter (`BlockCalculationCrafter`, 6), Big/Huge Great Crafter (`BlockGreatCrafter`, 6+6), Crafter Lattice (`BlockCrafterLattice`, 1), Crafter Spire (`BlockCrafterSpire`, 1) | Block item. Crafter plans/jobs and multiblock assembly state are not item contents; breaking a Great Crafter or a lattice/spire part unforms the structure (`unformStructure`), which clears formed bits only. `CrafterDrops.dropAt` rollback leftovers are captured if a break path triggers them. | Not turnable. |
| Starlight Lamp/Glass (`BlockStarlightLamp`/`BlockStarlightGlass`, 5+5) | Block item (normal own drop). | Not turnable. |
| Starlight Path / double path (`BlockStarlightPath`, 5 half + 5 double) | Half path drops one path slab; double path drops two path slabs as its slab drop. | Not turnable. |
| Star Forge core (`BlockStarForge`, 1) | Block item; `breakBlock` clears the formed bit on nearby frames/pylons (`TileEntityStarForge.unform`) and drains the five slots through `drain` (captured/ground). | Not turnable. |
| Star Forge Frame (`BlockStarForgeFrame`, 1), Focus Pylon (`BlockFocusPylon`, 1) | Block item; `breakBlock` only notifies the nearby core. | Not turnable. |
| Star Anvil (`BlockStarAnvil`, 1) | Block item; `breakBlock` drains slots 0 and 1 (captured/ground). | Turns `0→1→3→2→0` (south/west/north/east metadata order) preserving high bits. |
| Starlight (`BlockStarlight`, 1) | Hardness `< 0`: never broken, no drops. | Not turnable. |
| Interface (`BlockInterface`, 1) | Block item; `breakBlock` calls `dropContents()`: buffered/leftover stacks and the returns list drop (or go back to the network if online) through `dropStack` (captured/ground). Filter/amount/owner settings are not item NBT in the block's own drop path. | Turns horizontally (`2→3→4→5→2`). |
| Requester (`BlockRequester`, 1) | Block item; settings/owner are not item NBT. | Turns horizontally (`2→3→4→5→2`). |
| Redstone Emitter (`BlockRedstoneEmitter`, 1) | Block item. | Not turnable. |
| Wall Redstone Emitter (`BlockWallRedstoneEmitter`, 1) | Block item. | Turns all six faces, preserving the lit bit (`8`). |
| Toggle Bus (`BlockToggleBus`, 1) | Block item (does not drop cable parts). | Not turnable. |
| Item Collector (`BlockItemCollector`, 1) | Block item; settings are not item NBT. | Not turnable. |
| Constructor (`BlockConstructor`, 1) | Block item; settings are not item NBT. | Turns all six faces via `PartFrontTurn`. |
| Destructor (`BlockDestructor`, 1) | Block item; the held tool drops through `dropTool` → `PartMachineLogic.spawnDropped` (captured/ground). Settings are not item NBT. | Turns all six faces via `PartFrontTurn`. |
| Sky Harvester basic/Big/Huge (`BlockSkyHarvester`, 1+1+1) | Block item; `breakBlock` unforms mast/mirror metadata and drains the harvester core slots (lenses/output) through `drain` (captured/ground). | Not turnable. |
| Harvester Mast / Mirror (`BlockHarvesterMast`/`BlockHarvesterMirror`, 1+1) | Block item; `breakBlock` notifies nearby cores. | Not turnable. |
| Star Quarry (`BlockStarQuarry`, 6 tiers) | Block item with facing damage (`getDrops` uses `facingOf(metadata)`); `breakBlock` drains engine slots and overflow through `drain` (captured/ground). Active bit is not item data. | Turns `0→2→3→1→0` (north/south/west/east facing) preserving the active bit (`4`). The tile engine facing and sync are updated. |
| Crafting Terminal (`BlockCraftingTerminal`, 1), Wall Terminal (`BlockTerminalPanel` false, 1), Wall Crafting Terminal (`BlockTerminalPanel` true, 1) | Block item; the crafting terminal and wall crafting terminal grids drop through `CraftingDrops` (captured/ground). | The block crafting terminal turns horizontally (`2→3→4→5→2`); the two wall panels turn all six faces (`0..5`). |
| Network Antenna (`BlockNetworkAntenna`, 1) | Block item plus range upgrade stack (`TierItems.RANGE_UPGRADE`, count = range upgrades), infinite upgrade and dimensional upgrade while the antenna tile exists. Hand break drops them in `removedByPlayer`. | Not turnable. |
| Wireless Transmitter (`BlockWirelessTransmitter`, 1) | Block item plus range upgrade stack, infinite upgrade and dimensional upgrade while the transmitter tile exists. Hand break drops them in `removedByPlayer`. | Not turnable. |
| Wireless Receiver (`BlockWirelessReceiver`, 1) | Block item carrying its `WirelessLink` NBT while the receiver tile exists. Hand break drops it in `removedByPlayer`. | Not turnable. |
| Monitors (`BlockMonitor`: storage/crafting/calculator, 3) | Block item. Watched item/report/display state is not item NBT; `breakBlock` calls `MonitorWalls.changed()`. | Turns all six faces. |
| Energizing Socket (`BlockEnergizingSocket`, 1) | Block item; `breakBlock` drains rods (`drainRods`, captured/ground) and releases buffered energy to the network (unaccepted remainder is lost, as in the original). | Not turnable. |
| Vaults (`BlockVaultStorage`, 3 kinds × 6 tiers = 18) | Block item(s) with `BlockEntityTag.store` containing item/fluid/energy contents while the tile exists; contents are split over multiple block items when the compressed NBT would exceed 28000 bytes. Empty vault drops one plain block item. Hand break drops in `removedByPlayer`. | Not turnable. |

Counts: 16 network blocks + 12 wall processing/transfer + 6 breaking + 20 crafters + 20 deco + 6
distributors + 4 forge + 1 Starlight + 8 parts + 11 sky + 9 terminals + 1 socket + 18 vaults = 132
registered block instances (including the hidden double paths and all tiers).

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
