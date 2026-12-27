# More terminals, panels, wireless and monitors (Super Cool Calculator 1.7.3)

Read-only study for the 1.7.10 port. Sources are relative to the supplied 1.7.3 tree
(`fonte-1.7.3/de/scc/calculator/` and `x/`); line numbers belong to those files. The
decompiled original is for 1.21.1/NeoForge and uses block states, components, capabilities
and `ItemStack` counts; the port translates the same values and rules to 1.7.10 APIs
(`Block`, metadata, `TileEntity`, `IInventory`, `ItemStack`, NBT). No code, textures or
texts from 2.0.0 or newer were used.

## 1. Crafting Terminal

### Block, tile entity and window

- `CraftingTerminalBlock` opens `CraftingTerminalMenu` on use and drops the grid on
  removal (`CraftingTerminalBlock.java:25, 39, 41-43, 55, 61-63`). It extends `Block`
  with `FACING` and `FACADE_SHELL`, hardness 2.0, resistance 6.0, metal sound, no occlusion
  (`SccRegistry.deviceProps()`, `panelProps()`); blockstate `crafting_terminal.json` and model
  `models/block/crafting_terminal.json` use the six `crafting_terminal_*` textures.
- `CraftingTerminalBlockEntity extends TerminalBlockEntity` keeps a 3×3 `gridItems`
  (`NonNullList<ItemStack>` size 9), a 9-slot `pattern` of `StackKey`, a `gridVersion`
  (`long`, starts 0) and `pickedRecipe` (`CraftingTerminalBlockEntity.java:20-25`). `dropGrid()`
  drops every non-empty grid stack and clears it (`:37-49`). `gridAt/hasGridItems` read it
  (`:108-119`). NBT keys are `pattern` (list of `{s, i}` where `i` is encoded `StackKey`),
  `pickedRecipe` and `grid` (`ContainerHelper.saveAllItems`, count-included) and loading bumps
  `gridVersion` (`:122-168`); grid writes bump `gridVersion` and mark dirty (`:173-226`).
  There is no block tick of its own (`serverTick` only flushes the dirty grid every 10 ticks,
  `:100-106`).
- `CraftingTerminalMenu` constants: result/grid/inventory positions `GRID_SLOT_X=26`,
  `GRID_SLOT_Y=92`, `INV_Y=152`, side layout when `cols >= 16` (`:38-44, 78-124`), default rows
  3, min 2, max 16 (`:78-80`), `shift = (rows-3)*18`; `gridX(cols)=26+half`, `gridY=92`,
  `resultX=gridX+90`, `resultY=gridY+18`, `invX/invY` (`:103-125, 218-233`). Actions:
  `ACTION_REFILL=2000000`, `ACTION_CLEAR=2000001` (`:46-47`); refill timer 20 ticks (`:68-69`),
  refill when a pattern slot is empty (`:510-556`), clear moves grid back to network and clears
  patterns (`:619-647`), shift-click on player slots stores into network (`:797-808`),
  shift-click on result crafts repeatedly while the result fits (loop limit 64, max stack
  size check, `:809-853`), `removed()` returns a non-shared grid to the network (`:875-905`).
- Result slot `NetworkResultSlot.onTake` consumes the recipe and calls `refillFromNetwork()`
  (`:946-951`). 1.7.10 recipe lookup is `CraftingManager.findMatchingRecipe`; container/tool
  leftovers follow the 1.7.10 `SlotCrafting.onPickupFromSlot` rule
  (`Item.hasContainerItem`/`getContainerItem`/`doesContainerItemLeaveCraftingGrid`) so buckets
  and tools are kept, never deleted.
- Text: `scc.gui.crafting_terminal.title` = "Crafting Terminal" / PT "Terminal de Fabricação"
  (`en_us.json:1304`), clear "Clear"/"Limpar" and tip "Put the grid back into the network"
  (`:1297-1298`), block "Crafting Terminal" (`:99`, PT `pt_br.json:99`), tooltip
  `scc.tip.crafting_terminal` ("Terminal with a crafting grid - the ingredients come straight
  from the network.", `:6485`).
- Recipe `data/scc/recipe/crafting_terminal.json`: `ITI`, I=iron ingot, T=terminal; reverse
  panel recipe `crafting_terminal_from_wall.json`: shapeless `crafting_terminal` → `terminal`
  equivalent from `wall_crafting_terminal` → `crafting_terminal`.
- Power cost 150 hundredths FE/t (`SccPower.java:63-64`), i.e. 1.5 FE/t at power factor 100.

### NEI transfer

The original ships JEI/EMI transfer handlers; 1.7.10 NEI exposes
`codechicken.nei.api.API.registerGuiOverlayHandler(GuiContainer subclass, IOverlayHandler,
"crafting")` and `IOverlayHandler.overlayRecipe(GuiContainer, IRecipeHandler, int, boolean)`
with `IRecipeHandler.getIngredientStacks(int)` returning `PositionedStack`s
(`relx/rely/items`, shaped handler places them at `25 + col*18`, `6 + row*18`). The port calls
this API only by reflection after `Loader.isModLoaded("NotEnoughItems")`; without NEI the
adapter class is never loaded and compilation/runtime need no NEI dependency.

## 2. Wall panels (`wall_terminal`, `wall_crafting_terminal`)

- `WallTerminalBlock extends TerminalBlock` and `WallCraftingTerminalBlock extends
  CraftingTerminalBlock`; both implement `SimpleWaterloggedBlock, CablePart`
  (`WallTerminalBlock.java:25`, `WallCraftingTerminalBlock.java:25`). They share the same
  tile entity/menu as their full block and are hosted as parts of a `CableBusBlockEntity`
  (`docs/research/network-blocks.md` §1.1-1.2).
- Shape `WallPanel`: plate inset 2 px, thickness 2 px: box `[2,2,0]-[14,14,2]` turned to
  `FACING`; neck `[6,6,2]-[10,10,6]` when hosted with a cable; plus the cable core/arms when
  present (`WallPanel.java:20-37, 49-84`). `PanelProps` adds `NECK` and `FLIPPED`; `FLIPPED`
  is set only for screen panels on a host without a cable (`PanelProps.java:11-46`).
- Placement (`PanelPlacement.java:34-145`): clicking a cable/cable part without sneaking
  puts the part into that same cable block on the clicked side, or into the adjacent block
  facing back if that side is already occupied; otherwise places the panel block in the
  adjacent cell with facing opposite the clicked block. Model `wall_terminal.json` uses
  `[2,2,0.2]-[14,14,2]` and terminal textures; `wall_crafting_terminal.json` uses crafting
  terminal textures. Inventory display rotation 25°/205°, translation -2.77/2.51, scale 0.95
  (`models/item/wall_terminal.json`, `wall_crafting_terminal.json`).
- Recipes: shapeless `terminal` → `wall_terminal` (`wall_terminal.json`); shapeless
  `crafting_terminal` → `wall_crafting_terminal` (`wall_crafting_terminal.json`); reverse
  shapeless recipes `terminal_from_wall.json`, `crafting_terminal_from_wall.json`.
- Names/tooltips: "Terminal Panel"/"Painel Terminal", "Crafting Terminal Panel"/"Painel
  Terminal de Fabricação" (`en_us.json:225, 239`; `pt_br.json:225, 239`), tips at
  `en_us.json:6624, 6628`.

## 3. Wireless terminals and the Network Antenna

- `WirelessTerminalItem` has `crafting` flag; use opens the terminal (`WirelessAccess.open`)
  and sneak+use is reserved for the restock window (`WirelessTerminalItem.java:24-46`).
  Item names "Wireless Terminal"/"Terminal Sem Fio", "Wireless Crafting Terminal"/"Terminal
  de Fabricação Sem Fio" (`en_us.json:378-379`; `pt_br.json:378-379`), tips at
  `en_us.json:6632-6633`.
- Link NBT on the item: `scc_antenna` long packed `BlockPos` and `scc_dim` dimension resource
  string (`WirelessAccess.java:28-67, 190-215`). Shift-clicking a terminal into storage is
  refused while it is open (`WirelessAccess.java:117-131`). `findTerminal` searches main and
  off hand, then the inventory (`:140-161`); `stillValid` re-finds a linked terminal and checks
  the antenna and range, loading the chunk at most every 40 ticks (`:254-274`).
- `NetworkAntennaBlockEntity extends CraftingTerminalBlockEntity`: base range 32 blocks,
  +32 per Range Upgrade, max 8 upgrades; `infinite` = unlimited in the own dimension;
  `dimensional` = unlimited across dimensions (`NetworkAntennaBlockEntity.java:17-22, 41-59,
  70-115`); NBT keys `range`, `dimensional`, `infinite` (`:150-168`). Range check: dimensional
  → true; wrong dimension → false; infinite → true; else distance² ≤ range²
  (`WirelessAttach`/`WirelessAccess.inRange`, `WirelessAccess.java:172-188`). Antenna block:
  model boxes base `[3,0,3]-[13,1.5,13]`, mast and cross arm (`NetworkAntennaBlock.java:43-46`),
  right-click with any `WirelessTerminalItem` links it, Range/Infinite/Dimensional upgrade
  items are consumed up to limits, sneak+empty-hand returns them and breaking drops them
  (`NetworkAntennaBlock.java:98-125, 165-217`).
- Recipes: `network_antenna.json`: ` E /IRI/IDI` (E ender pearl, I iron ingot, R redstone,
  D diamond). `wireless_terminal.json`: `GEG/GTG/GGG` (G gold ingot, E ender pearl,
  T terminal). `wireless_crafting_terminal.json`: shapeless wireless terminal + crafting
  table.
- Power: antenna 200 + reach cost hundredths FE/t (`SccPower.java:61-62`); reach cost is
  9600 if dimensional, else 4000 if infinite, else `rangeUpgrades * 400` (`:30-32, 100-106`).
  Thus one Range Upgrade adds 4 FE/t, infinite adds 40 FE/t, dimensional adds 96 FE/t
  (`scc.tip.range_upgrade`, `infinite_range_upgrade`, `dimensional_upgrade` texts).

## 4. Wireless Transmitter and Receiver

- `WirelessTransmitterBlock`/`WirelessReceiverBlock` shapes: base box `[5,0,5]-[11,11,11]`
  and mast `[2,4,7]-[14,16,9]` (`WirelessTransmitterBlock.java:44`,
  `WirelessReceiverBlock.java:44`); active textures `wireless_*_active.png` (mcmeta
  animation) and inactive/base textures. Transmitter range state has the same 32/+32/8,
  infinite and dimensional rules and NBT keys as the antenna
  (`WirelessTransmitterBlockEntity.java:20-27, 41-117, 234-258`).
- Binding: right-click the transmitter with a Wireless Receiver item splits one receiver,
  writes the transmitter pos/dimension into it (`WirelessLink.write`, keys `scc_link`,
  `scc_link_dim`, `WirelessLink.java:24-42`) and gives it back/inventory/drop
  (`WirelessTransmitterBlock.java:81-95`). Placing that receiver copies the link into its
  block entity (`WirelessReceiverBlock.java:96-113`, `WirelessReceiverBlockEntity.java:92-100`).
  Receiver state enum UNLINKED/ASLEEP/GONE/OUT_OF_RANGE/LINKED and messages are in
  `WirelessReceiverBlockEntity.java:41-93, 115-143`, `WirelessReceiverBlock.java:139-190`;
  sneak+use on receiver or receiver with linked item relinks/clears. Transmitter keeps a
  bounded set of known receivers (max 256) with heartbeats every 20 ticks and timeout 100
  ticks (`WirelessTransmitterBlockEntity.java:23-24, 139-178, 232-248`). Both ends must be
  chunk-loaded; unloaded positions are never loaded by the link (`:140-155`).
- Breaking/removing either block drops its installed upgrades/receiver link; the receiver
  drops with its link NBT (`WirelessTransmitterBlock.java:174-198`,
  `WirelessReceiverBlock.java:86-94`). Names/tips/tooltips: `en_us.json:246-247, 6633-6635`;
  `pt_br.json:246-247`. Recipes: `wireless_transmitter.json` ` E /IAI/IDI` and
  `wireless_receiver.json` `IDI/IAI/ E ` with A=network antenna, E=ender eye, I=iron ingot,
  D=diamond.
- Power: transmitter 200 + reach cost, receiver 200 hundredths FE/t
  (`SccPower.java:57-60`).

## 5. Storage Monitor and Crafting Monitor

- Both are wall/cable panel blocks with full 16×16×3 plate and neck box
  `[5,5,3]-[11,11,11]` for facing north (`StorageMonitorBlock.java:46-62`,
  `CraftingMonitorBlock.java:38-54`). Model `storage_monitor.json`/`crafting_monitor.json`
  is box `[0,0,0]-[16,16,3]` with front/back/side/top textures; `.mcmeta` animation files
  exist for front frames.
- `StorageMonitorBlockEntity`: watched item key (`watched` string), watched fluid string,
  energy/source/soul modes, count, reserved count, rate per minute over a 60-sample window,
  sample every 20 ticks (energy every 10), flash constants and display 2D/3D; right/left
  click drawer behavior (hand out stack/one, take in stack, sneak adds all matching;
  empty watched item adopts first inserted item; sneak+empty hand clears; battery switches
  to power display) (`StorageMonitorBlockEntity.java:27-56, 196-250, 308-405, 578-691`,
  `StorageMonitorBlock.java:119-200`). Storage monitor shows count + rate, colors
  `SccGui.TEXT/BAD/FAD` and flash (`StorageMonitorRenderer.java`).
- `CraftingMonitorBlockEntity`: up to 6 job lines (`MAX_LINES=6`), fills from active craft
  jobs of terminals in network every 20 ticks, `slot` 0..9, `display3d`, wall merging; right
  click opens the network report (`CraftingMonitorBlockEntity.java:17-45, 101-222`,
  `CraftingMonitorBlock.java:111-131`).
- Names/tooltips: `en_us.json:98-99, 210, 6484, 6604`; PT `pt_br.json:98-99, 210`.
  Recipes: `storage_monitor.json` `IGI/GCG/IRI` with C=storage_connector; `crafting_monitor.json`
  same pattern with C=calculation_crafter (that block is not in this port yet).
  Power cost 50 hundredths FE/t each (`SccPower.java:47-50`).

## 6. Port adapters and known differences

- The 1.7.10 port has a single 3×3 crafting grid state (`CraftingGridState`) stored in the
  crafting terminal tile entity (NBT `grid` and `pattern`), in cable panel parts, and in the
  wireless crafting terminal item; block/panel drops return the grid, never deleting or
  duplicating stacks. It persists the grid while the window is open/closed and refills from
  the network after a craft; shift-click crafts as many complete results as fit in the player
  inventory. Container/tool leftovers follow 1.7.10 `SlotCrafting` semantics.
- 1.7.10 has no `ItemStack` counts/components or capability system: NBT is used, and the
  panel host is the existing `TileEntityCable` part array. Panel geometry uses the original
  model boxes and textures.
- Wireless range/upgrade rules and power costs are shared (`WirelessRange`) by the Network
  Antenna and Wireless Transmitter; chunk checks use `blockExists`/`isLoaded` and never load
  chunks. The wireless terminal checks its link, antenna existence and range on the server
  in every container validation. `dimensional` allows the terminal/link check across
  dimensions; receiver-to-transmitter network scans stay within the same loaded dimension
  because `NetworkView` is one-dimensional in this port, and both ends check the loaded flag
  before reading anything. The controller's power recount charges the wireless blocks
  (200 base, 200 + reach cost for antenna/transmitter, 200 receiver), the crafting terminal
  (150), storage terminals/panels (100), crafting panels (150) and monitors (50); the
  dedicated-server power loop itself is not exercised by the unit tests.
- Monitors in the port are implemented as wall/cable panels with the original names,
  textures, recipes (the Crafting Monitor uses the Crafting Terminal as centre because the
  1.7.3 calculation crafter is absent), Storage Monitor right-click drawer behavior (store
  held stack, sneak store all matching inventory stacks, empty-hand take one, sneak +
  empty-hand clear the watched item, set the watched item from the first stored stack) and
  Crafting Monitor live network stock report. World count/rate text, count flash, animated
  front frames, wall merging, energy/fluid/source/soul modes and craft job lists are omitted.
