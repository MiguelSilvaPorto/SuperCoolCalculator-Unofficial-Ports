# Network parts of Super Cool Calculator 1.7.3 — porting study

This is the short reference for the Interface, Requester, Calculated Redstone Emitter and its
wall panel, Toggle Bus, Wrench, Network Tool, Settings Card, Item Collector, Constructor and
Destructor. Original facts are read from the decompiled 1.7.3 tree under `fonte-1.7.3/de/scc/calculator/`
(Java paths relative to it) and `x/assets/scc/...` (MIT, XxRonaldxX). All numbers and states below
come from those files unless marked **GUESS**. The 1.7.10 port lives in
`versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/parts` (client screens in
`parts.client`), with assets in `assets/scc_parts` and textures in `assets/scc_unofficial`.

## 1. Interface (`interface`)

- Full metal block, hardness 2.0, resistance 6.0, facing the opposite of the placer's horizontal
  look (`InterfaceBlock.getStateForPlacement`). Opens its window only to `BUILD`-allowed players
  (`SccSecurity.check`); placing stores the placer UUID (`setPlacedBy`); `copySettings()` drops it.
- Recipe `interface.json`: `IHI / HCH / IHI` = 4 iron ingots, 4 hoppers, 1 Storage Connector.
- Data: 9 template slots, 9 buffer slots; `MAX_AMOUNT = 99999`; balance pass every `EVERY = 10`
  ticks (first tick immediately), at most `FILL_ROUNDS = 8` extractions per template per pass.
  Each buffer slot's target is the explicit amount, else one full stack (64 without an icon).
- Template entries (`ItemFilter`): `i:<item>` loose (same item, any damage/NBT), `x:<exact item>`
  (item+damage+all components/NBT), `t:<glob>` item tag (1.7.10: ore dictionary name/glob, optional
  `@<icon>`), `!` deny prefix; `f:<fluid>` fluid template (drainable only), `c:<chemical>` chemical
  template. Entry length limit 200 (`x:` 8000). 1.7.3 bugs not copied by the port: `wantedAt()`
  loses damage/NBT and ignores tag templates; `balance()` then drains those buffers instead of
  refilling them.
- Filling: takes from the network up to the target; gives back excess or wrong-item buffer stacks
  to the network; if the network is full, the remainder stays in the buffer, and what exceeds the
  slot limit is dropped at the block. Outside pipes/hoppers/machines see 9 slots on all sides;
  `getStackInSlot` never shows more than one normal stack; the port route inserts straight into
  the network and hands the part that does not fit back to the caller (see
  `InterfaceEngine.insertExternal`).
- Fluids: `fill` accepts any fluid straight into network storage; `drain` only drains a fluid named
  by an `f:` template. No fluid is buffered in the Interface. No energy capability; network upkeep
  cost is 50 hundredths FE/t for a `NetworkNode` (`SccPower.rawCost`). No soul or chemical support
  in 1.7.10 here (see §11).
- Subnet: a Storage Connector of another network facing the Interface sees the Interface's remote
  network stock (one slot per item kind plus an insert slot) when the Interface placer has the
  `TAKE` right; networks do not join at that edge; a connector on the same network sees nothing;
  cycle guard stops two networks looking at each other through Interfaces. 1.7.3
  `WholeNetworkItems` (`scc:sees_whole_network` block tag, Create Schematicannon) shows all item
  kinds and accepts damageable items back.
- Window `InterfaceScreen`: 176×190 px. Template row at `y=31`, each 18 px; buffer row `y=74`;
  player main inventory `y=108` (3×9), hotbar `y=166`; sections at `y=18` (h 33) and `y=62` (h 38);
  section labels at `(20,21)`/`(20,65)` clipped to 148; status dots at `(11,21)`/`(11,65)`; buffer
  progress bars `(9+18i,94,16,4)`; vertical link lines between template and buffer rows with a
  3×2 white spark when not full (speed 0.06, offset 0.17/slot). Colours: BG `#0E1219`, ACCENT
  `#5FC9F8`, GOOD `#7BD88F`, WARN `#F2C14E`, BAD `#F07178`, MUTED `#8D97AB`, INSET `#0D1218`,
  SLOT_BG `#161C25`, LIGHT_BG `#0A0E14`. Title `scc.gui.interface.title` at (8,4).
  Left-click a template with a carried item sets `i:<item>` without consuming it; right-click
  clears; scroll changes amount by 1 / Shift 16 / Ctrl 64 / Ctrl+Shift 1024, clamped 0..99999.
  Amount action encoding `slot * 100000 + amount`. Buffer counts above 999 are shortened (K/M/B).
  No pause.
- NBT: `filter` (string list), `filterStacks` (exact/icon stacks), `amounts` (int[9]), `buffer`
  (`Items` with `slot`/`count`/`n`, `Size=9`), `placedBy`, `soulMode` 0 supply / 1 accept / 2 off,
  `returns`; legacy `reserve`/`upgrades`/`source` are migrated. Breaking the block drops the block
  item and returns buffered/return stacks into the network, spilling leftovers at the block.
  Chunk unload/restart keeps the buffer in NBT; no world access in load/validate before
  `blockExists`.

## 2. Requester (`requester`)

- Full metal block (hardness 2.0, resistance 6.0), opens window to `BUILD` users; stores owner UUID.
  Recipe `requester.json`: `IPI / RTR / III` = 4 iron ingots, 2 redstone, 1 paper, 1 terminal.
- 6 rows. Per row: item key, amount (default 64; max 999,999,999 for items; substance max
  999,999,999,000 mB), interval index 0..7 from `INTERVALS = {5,10,30,60,120,300,600,1800}` s
  (default index 3 = 60 s), batch size 0..9999 from presets `{0,8,16,32,64,128,256,512}` (default
  0 = exactly the missing amount), enabled flag (off by default), fluid flag, state, have, next
  attempt, period, failed gap reason, fails/jobFails counters. Max order 100000 (items; 100000000
  for substances). Every row checks every 20 ticks (1 s); if the row is stable it reschedules for
  its interval. States: `off`, `ok`, `order` (in-flight/queued), `wait` (planning, 600 tick
  timeout), `low`, `missing`, `norecipe`, `jobfailed`, `noterminal`, `noplanner`.
- Orders missing stock through the network's terminal/order engine (order planner and crafts);
  planning is asynchronous; failed plans back off (15 s doubling to 600 s), failed jobs back off
  30 s doubling to 600 s; missing ingredient gaps are rechecked when the gap stock arrives; a
  network change retries earlier. One request per item at a time.
- Window `RequesterScreen`: 240×219 px; rows at `y=20 + 19i`; item ghost slot at x=20, toggle at
  x=7, amount field x=105 w=38, `-`/`+` at 92/144, interval `<`/`>` at 159/192, batch field at
  x=206 w=30; player inventory at `(39,137)` (3×9) and hotbar `(39,195)`. Title
  `scc.gui.requester.title`. Quiet toggle button at top right (`6000300`). Actions: item
  `3000000 + slot*100000 + itemId`, amount `4000000 + slot*10000 + amount`, interval
  `5000000 + slot*100 + index`, batch `7000000 + slot*10000 + batch`, toggle `6000000+slot`,
  clear `6000100+slot`, fluid `6000200+slot`. Default row amount 64, interval 3.
- NBT `rows` list (`item`, `amount`, `interval`, `batch`, `on`, `fluid`, `state`, `have`, `next`,
  `period`, `gap`, `fails`, `jobFails`, `lastFail`), `quiet`, `owner`.
- 1.7.10: fluids/chemicals/substances and the client-only JeiTransfer picker are not implemented;
  item rows work. The port plans with the existing `order` engine and needs a terminal on the
  network.

## 3. Calculated Redstone Emitter (`redstone_emitter`, `wall_redstone_emitter`)

- Full block and wall panel (12×12×1.8 px plate in the original `wall_redstone_emitter.json`), full
  hardness 2.0, resistance 6.0? panel props in original. Recipe `redstone_emitter.json`:
  `IRI / RCR / ITI` = 5 iron ingots, 2 redstone, 1 comparator, 1 terminal; wall recipe: shapeless
  `redstone_emitter` -> `wall_redstone_emitter`.
- Modes: `MODE_AT_LEAST = 0` (default) and `MODE_AT_MOST = 1`; default amount 64; clamp
  0..999999; check every 10 ticks. Lit when item set and (mode least: stock >= amount; mode most:
  stock <= amount). Output signal 15 while lit, 0 otherwise; block state `LIT`. Counts stock of
  the chosen item (any variant).
- Window `RedstoneEmitterScreen`: 176×202 px; item slot at `(14,31)`, stock bar at `(40,35)`
  104×8, amount field y=66, rule line y=85, rail mode buttons (least/most), `-`/`+` amount step
  (Shift 16, Ctrl 64, Shift+Ctrl 1000, or typed arithmetic), player inventory y=120/hotbar 178.
  Actions: `2000000` toggle mode; `3000000 + itemId` set/clear item; `4000000 + amount` set amount.
- NBT: `item`, `amount` (default 64), `mode`, `have`, `lit`.
- 1.7.10: fluid/chemical items from the original picker are not supported; item keys use the
  port's `ItemKey`.

## 4. Toggle Bus (`toggle_bus`)

- Full block with a `POWERED` state (default false) and cable links; conducts the network while
  unpowered, disconnects all neighbours while powered. Neighbour change recomputes powered and
  invalidates the network cache. Recipe `toggle_bus.json`: ` R / CLC / R ` = 2 redstone, 2
  cables, 1 lever.
- No window, no tile entity data beyond the block state.

## 5. Wrench (`wrench`), Network Tool (`network_tool`), Settings Card (`settings_card`)

- Wrench: stack size 1, durability? no; recipe `I I / R / I ` = 3 iron ingots + 1 redstone.
  Right-click a block: turns it to the next facing (all six directions included; front-turn for
  Constructor/Destructor); Shift+right-click dismantles: removes a panel/part while keeping its
  drops (contents stay in the dropped item), a bare CC block is broken with its drops via a fake
  player/break event; non-CC blocks say `scc.msg.wrench.nothing`; blocks that cannot turn say
  `scc.msg.wrench.noturn`. Creative players can break single parts with left-click. Original also
  forwards to other wrench mods via item tags (`WrenchModes`), not in 1.7.10.
- Network Tool: stack size 1; recipe ` IR / I / I ` = 3 iron ingots + 1 redstone. Right-click a
  network block asks the server for a network report and opens the report window
  `NetworkToolScreen` (about 300×240 px): title `scc.gui.tool.title`, position line, online/offline
  (reason), node count, truncation warning, controller count/energy (`stored / capacity FE`,
  `rate FE/t`), storage connections and slot usage (`%s%%` under 90% good else bad), block counts
  up to 24 kinds with `... more N`, up to 8 running jobs; Copy and Close buttons. Unknown block
  says `scc.gui.tool.failed`. Tool has no shift action in this port.
- Settings Card: stack size 1; recipe `PPP / RCR / PPP` = 6 paper, 2 redstone, 1 comparator.
  Shift-right-click a CC network block copies its settings into the card NBT (`scc_settings`,
  `scc_source`), stripping inventories/stacks and owner/identity keys (`placedBy`, `owner`,
  `energy`, `SccLabel`, job progress etc.); empty/plain right-click clears the card (shift) or
  pastes stored settings onto a block of the same kind (setting key mismatch message); items in
  inventories are never overwritten or removed; tooltip shows whether the card is empty or holds
  settings for a block (`scc.tooltip.card.*`).
- 1.7.10: settings copy/paste works for the port's network blocks that carry NBT settings
  (Interface, Requester, emitters, Collector, Constructor, Destructor, connectors) through a
  common copy/paste hook; no cross-mod wrench forwarding and no item/fluid cell NBT because the
  port uses ordinary inventories.

## 6. Item Collector (`item_collector`), Constructor (`constructor`), Destructor (`destructor`)

- All three are full blocks with an `ACTIVE` state (hardness 2.0, resistance 6.0); face rules like
  the original panels. Recipe `item_collector.json`: `IHI / RCR / ICI` = 5 iron ingots, 1 hopper,
  2 redstone, 1 cable. Constructor: `IPI / PCP / IPI` = 4 iron ingots, 4 piston, 1 connector.
  Destructor: `IPI / KCK / IPI` = 4 iron ingots, 4 piston, 2 iron pickaxe, 1 connector.
- Item Collector: range 1..8 blocks (default 3), sweep every 1..100 ticks (default 10), 9-slot
  filter (whitelist/blacklist, empty = everything), counts `collected`; picks up `EntityItem`s
  without pickup delay inside the cube, inserts them into the network (leaves what does not fit on
  the ground), does not duplicate when a full network/thrower/DropEvents would handle the item;
  protection: owner/claim check per chunk. Window 176×220: stage at `y=18`, range at `y=64`,
  every at `y=80`, filter slots at `y=114`, inventory `y=138`, hotbar `y=196`, rail Show range
  toggle and whitelist/blacklist button. Actions `1000+range`, `2000+every`.
- Constructor: mode `PLACE` (default) or `DROP`; order `FIRST` (default), `ROUND`, `RANDOM`; every
  1..100 ticks (default 10); 9 template slots (same `i/x/t` entries, deny ignored); places a block
  from the list in the block in front when it is replaceable (respecting two-part blocks/bed and
  placement rules) or throws an item in front in DROP mode using the network stock; respects
  protection via Forge place/break events with a fake player and never overwrites blocks/tile
  entities with contents. Window 176×190: stage y=18 h=44, every y=66, filter slots y=84,
  inventory y=108/hotbar 166; mode/order buttons and Turn (`10`/`11` for Shift). Actions `1` mode,
  `2` order, `2000+every`.
- Destructor: filter (9 slots, whitelist/blacklist), tool slot (1 item), every 1..100 ticks
  (default 10), breaks the block in front when: not air/liquid, hardness >= 0 (unbreakable blocks
  refused), matches filter, not a block of its own network, network online and has room for all
  drops (full storage waits), no tile entity still holding items/fluids, tool can harvest; fires a
  Forge `BreakEvent` with a fake player and refuses if cancelled; applies drops into the network
  (spills leftovers at the block); damages the tool, accepts drops that are in the network, refuses
  when tool has 1 durability left; counts `broken`, status strings `idle`, `working`, `unbreakable`,
  `filtered`, `own`, `offline`, `inventory`, `protected`, `full`, `tool`, `spent`, `redstone`.
  Window 176×204: stage y=18 h=44, tool slot `(14,32)`, every y=66, filter y=84, status y=107,
  inventory y=122/hotbar 180; Turn buttons and every buttons. Actions `10`/`11` turn, `2000+every`.
  Breaking drops the tool onto the ground. 1.7.10: protection uses Forge `BlockEvent.BreakEvent` /
  `BlockEvent.PlaceEvent` with a fake player; generic Forge energy capability is absent in 1.7.10,
  so a tile entity with items or fluids is refused and one with unreadable contents is skipped.

## 7. 1.7.10 differences (what the original has and this port does not)

- No block/item tags: Interface/Collector/Constructor/Destructor ore/pattern rules use Forge Ore
  Dictionary names and globs (as the port's existing `ItemFilter` does).
- No Mekanism chemicals (`c:` templates, chemical picker), no Industrial Foregoing souls
  (`soulMode`, soul capability, rail soul button), no `scc:sees_whole_network` whole-network view
  tag (portable `WholeNetworkItems` not present).
- No JEI/EMI ghost drag; the port windows accept a carried item click for templates (and wheel /
  field editing where implemented), no item-picker sub-window.
- No wrench forwarding to other mods' wrenches; no `sched` security tree from controllers in the
  Interface (the port keeps `placedBy` NBT for parity; the interface opens to anyone as the port's
  other blocks do) — protection of Constructor/Destructor/Collector uses Forge events.
- No energy capability/cost on the Interface/Requester/etc beyond the port's existing network
  upkeep; no RF/chemical/souls storage adapters on the Interface; no Requester fluid/substance
  rows and no `NetworkTool` job list from terminals (the port has no shared job tracker on
  terminals; the tool reports stock/controller/storage/blocks).
- 1.7.10 has no offhand/Swap click on buffer slots; taking from a buffer slot still works with
  left/right click and Shift-click into the player inventory; the template row is ghost-only.

## 8. Port test hooks and things to verify in game

- Port tests cover the pure rules: Interface engine (refill/give-back, exact/ore/fluid templates,
  insertion, subnet cycles, NBT, random conservation), Requester rows/limits/NBT/order backend,
  emitter thresholds/metadata, toggle-bus metadata/conduction split, wrench metadata and
  dismantle NBT conservation, settings-card configuration hooks (buffer/tool kept), machine
  filters and conservation helpers, collector/constructor/destructor NBT, recipes and GUI ids.
- In-game checks left to the reviewer: real pipes/hoppers/GregTech machines inserting/extracting
  from Interface, subtype views with two networks, chunk unload/restart in the middle of work,
  Forge protection mods cancelling place/break events, server/client screens and NEI overlap.

## 9. What the 1.7.10 port implements (network-parts branch)

- **Interface** (`BlockInterface`, `TileEntityInterface`, `InterfaceMenu`, `GuiInterface`):
  176×190 window; 9 templates/9 buffer slots, 10-tick balance pass, input/output buffers, direct
  network insert for slots without a template, subnet view via `SubnetStorage` (standalone or
  cable-part Storage Connector facing the Interface; scanner refuses to merge the networks and
  `StorageAccess` dedupes reads); cycle guard in `SubnetBulkStorage`; `f:` fluid templates drain
  fluids from the network while `fill` sends any fluid into storage; NBT includes buffer, filter,
  filter stacks, amounts, placedBy and returns. No security/rights tree: opens to any player, as
  the port's existing blocks do; no whole-network item tag; no chemical/soul support; no fluid
  buffering. Buffer slots are take-only in the menu; shift-click moves via the real network path.
- **Requester** (`BlockRequester`, `TileEntityRequester`, `RequesterMenu`, `GuiRequester`):
  six rows, `INTERVALS={5,10,30,60,120,300,600,1800}` s default index 3, `BATCHES={0,8,16,32,64,
  128,256,512}`, amount default 64/max 999999999, batch 0..9999 rounds the missing amount and
  caps one order at 100000. Every 20 ticks rows update stock and states (`off`, `ok`, `low`,
  `order`, `missing`, `norecipe`, `jobfailed`, `noterminal`); enabled rows check their interval
  and ask `RequesterOrders` for the gap. The shared `OrderWorker` plans with
  `OrderPlanning.planCraft` against a stock/fluid snapshot on a worker thread and executes with
  `CraftExecutor` on the server thread, returning leftovers to a ground drop; a plan/execute
  failure backs off from 15 s/30 s doubling to 600 s. Planning uses the server recipe preparer
  when ready, so unlike 1.7.3 no player has to be online; a terminal block must exist in the
  network view. Item rows only (no fluid/substance rows, middle-click does nothing); item keys are
  the port's `ItemKey`; quiet mode sends no chat notice; window is 240×219 with the same player
  inventory coordinates, rows at `y=20+19i`, mouse-wheel/± buttons, expression typing on amount,
  batch presets, interval selectors, toggle, right-click clear and quiet button. No item-picker
  sub-window or popups/job bar.
- **Redstone Emitter** (`BlockRedstoneEmitter`, `BlockWallRedstoneEmitter`,
  `TileEntityRedstoneEmitter`, `EmitterMenu`, `GuiRedstoneEmitter`): item/amount (0..999999,
  default 64)/mode (at least/at most), 10-tick stock check, lit metadata bit gives 15 power on
  all sides; NBT item/amount/mode/have/lit. Full block uses the original 13-box model rendered by
  `PartsBlockRenderer`; the wall form is a standalone 12×12 panel plate block using the original
  panel/front textures and a full six-face facing, not a cable-hosted panel (the port's cable
  panel parts do not host emitters). 176×202 window with rail mode buttons, stock bar, item slot
  accepting the carried item (right-click clears), expression-typed amount, ±/wheel step
  (Shift 16, Ctrl 64, Ctrl+Shift 1000), player inventory at y=120/y=178. No fluid/gas picker and no
  light emission.
- **Toggle Bus** (`BlockToggleBus`, `TileEntityToggleBus`): extends the port cable block with
  metadata bit 2 = powered, conducts only when unpowered (`ConductiveNode`); block metadata is
  recomputed on placement/neighbour change and network cache invalidated; rendered as a cable
  core/arms by `PartsBlockRenderer` with `toggle_bus`/`toggle_bus_open` textures; drops itself.
  It is not a host for cable connectors/terminal panels (right-click does nothing), unlike the
  full cable bus.
- **Wrench / Network Tool / Settings Card** (`ItemWrench`, `ItemNetworkTool`, `ItemSettingsCard`):
  wrench turns Interface/Requester, wall emitter, Constructor and Destructor (metadata facing
  cycles horizontally or through all six faces); shift-right-click dismantles any of the port's
  part blocks (Interface, Requester, emitters, Toggle Bus, Collector, Constructor, Destructor),
  fires Forge `BlockEvent.BreakEvent`, removes the tile before the block so `breakBlock` cannot
  duplicate contents, writes the whole tile NBT into `scc_parts:be` on the dropped block item and
  restores it on placement, then gives the item to the player (or drops it). It does not wrench
  existing port blocks from other tasks (connectors, cables, terminals, panels) or forward to
  other mods' wrenches. Network Tool builds a tone-tagged text report server-side
  (`NetworkReport`: title, coordinates, node count/truncation, controller energy or "no
  controller", storage count and slot usage, up to 24 block kinds, "nothing running" for jobs),
  sends S2C `PartReportMessage`, and opens `GuiNetworkTool` (dynamic up to 300×240, scroll,
  Copy, Close; no pause). It has no Stellar Distributor binding input and no terminal job list in
  this port. Settings Card copies only configuration via `SettingsCardHost` (Interface
  filter/templates/amounts, Requester rows+quiet, emitter item/amount/mode, Collector
  range/every/filter, Constructor filter/mode/order/every, Destructor filter/every), never
  matching stocks/tools/counters/buffers; paste requires the exact same block registry name,
  preserves the target's current stock/tool and reports wrong block/mismatch/empty; sneak
  right-click air clears the card; cable/toggle bus has no hook and is refused.
- **Item Collector** (`BlockItemCollector`, `TileEntityItemCollector`, `ItemCollectorMenu`,
  `GuiItemCollector`): 13-box cable-like standalone block, range 1..8 (default 3), every 1..100
  ticks (default 10), 9-slot item filter with whitelist/blacklist and `!` deny entries; sweeps
  `EntityItem`s without pickup delay in the cube, skips items tagged `scc_parts:thrownAt` for
  200 ticks, inserts through `NetworkView.insert` leaving any remainder on the entity, counts
  collected and syncs NBT. No claim/owner protection on pickup (`SccProtection` is not part of
  the port), no in-world range box overlay, no search pattern box; filter is item registry names
  (no tags/exact NBT). 176×220 window with rail filter-mode button, range/every ± and wheel,
  filter grid click/right-click, player inv y=138/hotbar y=196.
- **Constructor** (`BlockConstructor`, `TileEntityConstructor`, `ConstructorMenu`,
  `GuiConstructor`): full-cube machine (the original eight-box model is not reproduced) with
  six-way facing (`PartFrontTurn`, placed opposite the player's look/vertical look); mode
  PLACE/DROP, order FIRST/ROUND/RANDOM, every 1..100 (default 10), 9-slot item filter (positive
  entries only; tags/exact variants not available). Runs in front when not powered; place mode
  checks replaceable target, `canPlaceBlockAt`, `canPlaceBlockOnSide` and Forge `PlaceEvent` via a
  fake `[SCC]` player before taking one item; drop mode throws an `EntityItem` tagged fresh for
  200 ticks. `PartMachineLogic.takeAndUse` takes one item from network stock, and on any failure
  returns it to storage or a ground drop, so failed placements never destroy an item. Item
  metadata is used when placing; two-part/bed special rules and tile-entity NBT restoration are
  not implemented. 176×190 window with rail mode/order buttons, every ±/wheel, Turn (Shift
  reverses), filter grid, player inv y=108/hotbar y=166; NBT and Settings Card hook cover filter,
  mode, order, every (placed counter is not copied).
- **Destructor** (`BlockDestructor`, `TileEntityDestructor`, `DestructorMenu`,
  `GuiDestructor`): full-cube machine with six-way facing and a one-item `IInventory` tool slot;
  every 1..100 (default 10), 9-slot filter (whitelist/blacklist, empty breaks all), tool slot
  accepts any item, drops the tool when broken normally and puts it in the item's tile NBT when
  wrenched. Refuses air/liquid/fire, hardness < 0, filtered blocks, network blocks of its own
  network (`NetworkBlocks`/`ConductiveNode`), offline or storage-less networks, tile entities
  whose `IInventory`/`IFluidHandler` holds items/fluid, tools at 1 durability, Forge
  `BreakEvent` cancellations (fake `[SCC]` player and tool), and blocks the tool cannot harvest
  (`ForgeHooks.canHarvestBlock` with fake player). Computes drops with Fortune/Silk Touch and
  `Block.getDrops`, refuses unless every drop simulates into storage, then removes the block and
  inserts every drop (spilling leftovers at the block), damages the tool by one point and counts
  `broken`. Status strings are `idle`, `filtered`, `own`, `offline`, `inventory`, `unbreakable`,
  `spent`, `protected`, `tool`, `full`, `redstone`, `working` and sync to the window. No Mending
  from liquid XP (no XP network fluid in the port), no XP orbs, no special model (full cube).
  176×204 window with rail filter-mode button, tool slot at (14,32), every ±/wheel, Turn,
  filter grid, status line, player inv y=122/hotbar y=180.
- **Recipes** (`PartsRecipes`, called from `PartsMod.preInit`): 11 recipes matching the original
  JSONs (`interface`, `requester`, `redstone_emitter`, `wall_redstone_emitter`, `toggle_bus`,
  `wrench`, `network_tool`, `settings_card`, `item_collector`, `constructor`, `destructor`) with
  the port's cable, storage connector and storage terminal as the SCC ingredients. No recipe is
  added for any other existing port block.
