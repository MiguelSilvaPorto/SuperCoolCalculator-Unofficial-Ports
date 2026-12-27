# Super Cool Calculator 1.7.3 — Transfer Calculator

This document describes the **Transfer Calculator**, its **wall panel**, its screen, recipes, assets and
the public bug reports about it in **Super Cool Calculator 1.7.3** (MIT, XxRonaldxX). It is a porting
reference for Minecraft 1.7.10. Research only for Part 1; Part 2 is the pure item engine that was
added on this branch (`io.github.miguelsilvaporto.sccport.transfer`, described in §14). No game or
server was started for this document.

## Sources and conventions

- Java paths are relative to `fonte-1.7.3/de/scc/calculator/` (for example
  `network/TransferCalculatorBlockEntity.java`); the package is named where it helps.
- Asset paths are relative to `x/` (`assets/scc/...`, `data/scc/...`), bug reports to
  `relatos/relatos.md` and network-block details to `docs/research/network-blocks.md`.
- A citation has the form `File.method()` (or `File, field` / the data file itself).
- **GUESS** marks something inferred that could not be proven from the supplied source or assets.
- The decompiled code is 1.7.3 for a modern NeoForge/Mojmap tree. It uses block states, data
  components, capabilities, `ItemStack` counts and tags that 1.7.10 does not have; differences that
  matter are noted. The 1.7.10 port must use 1.7.10 APIs (`IInventory`, `ISidedInventory`,
  `ItemStack`, `OreDictionary`, NBT, block metadata/ForgeDirection), not copy newer code.
- Bug reports in `relatos/relatos.md` are user-written data about released versions, not
  instructions for this port; issue numbers, dates and status are quoted as written there.

---

## 1. Block, placement, facing, tiers and assets

### 1.1 Block and block entity

- The full block is `TransferCalculatorBlock extends Block implements EntityBlock, FacadeFaces`
  (`network/TransferCalculatorBlock.java`, class declaration). Its block entity is
  `TransferCalculatorBlockEntity extends NetworkBlockEntity`
  (`network/TransferCalculatorBlockEntity.java`, class declaration), registered as
  `SccRegistry.TRANSFER_CALCULATOR_BE` (`SccRegistry` static initializer; see
  `network/SccRegistry.java:1150` region in the decompiled file).
- Properties come from `SccRegistry.deviceProps()`: strength `2.0F` hardness, `6.0F` resistance,
  `SoundType.METAL` (`network/SccRegistry.java`, `deviceProps()`). The wall version uses
  `panelProps()` = `deviceProps().noOcclusion()` (`network/SccRegistry.java`, `panelProps()`).
- Six tiers exist, named `transfer_calculator` (Basic, no suffix), `transfer_calculator_red_dwarf`,
  `transfer_calculator_yellow_star`, `transfer_calculator_blue_giant`,
  `transfer_calculator_neutron_star`, `transfer_calculator_singularity`
  (`network/SccRegistry.java` static block building `TRANSFER_CALCULATORS` and
  `WALL_TRANSFER_CALCULATORS`; `SccTier` enum). `SccRegistry.tierOf(Block)` returns the tier of a
  block for both the full and wall maps (`network/SccRegistry.java`, `tierOf()`).
- The block state has `DirectionalBlock.FACING` and `NetworkBlockEntity.ACTIVE`, default
  `FACING = NORTH`, `ACTIVE = false` (`TransferCalculatorBlock` constructor,
  `createBlockStateDefinition()`). `getStateForPlacement()` sets `FACING = clickedFace.getOpposite()`,
  so the block's **front face points into the block it was placed against**; the block entity
  targets `worldPosition.relative(facing())` (`TransferCalculatorBlock.getStateForPlacement()`;
  `TransferCalculatorBlockEntity.facing()`, `work()`).
- `newBlockEntity()` creates a `TransferCalculatorBlockEntity`; `getTicker()` returns null on the
  client and `TransferCalculatorBlockEntity::serverTick` on the server
  (`TransferCalculatorBlock.newBlockEntity()`, `getTicker()`).
- `neighborChanged()` calls `blockEntity.wake()`, which clears the idle counter and cooldown when
  the calculator was idle (`TransferCalculatorBlock.neighborChanged()`;
  `TransferCalculatorBlockEntity.wake()`).
- `useWithoutItem()` opens `TransferCalculatorMenu` through `SccParts.at()` (so both a normal block
  entity and a wall part in a cable bus use the same menu), checks
  `SccSecurity.check(player, network, SccSecurity.Right.BUILD)`, reads the part side with
  `SccParts.sideOf()`, and uses `SccLabels.title(world, pos, side, "scc.gui.transfer.title")`; a
  custom label (set when named on an anvil, `NetworkBlockEntity.setLabel()` trimmed to 48 chars)
  replaces the title (`TransferCalculatorBlock.useWithoutItem()`, `network/SccLabels.java`;
  `NetworkBlockEntity.setLabel()`).
- Capabilities exposed by the block entity: `NetworkInlet` as `ItemHandler.BLOCK` (insert items
  into the network from outside; one slot, insert only) and `TransferCalculatorBlockEntity.inlet`
  as `EnergyStorage.BLOCK` when energy mode is on (`network/SccCapabilities.java`, `register()`;
  `network/NetworkInlet.java`; `TransferCalculatorBlockEntity.energyInlet()`). The cable-bus block
  entity exposes the same capabilities for a Transfer Calculator part on the queried side
  (`SccCapabilities.register()`, cable-bus registration).
- Energy upkeep for the block itself is `scale(100, tier)` in hundredths FE/t
  (`network/SccPower.java`, `costOf()`), i.e. 1 FE/t for Basic before the tier multiplier
  (`SccPower.scale()`; GUESS the exact FE value depends on the server power factor, see
  `docs/research/network-blocks.md` §6).

### 1.2 Wall panel and placement on a cable

- `WallTransferCalculatorBlock extends TransferCalculatorBlock implements SimpleWaterloggedBlock,
  CablePart` (`network/WallTransferCalculatorBlock.java`, class declaration). It has the same
  block entity, ticker, menu and NBT as the full block; it is a **panel** hosted as a part of a
  `CableBusBlockEntity`, not a block of its own when on a cable
  (`WallTransferCalculatorBlock` extends `TransferCalculatorBlock`; `docs/research/network-blocks.md`
  §1.1/§1.2).
- Its states add `PanelProps.add(state, false)` (the `NECK` property, never `FLIPPED` because the
  shape is not a screen), `CableWiring.add` (six link properties), and `Waterlog.add`
  (`WallTransferCalculatorBlock` constructor, `createBlockStateDefinition()`), with default
  `Waterlog.dry(CableWiring.off(defaultBlockState()))` and `PanelProps.defaults(...)`.
- `getStateForPlacement()` calls `WallPanel.place(defaultBlockState(), context)` and sets
  `FACING = clickedFace.getOpposite()` (`WallTransferCalculatorBlock.getStateForPlacement()`).
  `WallPanel.place()` delegates to `CableWiring.place()` and `Waterlog.set()`
  (`network/WallPanel.java`).
- Shape, light, occlusion, appearance and drops delegate to `WallPanel`/`FacadeShell`/`CableWiring`
  (`WallTransferCalculatorBlock.updateShape()`, `getFluidState()`, `getShape()`, `getLightBlock()`,
  `propagatesSkylightDown()`, `getOcclusionShape()`, `getAppearance()`, `getDrops()`).
  `WallPanel.shape()` is the cable core plus the plate and neck for the facing, and the cable arms
  from the link mask (`WallPanel.shape()`); `WallPanel.addDrops()` adds a cable item when the part
  is marked `onCable` (`WallPanel.addDrops()`; `NetworkBlockEntity.onCable()`).
- Placement of any `CablePart` item (including the wall Transfer Calculator) goes through
  `PanelPlacement.onUse()`/`place()`: clicking a cable, cable bus or cable part without sneaking
  places the part in that same block on the clicked side (or in the adjacent block if a part already
  occupies that side); otherwise it places the part in the adjacent block `clickedPos.relative(d)`
  with facing back toward the clicked block (`network/PanelPlacement.java`, `onUse()`, `place()`).
  An existing `CableBlock` is converted to a bus with `fromCable()`, an existing `CablePart` is
  migrated, air becomes an empty bus with `CABLE=false` (`PanelPlacement.fromCable()`,
  `emptyHost()`, `PanelMigration.migrate()`). A bus without a cable is allowed; `PanelProps` marks
  screen panels flipped only when there is no cable (`PanelProps.isScreen()`, `PanelProps.FLIPPED`).
- A part hosted on a cable bus has **no `FACING` property on the block at that position** (the bus
  state only has cable properties), so `WrenchItem.rotated()` cannot turn a panel on a cable and
  answers `scc.msg.wrench.noturn`; to turn it, take it off and place it again
  (`WrenchItem.useOn()`, `rotated()`; `docs/research/network-blocks.md` §1.1). Removing the part
  is `CableBusBlock.onDestroyedByPlayer()` → `CableBusBlock.takePart()` / Shift+right-click with the
  wrench; removing a façade first is `WrenchItem.dismantle()`
  (`docs/research/network-blocks.md` §1.1).
- Wall and full block convert into each other with a shapeless recipe at every tier (see §1.3).
- NBT of the part is stored inside the bus block entity (`CableBusBlockEntity.saveAdditional()`
  stores `parts`/`states`; `CableBusBlockEntity.loadAdditional()` restores them); the part's own
  settings use `TransferCalculatorBlockEntity.saveAdditional()` as usual; the bus/part also stores
  `OnCable` and the façade on `NetworkBlockEntity` (`NetworkBlockEntity.saveAdditional()`,
  `loadAdditional()`; `CableBusBlockEntity.saveAdditional()` lines 255+).

### 1.3 Recipes and advancements

- Basic full block (`data/scc/recipe/transfer_calculator.json`): shaped recipe
  `IHI / RTR / III` with `I` iron ingot, `H` hopper, `R` redstone, `T` `scc:terminal`; result
  `scc:transfer_calculator`.
- Wall version (`data/scc/recipe/wall_transfer_calculator.json`): shapeless
  `scc:transfer_calculator` → `scc:wall_transfer_calculator`; the reverse is
  `data/scc/recipe/transfer_calculator_from_wall.json`. The same pair exists per tier
  (`wall_transfer_calculator_<tier>.json`, `transfer_calculator_<tier>_from_wall.json`).
- Higher tiers use Star Forge recipes in `data/scc/recipe/forging/transfer_calculator_<tier>.json`:
  Red Dwarf from Basic + 2 `red_dwarf_ember` (20,000 energy, tier `red_dwarf`), Yellow Star from
  Red Dwarf + 2 `sun_core` (80,000), Blue Giant from Yellow Star + 2 `blue_plasma` (320,000),
  Neutron Star from Blue Giant + 2 `neutronium` (1,280,000, event `supernova`), Singularity from
  Neutron Star + 4 `dark_matter` (5,120,000, event `collapse`). The wall tier recipes mirror the
  full block recipes (`wall_transfer_calculator_<tier>.json`).
- Advancement files `data/scc/advancement/recipes/transfer_calculator*.json` unlock each full and
  wall recipe from the previous block.

### 1.4 Models, textures and language

- Full block model (`assets/scc/models/block/transfer_calculator.json`, `..._active.json` and
  `_<tier>` variants): `minecraft:block/block` parent; textures
  `transfer_calculator_<tier>_front`, `_back`, `_side_l`, `_side_r`, `_top`, `_bottom` (Basic uses
  `basic` in the texture names) and particle `_side_l`. The geometry is a 16×14×12 body from
  `[0,0,2]` to `[16,14,14]` plus a 2-pixel-deep back plate/border/feet and small front posts; the
  faces are lit (`block_light`/`sky_light` 15, no ambient occlusion in the north/south/up faces in
  the supplied JSON). The active model swaps the front/back/side/top textures to `_active` and
  keeps the bottom texture; the blockstate picks active/inactive by `facing` and `active`
  (`assets/scc/blockstates/transfer_calculator.json`, all four horizontal plus up/down rotations).
- Wall panel model (`assets/scc/models/block/wall_transfer_calculator.json` and `_active`, per tier):
  a 12×12×1.8 plate from `[2,2,0.2]` to `[14,14,2]` with the same six faces, plus the shared
  `part_neck_2` model when `neck=true` via multipart blockstate
  (`assets/scc/blockstates/wall_transfer_calculator.json`, `wall_transfer_calculator_<tier>.json`).
  The item model has a custom GUI display (`assets/scc/models/item/wall_transfer_calculator.json`:
  rotation 25/205/0, translation -2.77/2.51/0, scale 0.95).
- Textures: 102 files under `assets/scc/textures/block/` matching
  `transfer_calculator_<tier>_<face>.png` and `_active.png`, plus `.mcmeta` animation files for
  active front/back/sides/top (`frametime: 3`; front `interpolate: false`, others `true`); the
  Singularity tier is animated on all six faces including the inactive textures
  (`transfer_calculator_singularity_*.png.mcmeta`). `transfer_calculator_basic_front_active.png` is
  16×128 (8 frames), Singularity front textures are 16×256 (16 frames), and the inactive basic
  front is a single 16×16 frame.
- Language keys (`x/assets/scc/lang/en_us.json`, `pt_br.json`, same 6,791 keys): block names
  `block.scc.transfer_calculator*` / `block.scc.wall_transfer_calculator*` ("Transfer Calculator
  (Tier)" / "Transfer Calculator Panel (Tier)"), tooltip
  `scc.tip.transfer_calculator` / `scc.tip.wall_transfer_calculator`, and all GUI keys
  `scc.gui.transfer.*` listed in §11; the transfer page in the guide is
  `scc.guide.special.transfer`, `transfer2`, `transfer_sides`.

---

## 2. Modes, buttons, screen controls and defaults

### 2.1 Stored fields and defaults

In `TransferCalculatorBlockEntity` (`network/TransferCalculatorBlockEntity.java`):

| Field | Default | Source |
|---|---|---|
| `mode` | `0` = Import | field `mode = 0`; constants `MODE_IMPORT=0`, `MODE_EXPORT=1`, `MODE_BOTH=2` |
| `redstone` | `0` = Ignore signal | field `redstone = 0`; `REDSTONE_IGNORE=0`, `HIGH=1`, `LOW=2` |
| `importBlacklist` | `false` = whitelist | field `importBlacklist`; `importBlacklist()`, `setImportBlacklist()` |
| `filters[2][27]` | all empty | constructor fills `ItemStack.EMPTY`; `filter()`, `setFilter()` |
| `tags[2][27]`, `exact`, `deny`, `asFluid`, `asChemical`, `asSource` | null/false | constructor/field declarations |
| `keep[2][27]` | all `0` | field declaration; `keep()`, `setKeep()` clamps 0..9999 (`KEEP_MAX=9999`) |
| `craftExports` | `false` | field; `craftExports()`, `setCraftExports()` |
| `orderLoud` (quiet is `!orderLoud`) | `false` = quiet/muted | field `orderLoud`; `quiet()`, `toggleQuiet()`; the screen labels quiet as the default (`scc.gui.transfer.quiet.on`) |
| `energyMode` | `false` | field; `energyMode()`, `setEnergyMode()` |
| `sides` (`SideModes`) | all `AUTO=0` | `SideModes.modes` byte[3][6]; `SideModes.get()` |
| `status` | `""` then set to `"idle"` etc. | field `status`; `setStatus()`; `keepReason()` |
| `side` chosen in menu | `-1` for full block; part side for a panel | `TransferCalculatorMenu` constructor `side`; `SccParts.sideOf()` |
| menu `page` | `0` = Import tab | `TransferCalculatorMenu.page = 0` |

### 2.2 Buttons and `TransferCalculatorMenu` actions

Constants in `TransferCalculatorMenu`: `ACTION_MODE=1`, `ACTION_REDSTONE=2`,
`ACTION_BLACKLIST=3`, `ACTION_PAGE_IMPORT=4`, `ACTION_PAGE_EXPORT=5`,
`ACTION_CRAFT_EXPORTS=6`, `ACTION_ENERGY=7`, `ACTION_QUIET=8`, side actions `10..27`
(forward per kind/face), `30..47` (back/right-click), `50..52` cycle all, `55..57` all off,
`60..62` automatic. Filter actions: `filterButton(list, slot, item)=4000000 +
list*6400000 + slot*100000 + itemId` (item id < 100000), `keepButton=list*6400000?` actually
`2000000 + (list*64 + slot)*10000 + keep`, `filterFluidButton=3500000 + list*64 + slot`,
`denyAction=3600000 + ...`, `exactAction=3400000 + ...`,
`filterChemicalButton=100000000 + (list*64+slot)*100000 + chemNumber`
(`TransferCalculatorMenu` constants and helper methods).

`clickMenuButton()` executes all of these on the server when `SccParts.at(world, pos, side)` is a
`TransferCalculatorBlockEntity` (`TransferCalculatorMenu.clickMenuButton()`):

- `1` cycles mode with `setMode(mode+1)` (mod 3); when the resulting mode is 0 the menu switches to
  page 0, when it is 1 to page 1; the screen also follows the mode (`followMode()`).
- `2` cycles redstone; `3` toggles import blacklist; `6` toggles craft-exports; `7` toggles energy
  mode; `8` toggles quiet/orderLoud.
- `4`/`5` select the Import/Export filter page.
- `10..27`/`30..47` call `cycleSide(kind, Direction.values()[...], backward)` with `kind = (n)/6`;
  `50..52` cycle all sides of a kind, `55..57` set all off, `60..62` reset to automatic.
- `4000000..` filter slots: `slotItem==0` clears the slot; otherwise if the carried item matches the
  encoded item id it uses the carried stack (preserving components/NBT), else constructs
  `new ItemStack(itemById)` and sets `setFilter(list, slot, stack)`.
- `2000000..3279999` sets keep/leave; `3400000..` toggles exact; `3600000..` toggles deny;
  `3500000..3999999` cycles container/fluid/chemical/source (if applicable);
  `100000000..112799999` sets a Mekanism chemical filter (`setFilterChemical`).
- Any other button id below 4,000,000 returns false (`TransferCalculatorMenu.clickMenuButton()`).

`quickMoveStack()` does not move items into the player inventory: on the server it calls
`blockEntity.addFilter(page, slotItem)`, adding the clicked player stack as a filter entry to the
active list, and always returns `EMPTY` (`TransferCalculatorMenu.quickMoveStack()`). `stillValid()`
requires `SccParts.at()` to be the Transfer Calculator and distance squared ≤ 64
(`TransferCalculatorMenu.stillValid()`). Player inventory slots are added at x=8+col*18,
y=148+row*18 (3×9) and hotbar y=206 (1×9) (`TransferCalculatorMenu` constructor).

### 2.3 Screen buttons and interactions

`TransferCalculatorScreen` is `176×230` (`imageWidth=176`, `imageHeight=230`, `titleLabelX=8`,
`titleLabelY=4`; `TransferCalculatorScreen` constructor). `hasRail()` is true, so the left rail is
22 pixels wide with 16×16 buttons at `railLeft()+3`, `topPos+3+index*18`
(`SccContainerScreen.rail()`, `railLeft()`). Buttons added in `init()` in this order
(`TransferCalculatorScreen.init()`):

1. Mode (`send(1)`), label `scc.gui.transfer.mode.<0..2>`, icon `dir_in`/`dir_out`/`dir_both`
   (`sccRender()`).
2. Redstone (`send(2)`), `SccSettings.redstone()` → icon `rs_ignore`/`rs_high`/`rs_low`, label
   `scc.gui.transfer.redstone.<0..2>`.
3. Filter list (`send(3)`), `SccSettings.filterList(importBlacklist)` → icon `list_white` or
   `list_black`, label `scc.gui.transfer.whitelist`/`blacklist`; disabled (inactive) in Export mode
   (`active = mode != 1`).
4. Import tab (`page = 0`, `send(4)`) and 5. Export tab (`page = 1`, `send(5)`) at
   x=left+8 and x=left+10+(width-18)/2? The split width is `(imageWidth - 16 - 2)/2 = 79`,
   y=left top+56, height 14; hidden and inactive while the Sides view is open
   (`SccButton.tabStyle=true`).
6. Craft missing (`send(6)`), icon `craft`, label `scc.gui.transfer.autocraft.on/off`, disabled in
   Import mode (`active = mode != 0`).
7. Energy/FE (`send(7)`), icon `energy`, label `scc.gui.transfer.energy`, `SccSettings.toggle()`.
8. Quiet/muted (`send(8)`), icon `sound_off`/`sound`, label `scc.gui.transfer.quiet.on/off`, disabled
   in Import mode (`active = mode != 0`).
9. Sides toggle (`sidesOpen = !sidesOpen`, no packet), label `scc.gui.transfer.sides`, toggled when
   the panel is open or any kind has manual sides (`sidesManual()`), with description
   `scc.gui.transfer.sides.tip` / `scc.gui.sides.res.manual|auto`.

Clicking a filter slot (`sccMouseClicked()`): right-click with an empty cursor clears it (or toggles
container↔contents for fluid/chemical/source items via `filterFluidButton`); Shift+right-click on a
non-empty slot sends `exactAction()`; Shift+left-click with an empty cursor sends `denyAction()`;
left-click with a carried item sets the filter stack (through `MenuItemPayload` if the item needs
NBT/components, else `filterButton()`); left-click on an empty slot with empty cursor opens
`ItemPickerScreen`; other clicks send `filterButton()` with the carried item's id
(`TransferCalculatorScreen.sccMouseClicked()`, `pickFilter()`, `setFilterStack()`).

Scrolling over a filter slot (`sccMouseScrolled()`): Alt+scroll cycles the entry's tags/rarities
(`cycleTag()`; item tags via `ItemFilter.tagsOf`, Apotheosis rarities via `AffixRarity.tagsOf`);
otherwise it changes keep/leave by 1, or 8 with Shift, 64 with Ctrl, clamped 0..9999, and sends
`keepButton()` (`TransferCalculatorScreen.sccMouseScrolled()`). The mouse wheel direction `var7 > 0`
increases, `var7 < 0` decreases (`keep = keep + (scroll > 0 ? step : -step)`).

Ghost slots for JEI/EMI drag-and-drop are the 27 filter rectangles at x=8+col*18, y=73+row*18,
18×18; dragging a fluid bucket or chemical sends filter button/fluid/chemical actions
(`TransferCalculatorScreen.sccGhostSlots()`). The stage area (x+7..width-7, y+18..y+54) has a
tooltip with mode, rate and status (`overStage()`, `stageTip()`). Filter slot tooltips list item
name, `#tag`, fluid/chemical/source/exact/deny notes, keep/leave line and tips
(`sccRender()` tooltip block); the empty-slot tooltip is `scc.gui.transfer.filter.empty`.

Hover/click tooltips for filters and sides are handled by `SccButton.describe()` and
`renderTooltips()` (`SccButton.java`).

---

## 3. Rate per tier and pacing

### 3.1 Tier numbers

`SccTier` (`network/SccTier.java`) defines (fields/constructor `SccTier(String,int,int,long,int)`):

| Tier | `id` | `ticksPerOperation` | `parallelJobs` | `energyRate()` | `batch()` |
|---|---|---:|---:|---:|---:|
| Basic | `basic` | 40 | 1 | 1,000 | 32 |
| Red Dwarf | `red_dwarf` | 20 | 2 | 8,000 | 64 |
| Yellow Star | `yellow_star` | 10 | 4 | 64,000 | 128 |
| Blue Giant | `blue_giant` | 5 | 8 | 512,000 | 256 |
| Neutron Star | `neutron_star` | 2 | 16 | 9,007,199,254,740,991 (unlimited) | 512 |
| Singularity | `singularity` | 1 | 64 | 9,007,199,254,740,991 (unlimited) | max(32, `wormholeCap`) = 16,384 default |

- `TransferCalculatorBlockEntity.batch()` returns
  `tier() == SINGULARITY ? max(32, SccServerConfig.get().wormholeCap) : 32 * tier.parallelJobs`.
  `wormholeCap` defaults to `16384` and is reset to `16384` when set below 64
  (`network/SccServerConfig.java`, field/fix code around lines 93 and 1814; `batch()`).
- `SccTier.energyRate()` stores the value from `SccBalance.TierValues.energyRate()`, which returns
  9,007,199,254,740,991 when the configured energy per tick is ≤ 0 (`data/SccBalance.java`,
  `TierValues.energyRate()`; `SccTier` constructor sets `this.energyRate = this.builtIn.energyRate()`).
  `SccBalance` can override ticks/parallel/energy/range through server config
  (`data/SccBalance.java`, `withConfig()`; `SccTier.balance()`).
- The screen displays `scc.gui.transfer.rate` with `batch()` and `tier().ticksPerOperation()`, e.g.
  "32 items every 40 ticks" (`TransferCalculatorScreen` stage/rate line 591). The Jade/WTHIT
  provider exposes `batch`, `every = max(1, ticksPerOperation)`, mode, FE and status
  (`compat/jade/TransferCalculatorProvider.java`, `collect()`, `show()`).

### 3.2 Server tick loop, idle backoff and adaptive pacing

`TransferCalculatorBlockEntity.serverTick()` runs on the server only (`getTicker()`). Every tick it
decrements `orderCooldown` if positive, resets `inletBudget = tier().energyRate()`, decrements
`fedTicks` if positive, and if `cooldown-- <= 0` runs one pass:

1. `int base = Math.max(1, tier().ticksPerOperation()); this.work(level, pos);`
2. `boolean working = "working".equals(status());`
3. `idleRuns = working ? 0 : Math.min(idleRuns + 1, 8);`
4. `cooldown = working ? paced(level, base) : Math.max(base, Math.min(20, base << Math.min(idleRuns, 5)));`
   (`serverTick()`).
5. If not working: `paceFactor = 1`, `paceSeen = 0`; if `idleRuns >= 4` reset `paceStrikes = 0`.
6. `setWorking(working, cooldown)` marks the block active via `NetworkBlockEntity.ACTIVE`/glow
   (`NetworkBlockEntity.setWorking()`, `markWorking()`, `tickGlow()`, `ACTIVE` property is 25 ticks
   of glow after working; `applyGlow()` updates block state with flag 2).

Idle behaviour: the cooldown is **never shorter** than `ticksPerOperation` and is capped at 20
ticks; because Basic (40) and Red Dwarf (20) are already at/above 20, they do not slow down further
when idle; Yellow Star (10) goes to 20 after one idle pass; Blue Giant (5) goes 10, 20; Neutron Star
(2) goes 4, 8, 16, 20; Singularity (1) goes 2, 4, 8, 16, 20. A working pass resets `idleRuns` to 0
and uses the base/paced cooldown. `wake()` (neighbour change) sets `idleRuns = 0` and `cooldown = 0`
when it was idle (`wake()`), so the next tick runs immediately. (The comparison in `serverTick()`
is `cooldown-- <= 0` and the cooldown is then set to `base`, so the first pass at tick 0 is
followed by the next pass `base + 1` ticks later by the literal decrement order; GUESS this one-tick
offset is intentional or an unnoticed bug.)

Adaptive pacing (`paced(Level, int)`): for `base + 1` ticks and "parallel slots"
`max(1, 8 / (base + 1))`:
- If `parallelSlots > 1`, `mode != IMPORT` or `paceFactor > 1`, and `paceItems` (net items moved in
  the last pure-item pass, `batch() - remaining`) is between 0 and `batch()`, it measures
  `itemsPerPass = paceItems / paceFactor`; in export/both mode it keeps `paceRate` as the minimum
  seen rate, doubles `paceFactor` up to `parallelSlots` after two low readings when no hold is
  active, and returns `(base + 1) * paceFactor - 1`; if blocked or below 85% of the rate it halves
  the factor (minimum 1), sets `paceHoldUntil = gameTime + (600 << min(paceStrikes, 4))`, increments
  `paceStrikes` up to 8 and resets `paceSeen`. `paceMaxTicks = 8` (`PACE_MAX_TICKS=8`),
  `PACE_HOLD_TICKS=600`.
- Otherwise resets factor to 1 and returns `base` (`paced()`).
- `paceBlocked` is set in `pullIn`/`pushOut` when the target/container has no empty slot and the
  calculator is paced (`pullIn()` checks for an empty slot; `pushOut()` checks `countIn(target,key) <=
  0` when factor >1). `paceItems` is only set when the target is a plain item handler with no
  fluids/chemicals/sides/energy (`work()`).

The wall version runs the same `TransferCalculatorBlockEntity` ticker via its inherited
`getTicker()` (`WallTransferCalculatorBlock` inherits `TransferCalculatorBlock.getTicker()`).

---

## 4. Filter lists: whitelist, blacklist, exact, tags, deny, empty

### 4.1 Data model

- Two lists, `LIST_IMPORT = 0` and `LIST_EXPORT = 1`, each 27 slots
  (`TransferCalculatorBlockEntity.FILTER_SLOTS=27`, `filters[2][27]`). A slot stores an icon
  `ItemStack` (count 1), an optional tag string `tags[list][slot]`, booleans `exact`, `deny`,
  `asFluid`, `asChemical`, `asSource`, optional `chemIds`, and an int `keep[list][slot]`
  (`TransferCalculatorBlockEntity` fields).
- `setFilter(list, slot, stack)` copies the stack with count 1, refuses a duplicate non-tag entry
  with `indexOfSameFilter()` (same item + components ignoring damage? `ItemStack.isSameItemSameComponents`
  includes damage/components), clears the slot's tag/exact/matcher/tagTurn, clears deny if the new
  stack is empty and clears keep only when the new stack is empty (replacing a non-empty filter
  keeps its old deny and keep values; `setFilter()`). `addFilter(list, stack)` finds the first empty
  slot (duplicate check first); `indexOfFilter(list, stack)` returns the first slot whose
  `matches()` is true; `indexOfSameFilter()` ignores tag/fluid/chemical/source entries
  (`setFilter()`, `addFilter()`, `indexOfFilter()`, `indexOfSameFilter()`).
- `setFilterTag(list, slot, tag)` requires a non-empty icon; blank/null clears the tag; setting a
  tag clears exact, fluid, chemical and source flags (`setFilterTag()`). `toggleFilterExact()`
  only toggles when the slot has no tag and no fluid/chemical/source flag (`toggleFilterExact()`).
  `toggleFilterDeny()` requires a non-empty slot and maintains `denyCount[list]` (`toggleFilterDeny()`).
  `toggleFilterFluid()` cycles container item → fluid → chemical → source → container when the
  item has such contents; a tag slot refuses the toggle (`toggleFilterFluid()`, `fluidOf()`,
  `MekChemicals.chemicalIn()`, `ArsSource.isSourceItem()`).
- `setKeep(list, slot, keep)` clamps 0..9999 (`setKeep()`; `KEEP_MAX=9999`). Clearing a filter
  (`setFilter(..., EMPTY)`) resets keep to 0 (`setFilter()`).
- Saving/loading the filter state is in `saveAdditional()`/`loadAdditional()` (§10). Changing lists
  and mode `setMode()` copies a non-empty import whitelist to an empty export list when switching
  to Export, and copies a non-empty export list to an empty import list (clearing blacklist) when
  switching to Import (`setMode()`; `copyList()`).
- `returnsExport(stack)` is the original's protection against moving an item in a circle in Both
  mode: if `flowMode() == 2` and the stack matches the export list, it returns true when the import
  list is a blacklist or does not match the stack itself (`returnsExport()`). `pullIn()` skips such
  stacks. (The port engine strengthens this so an item matching the export list is never imported
  in Both mode, even when both lists explicitly name it; see §14.)

### 4.2 Matching rules

`hits(list, slot, stack)` (`TransferCalculatorBlockEntity.hits()`):

1. Empty filter icon → false. Empty stack → false.
2. If `tags[list][slot]` is non-null: if the string is an Apotheosis default-affix rarity (checked by
   `AffixRarity.isRarity()`/`matches()`), match by rarity; otherwise build a cached `ItemFilter`
   with entry `t:<tag>` (`ItemFilter.tagEntry(tag, null)`) and return `ItemFilter.accepts(stack)`
   (`hits()`, `matchers`).
3. If `tags == null`: when `exact` is true compare `ItemStack.isSameItemSameComponents(filter, stack)`
   (item + damage + data components); otherwise compare only `filter.getItem() == stack.getItem()`
   (`hits()`). In 1.7.10 the exact equivalent is item + damage + NBT (`ItemKey`); the non-exact
   equivalent is item only.

`matches(list, slot, stack)` = the slot is not deny, `hits` is true, and `denyCount[list] <= 0 ||
!vetoed(list, stack)` (`matches()`). `vetoed()` loops all deny slots of the list and returns true
if any deny entry hits the stack (`vetoed()`). A slot marked deny never matches as a positive entry.

`allowed(list, stack)` (used for import; `TransferCalculatorBlockEntity.allowed()`):

- If any deny entry exists and hits the stack: return `list == 0 && importBlacklist` (whitelist:
  denied; blacklist: allowed as an exception).
- Loop positive (non-deny, non-empty) entries; if one matches (after flag checks) return
  `list != 0 || !importBlacklist` (export/import whitelist true; import blacklist false).
- If no positive entry matched: return `!hasPositive ? true : list == 0 && importBlacklist`.
- Therefore:
  - Import whitelist (`importBlacklist == false`): empty list accepts everything; a list with only
    deny entries accepts everything except denied items; positives accept matching items except
    items vetoed by a deny entry.
  - Import blacklist (`importBlacklist == true`): positives are rejected; a deny entry re-allows the
    denied item; an empty list (or no positives) accepts everything except none.
  - Export (no blacklist flag): `pushOut()` loops only non-deny, non-empty export slots and calls
    `matches()`; an empty export list exports nothing. A deny entry in the export list vetoes the
    positive rules for that item.
  - Exact/loose flag applies to item entries; tag entries use glob/regex matching against all
    item tags (`ItemFilter.accepts()`; `ItemFilter.parse()`, `ItemFilter.glob()`, `ItemFilter.tagsOf()`).
  - `ItemFilter` supports `i:<item>`, `t:<tag or glob>` (± namespace), `f:<fluid>`, `x:<exact stack>`,
    leading `!` deny, and optional `@icon` after a tag for the icon only (`ItemFilter.parse()`,
    `tagEntry()`, `denied()`, `flip()`). The Transfer Calculator itself uses the per-slot arrays
    above, not text entries, except for tag entries which are wrapped in `ItemFilter.tagEntry()`.
  - `ItemFilter` caches per-item decisions and has `stamp()`; `ItemFilter.save()`/`load()` only
    handles the connector's own string filter list (`ItemFilter.save()`, `load()`).

---

## 5. "Leave" and "keep" amounts

- The single `keep[2][27]` array stores both concepts: list 0 (Import) is **leave N in the
  container** on import; list 1 (Export) is **keep N in the container** on export
  (`TransferCalculatorBlockEntity.keep`; UI tooltip in `TransferCalculatorScreen.sccRender()`:
  `scc.gui.transfer.leave` / `keep`, `leave.none` / `keep.full`; `scc.gui.transfer.keep.tip` /
  `leave.tip`).
- Default 0 means "no lower bound": import takes everything (leave nothing); export fills as much
  as fits ("Fill until the container is full"). Scroll steps 1/8/64; max 9999 (`setKeep()`,
  `sccMouseScrolled()`).
- Import (`pullIn()`): after `allowed(0, stack)`, it looks up `indexOfFilter(0, stack)` (first
  positive rule matching the stack) and `leave = keep[0][slot]` (0 if none). If leave > 0 it
  computes `remain = countIn(container, StackKey.of(currentStack)) - leave`; if ≤0 it breaks; the
  extraction loop is capped to at most `remain` items (and to the pass budget). `countIn()` matches
  full stack identity (item + components in 1.7.3; item + damage + NBT in 1.7.10 `ItemKey`), not
  loose item rules (`countIn()`, `pullIn()`).
- Export (`pushOut()`): iterates export filter slots round-robin starting at `nextExport`; for each
  non-empty non-deny item rule it obtains a `StackKey` (the filter stack's key for a plain entry,
  or a matching stock key for a tag entry through `exportPlan()`/`turn()`/`looseVariant()`). If
  `keep[1][slot] > 0`, it computes `room = keep - countIn(container, key)`; if ≤0 it skips the
  slot, else limits the amount to `min(passBudget, room, networkCount)` (`pushOut()`). If keep is 0
  it fills up to the pass budget and available network count. A failed insert sets
  `"targetfull"`.
- The UI displays the number over the filter slot (`SccGui.count()`), and the tooltip text is
  `scc.gui.transfer.keep`/`leave` with the value or `.full`/`.none`.
- In the port engine (§14), import leave counts the exact `ItemKey` of the stack being taken and
  export keep uses the exact `ItemKey` of the stack being exported (more strict than the original's
  filter-icon key for loose rules; documented in the engine Javadoc).

---

## 6. Redstone

- `redstone` is an int 0..2: `0 = IGNORE` (always runs), `1 = HIGH` (only with a neighbouring
  signal), `2 = LOW` (only without a signal) (`REDSTONE_*` constants; `redstone()`, `setRedstone()`
  uses `floorMod(value, 3)`).
- `redstoneOk(level, pos)`: mode 0 true; otherwise `level.hasNeighborSignal(pos)` compared with mode
  1 or 2 (`redstoneOk()`). `work()` checks it first; if not ok it sets status `"redstone"` and does
  not touch the target or network (`work()`).
- The screen button cycles it with `ACTION_REDSTONE=2` (`SccSettings.redstone()`; labels
  `scc.gui.transfer.redstone.0..2`: "Redstone: off", "Only with signal", "Only without signal").
  `neighborChanged()` calls `wake()` so a signal change on an idle calculator lets it run at once
  (`TransferCalculatorBlock.neighborChanged()`, `wake()`).
- `saveAdditional()` writes `redstone` int; `loadAdditional()` applies `floorMod(..., 3)`
  (`saveAdditional()`/`loadAdditional()`).

---

## 7. Sides

- `network/SideModes.java` stores `byte[3][6]`: three kinds `ITEMS=0`, `FLUIDS=1`, `CHEMICALS=2`
  (`TYPES=3`) and six faces in `Direction.values()`/`ForgeDirection` order (`FACES=6`; 1.7.10
  ForgeDirection order DOWN, UP, NORTH, SOUTH, WEST, EAST matches the six direction ordinals used by
  the original). Modes per cell: `AUTO=0`, `IN=1`, `OUT=2`, `BOTH=3`, `FUEL=4`, `OFF=5`
  (`SideModes` constants).
- `manual(kind)` is true when any face of that kind is non-zero. `input(kind, face)` true for IN
  and BOTH; `output()` true for OUT and BOTH; `fuel()` true for FUEL (`manual()`, `input()`,
  `output()`, `fuel()`). `cycle(kind, face, backward)` first fills every face of the kind with OFF
  when it was not manual, then steps through `{OFF, IN, OUT, BOTH}` forward or backward;
  `cycleAll()`, `allOff()`, `reset()` (all AUTO), `set(kind, face, mode)` (when setting a non-AUTO
  mode on an automatic kind, other faces become OFF) (`SideModes.cycle()`, `cycleAll()`, `allOff()`,
  `reset()`, `set()`).
- Side UI: `TransferCalculatorScreen.buildSides()` adds three tabs (`scc.gui.sides.tab.0..2`:
  Items/Fluids/Chemicals; Chemicals tab disabled without Mekanism, `scc.gui.sides.tab.nomek`), six
  face cells at `sideCellOf()` positions (18×18, base x=8, y=72; NORTH at (28,72), WEST at (8,92),
  EAST at (46,92), SOUTH at (28,112), UP at (82,72), DOWN at (82,112)), and three buttons (cycle all
  icon `cycle`, all off icon `sides_none`, automatic icon `wand`) at
  `x = left + 8 + 54 + 40`, `y = top + 72 + 18 + 3`, offset 18 pixels apart (16×16)
  (`TransferCalculatorScreen.buildSides()`, `sideCellOf()`, `renderSides()`). The panel also shows
  the block icon of the machine in front in the center slot, a horizontal legend
  `scc.gui.transfer.sides.legend` ("In: network → machine · Out: machine → network"), and the
  automatic/manual state text (`renderSides()`). Clicking a cell sends `sideAction(kind, face,
  false)`; right-click sends `sideAction(..., true)` (backward) (`cycleSide()`).
- In the machine, `work()` checks `sides.manual(kind)`: if items are manual, `moveManualSides()`
  loops all six directions and all three kinds, reads the per-side target capability
  (`manualTarget(level, targetPos, kind, face)`: ItemHandler/FluidHandler/Mekanism chemical), and
  when the side mode is IN/OUT/BOTH sets a temporary `flow` override:
  `IN (1) → flow = EXPORT (1)`, `OUT (2) → flow = IMPORT (0)`, `BOTH (3) → flow = BOTH (2)`; OFF,
  AUTO and FUEL do not transfer items/fluids/chemicals there (`moveManualSides()`,
  `flowMode()`). The override is restored in a `finally` block. When a kind is automatic, only the
  main calculator side (`facing().getOpposite()`) is used with the main `mode`; manual sides
  ignore the main mode (`work()`, `moveManualSides()`, `SideModes`; the lang text
  `scc.gui.transfer.side.own` / `sides.tab.tip` describes this). `listUsedBySides(kind)` tells the
  screen whether a filter list is still used when a kind has manual sides (`listUsedBySides()`;
  `listUsed()` in the screen).
- `SideModes.save(tag, "sides")` writes an 18-byte array only when at least one kind is manual
  (otherwise removes the key); `load()` resets all to AUTO, accepts only bytes 0..5, otherwise AUTO
  and tolerates shorter arrays by leaving the rest AUTO (`SideModes.save()`, `load()`). Menu side
  actions are `10..27`, `30..47`, `50..52`, `55..57`, `60..62` (§2.2).

---

## 8. Container/network access, slot order, ISidedInventory and full targets

### 8.1 Target access and inventory/sides rules

- The target is the block at `worldPosition.relative(facing())`; every capability lookup uses side
  `facing().getOpposite()` (`work()`, `StorageConnectorBlockEntity.handler()` convention in
  `docs/research/network-blocks.md` §1.8). The target chunk must be loaded (`level.isLoaded(target)`)
  and the claim reach check can refuse it (`claimReach.ok()`; status `"protected"`; `work()`).
  Create's fuel slot fallback is `CreateKit.fuelSlot()`; the target can be a plain item handler,
  fluid handler, energy storage, chemical handler, Ars Source/Soul handler, or manual side
  capability (`work()`).
- On 1.7.10 the container in front is an `IInventory`; if it is an `ISidedInventory`, automation
  must use `getAccessibleSlotsFromSide(side)`, `canInsertItem(slot, stack, side)` and
  `canExtractItem(slot, stack, side)` with `side = calculator facing.getOpposite()` (the face of the
  container the calculator touches). The original uses modern `WorldlyContainer`/capability side
  queries; the port engine models the 1.7.10 rule directly (§14).
- `StorageLogic.insert()` already respects `getInventoryStackLimit()`, `isItemValidForSlot()` and
  fills existing matching stacks before empty slots; the engine adds the ISided/container-side rules
  and a bounded memory window around `StorageLogic`.

### 8.2 Order of slots and network order

- Container slots are processed round-robin by `nextImport` in `pullIn()`: `nextImport` starts 0,
  and after a slot `var8` is processed it becomes `(var8 + 1) % slotCount` if something was taken
  (`pullIn()`). Export iterates the 27 export filter slots round-robin from `nextExport` and after a
  successful export advances to `(slot + 1) % 27` (`pushOut()`). Network insertion/extraction order
  is the `NetworkView` priority order: `insertOrder(i)` sorts connectors by store priority, puts
  whitelisted matching (`prefers()`) connectors first, and handles the void-overflow endpoint;
  `takeOrder()` sorts by extract priority when any connector sets one
  (`docs/research/network-blocks.md` §1.7; `network/NetworkView.java`, `insertOrder()`,
  `takeOrder()`, `insert()`, `extract()`). Network stock for export tags is read from
  `stockLookup(gameTime, 20)` (a 20-tick snapshot; `exportPlan()`, `looseVariant()`).
- Screen/filter slot order is row-major 0..26 in a 3×9 grid (`filterAt()`: `row*9+col`); the Import
  and Export lists each have their own order. Player inventory slots are 3×9 + hotbar (§2.2).

### 8.3 Full network/container and remainders

- Import (`pullIn()`): for each container slot it extracts a simulated stack
  `var2.extractItem(slot, take, true)`, simulates `network.insert(stack, true)` to get the accepted
  amount, extracts that amount actually (`extractItem(..., false)`), inserts it actually
  (`network.insert(..., false)`), and puts any remainder back into the container with
  `insertItem`/`ItemHandlerHelper.insertItemStacked`; only if that fails it drops through
  `network.giveBack(remainder, ...)`. If the network accepts nothing it sets `"storagefull"`; if
  the exact stack is non-empty and extraction simulation fails it breaks (`pullIn()`). The
  extraction/insert calls are split so simulated and actual changes match; a container that does
  not keep what it accepted is detected (`NetworkView`/connector voiding check, `rememberVoiding()`,
  `docs/research/network-blocks.md` §1.7) and any remainder that cannot be put back is given back to
  the network (`giveBack()`), not deleted.
- Export (`pushOut()`): checks network count for the planned `StackKey`; if zero and `craftExports`
  is enabled it may order the missing item (`orderMissing()`), otherwise it extracts a simulated
  stack `network.extractFree(key, amount, true)`, simulates insertion into the container with
  `ItemHandlerHelper.insertItemStacked` (or `otherInlet()` fallback if the container refuses all
  slots; tries the sides UP, NORTH, SOUTH, WEST, EAST, DOWN except the calculator's own side,
  requiring a single-item insert to fit; `otherInlet()`), and only if some fits does it actually
  extract that amount from the network and insert it into the container; the remainder of the
  actual extraction is given back to the network (`giveBack()`). If nothing fits it sets
  `"targetfull"` (`pushOut()`, `INLET_ORDER`, `otherInlet()`, `room()`).
- Statuses: `"working"`, `"idle"`, `"storagefull"`, `"targetfull"`, `"redstone"`, `"notarget"`,
  `"nostorage"`, `"offline"`, `"protected"`, `"ordering"`, `"nomatch"`, `"noenergy"`,
  `"noenergyin"` (`work()`, `keepReason()`; lang keys `scc.gui.transfer.state.*`).

---

## 9. Crafting what is missing ("Craft missing" / autocraft on export)

- `craftExports` is a boolean toggle (`craftExports()`, `setCraftExports()`; default false; menu
  button `ACTION_CRAFT_EXPORTS=6`; disabled in Import mode on the screen; lang
  `scc.gui.transfer.autocraft.on/off`, `.title`, `.tip` "Orders anything that should be exported but
  is not in storage.").
- In `pushOut()`, for a positive export rule item with network count ≤ 0: if `craftExports` and
  `mayOrder(key)` it calls `orderMissing(network, key, room(container, key, passBudget))`; `room()`
  simulates the container insertion to know how many fit (`pushOut()`, `room()`). Before ordering,
  it tries `looseVariant()` to find a stored variant of the same item when the rule is non-tag,
  non-exact and the filter stack has no components patch (`pushOut()`, `looseVariant()`).
- `orderMissing()`:
  - requires `craftExports`, a level, `amount > 0`, `mayOrder(key)` and at least one terminal on
    the network (`network.terminals()` non-empty) (`orderMissing()`).
  - caps the order amount to `min(batch(), 32 * SccTier.NEUTRON_STAR.parallelJobs)` = at most 512
    (for Basic batch 32 → 32; for larger tiers up to 512) (`orderMissing()`).
  - calls `ExportOrders.join(network, level, pos.asLong() + "/" + side, key, amount, max)`
    (`ExportOrders.join()` combines orders from terminals on the network for the same key, with a
    20-tick collection window, 20/200 tick retry/seen logic, and returns the number to order).
  - sets `orderCooldown = 200`; requests `FuelOrders.request(level, pos, network, key, count,
    FuelOrders.withSide(-2, side))`; on success sets status `"ordering"` and records
    `notBefore.put(key, gameTime + 20)`; on failure calls `ExportOrders.failed()` and sets
    `notBefore` to `gameTime + 200` (`orderMissing()`, `mayOrder()`, `FuelOrders.request()`).
  - `mayOrder(key)` refuses while `notBefore` is within 1..200 ticks and removes stale entries
    (`mayOrder()`). `awaitingExportPlan()` is `orderCooldown > 0` (`awaitingExportPlan()`).
- Quiet (`orderLoud=false` default): the calculator's orders show no popups, play no sound and stay
  out of the terminal job bar (still in the job list); `toggleQuiet()` toggles `orderLoud`
  (`quiet()`, `toggleQuiet()`; lang `scc.gui.transfer.quiet.*`).
- Menu button 6 and the screen toggle only affect export/both; Import mode hides/disabled it
  (`TransferCalculatorScreen.init()`, `sccRender()`).

---

## 10. NBT

`TransferCalculatorBlockEntity.saveAdditional()` (modern `CompoundTag`; names are the NBT keys):

- `mode` int (0..2)
- `sides` byte[18] via `SideModes.save(tag, "sides")`, only present if any kind is manual; layout
  kind-major `[items 6 faces, fluids 6, chemicals 6]` (`SideModes.save()`).
- `redstone` int (0..2)
- `blacklist` boolean
- `craftExports` boolean
- `orderLoud` boolean, written only when true
- `energy` boolean
- `state` string (status)
- `filters` list of compounds, one per non-empty filter slot of both lists:
  - `list` int (0 import, 1 export), `slot` int (0..26)
  - `id` string item registry id (e.g. `minecraft:iron_ingot`)
  - `fluid` boolean (`asFluid`)
  - `exact` boolean, only when true
  - `stack` compound, written when exact or the filter stack has components (`ItemStack.save(...)`)
  - `source` boolean, only when true
  - `chem` boolean and `chemId` string when a chemical entry
  - `tag` string when a tag/rarity entry
  - `deny` boolean, only when true
  - `keep` int, only when > 0
  (`TransferCalculatorBlockEntity.saveAdditional()`).
- Inherited from `NetworkBlockEntity`: `Facade` string if a façade, `OnCable` boolean when true,
  `SccLabel` string if a custom label (`NetworkBlockEntity.saveAdditional()`; `NetworkBlockEntity`
  fields; `CableBusBlockEntity.saveAdditional()` stores part entries with their states and NBT).
- `loadAdditional()` resets all arrays first, reads mode with `Math.floorMod(mode, 3)`, calls
  `sides.load()`, reads redstone `floorMod(..., 3)`, booleans, status string; for each filter entry
  validates `list 0..1`, `slot 0..26`, parses `id` through `BuiltInRegistries.ITEM` (unknown item
  skipped), optionally parses `stack` with `ItemStack.parse(...)` (invalid/empty keeps the item
  from `id`), reads fluid/exact/chemical/source/chemId (chemical flag cleared when chemId is null),
  tag (empty → null), keep clamped 0..9999, deny counted into `denyCount` (`loadAdditional()`).
- Not saved: `itemCap`/`fluidCap`/`energyCap`/`chemCap` caches, `inletBudget`, `fedTicks`,
  `nextImport`, `nextExport`, `cooldown`, `idleRuns`, pace state, `notBefore`, `orderCooldown`,
  `sourceId/sourceAt`, `returnedSlot/returnedAt`, `terminalsPokedAt`, `status` only is saved as
  `state` (the status itself is re-evaluated each tick; `TransferCalculatorBlockEntity` fields and
  `serverTick()`).
- For the port, `TransferSettings` stores the same ideas in 1.7.10 NBT; `TransferEngine` has no
  world or block entity. Remember that 1.7.10 `ItemStack.writeToNBT` writes `id`/`Count`/`Damage`/
  `tag`; tests fill the item registry or use the real game registry.

---

## 11. Screen layout, positions, colours, tooltips and the moving item stage

### 11.1 Layout

- Window `176×230`, title at `(8,4)`, panel `SccGui.panel(left, top, 176, 230, SccGui.BG)`, header
  at `(left+1, top+1, width-2, 14)` (`TransferCalculatorScreen` constructor, `renderBg()`;
  `SccGui.panel()`, `header()`).
- Stage panel: `(left+7, top+18, width-14 = 162, height 36)` (`stage()`; `STAGE_Y=18`, `STAGE_H=36`
  in `TransferCalculatorMenu`).
- Filter tabs: Import/Export split at `x=left+8` and `x=left+10+79`? `width1=(imageWidth-16-2)/2 =
  79`, y=top+56, height 14 (`init()`); each tab is a `SccButton.tabStyle`.
- Filter grid: origin `(left+8, top+73)`, 9 columns × 3 rows, 18 px pitch, slots 18×18
  (`FILTER_X=8`, `FILTER_Y=73`, `FILTER_COLS=9`; `filterX()`, `filterY()`, `filterAt()`). Each filter
  slot draws the item icon at `(filterX, filterY)`, optional badges at bottom-right
  `(+9,+9)` for fluid (`fluidBadge`), chemical (`chemicalBadge`), source (`sourceBadge`) or exact
  (`exactBadge`); deny mark at `(-1,-1)` (`denyMark`); keep/leave count at `(-1,-1)`
  (`SccGui.count()`), with `SccGui.shortNumber()` (`sccRender()`). Empty-tile ghost slot rectangles
  are drawn around the grid (`SccGui.slotsAround(left+8, top+73, 9, 3)`).
- Status inset: `(left+7, top+129, width-14, 14)` (`renderBg()`); status dot at `(left+10,
  top+133)` and clipped text starting `left+19, top+132` with max width `imageWidth - 27`
  (`sccRender()`). If the active filter list is not used (e.g., Import list while manual sides or in
  Export mode) the grid is veiled with `0x99000000 | BG` (`-1728053248 | BG`) and the inset shows
  `scc.gui.transfer.list.unused` in `MUTED`; otherwise shows `scc.gui.transfer.state.<status>` in
  `colourOf(status)` (`sccRender()`).
- Player inventory (menu): 3×9 at `(left+8, top+148)` plus hotbar 1×9 at `(left+8, top+206)`
  (`INV_Y=148`; `TransferCalculatorMenu` constructor); `renderBg()` draws `slotsAround` for both.
- Rail: `leftPos - 2 - 22`, width 22, top at `topPos`; 9 buttons each 16×16, spaced 18 px
  (`SccContainerScreen.rail()`, `railLeft()`, `renderBackground()`).
- Sides view (when Sides button selected): replaces the filter grid with the side tabs at y=56,
  six 18×18 side cells (positions in §7), the machine block icon in a slot below NORTH, the
  automatic/manual label and legend; rate text still at `y = top + 18 + 36 - 10` centered
  (`renderSides()`, `renderBg()`).

### 11.2 Colours

`SccGui` constants (`client/screen/SccGui.java`) used by the screen:

| Constant | ARGB/RGB | Hex | Use |
|---|---:|---|---|
| `BG` | `-15855079` | `#0E1219` | window panel, rail |
| `PANEL` / `HEADER` | `-15328217` / `-14801356` | `#161C27` / `#1E2634` | panel gradients |
| `BORDER` | `-13418406` | `#33405A` | panel border |
| `TEXT` | `-1511947` | `#E8EDF5` | normal text |
| `MUTED` | `-7497813` | `#8D97AB` | hinted/disabled text, unimplemented/not-used, status dot |
| `ACCENT` | `-10499592` | `#5FC9F8` | title, selection, active outline |
| `GOOD` | `-8660849` | `#7BD88F` | status `working` |
| `BAD` | `-1019528` | `#F07178` | status `notarget`, `nostorage`, `offline`, `protected` |
| `INSET_BG` | `-15920616` | `#0D1218` | status inset and stage base |
| `SLOT_BG` | `-15328219` | `#161C25` | slots |
| `BTN_TOP`/`BTN_BOT` | `-14011579`/`-14999248` | `#2A3345`/`#1B2130` | buttons |

- Rate line text colour is `-6310968` = `#9FB3C8` (`sccRender()`).
- Status text colour (`colourOf()`): `"working"` → `GOOD`; `"notarget"`, `"nostorage"`,
  `"offline"`, `"protected"` → `BAD`; every other status → `MUTED`. Status dot colour uses the same
  colour and flashes when working (`StarFx.statusDot()`).
- Tier frame colour `frameRgb()` = `tierRgb(tier)`: Basic override `14722618` = `#E0A63A`; other
  tiers use `SccTier.color()` (`SccTier.color()`; `SccContainerScreen.tierRgb()`): Red Dwarf
  `#D2483A`, Yellow Star `#F0BE2C`, Blue Giant `#3F7DF2`, Neutron Star `#D8EAF6`, Singularity
  `#FFAE58`. `frameBadge()` = `tierName(tier)` (`scc.tier.<id>`).
- `StarFx.frame()` draws the animated tier-coloured border and `StarFx.badge()` draws the tier name
  at top-right; `SccContainerScreen.renderBackground()` calls them for all `de.scc.calculator.*`
  screens (`starFrame()`, `frameRgb()`, `frameBadge()`).
- Fluid/chemical/source/exact badges have their own badge colours in `SccGui`
  (`BADGE_FLUID`, `BADGE_CHEM`, `BADGE_CHEM_HI`, `BADGE_SOURCE`, `BADGE_EXACT`, `BADGE_BG`;
  `SccGui.fluidBadge()` etc.).

### 11.3 The stage picture and the moving item

`TransferCalculatorScreen.stage()` draws the top panel (`x=left+7, y=top+18, w=162, h=36`):

1. `StarFx.stage()` paints an inset, vertical gradient from `#???` (blend of `-16447731` and the
   tier colour at 5%) to `-16051680` blended with the tier colour at 16%, and a seeded starfield
   (`StarFx.stage()`; `vGradient()`, `starfield()`, seed `pos.asLong()*17 + side`, so each
   calculator/side has a fixed star pattern; `stage()`).
2. Left circle: center `(stageX + 18, stageY + 13)` = `(left+25, top+31)`, radius 11, filled dark
   disc `-1072687582`, ring in tier colour at 35% (`StarFx.disc()`, `ring()`, `argb()`). Inside it
   is the **block icon of the block in front of the calculator** (the block at
   `blockEntity.getBlockPos().relative(blockEntity.facing())`, obtained as
   `getBlock().asItem()`); if there is air/no item it draws two sets of three small horizontal
   tier-coloured dashes instead (`stage()` lines 372-390).
3. Right circle (the network): center `(left+7+162-18, top+31)` = `(left+151, top+31)`, radius
   13 glow (`StarFx.glow()`), ring 11 and ring 7, disc 5 and disc 2; colour is the tier colour; glow
   and discs pulse smoothly (`0.3` when idle; `0.7 + 0.3*sin(time*0.18)` when `"working"`); three
   white orbiting dots rotate when working (`stage()` lines 390-419).
4. Track between the circles: `fromX = left+7+18+14 = left+39`, `toX = left+151-14 = left+137`,
   a 1–2 px horizontal line; an arrowhead is drawn at the right end when the mode is Import or Both
   (`mode != 1`), and at the left end when the mode is Export or Both (`mode != 0`) (two small
   vertical bars/arrow pixels in tier colour; `stage()` lines 421-437).
5. Moving item: one token travels along the track, controlled by the tier's ticks per operation:
   `period = max(4, tier().ticksPerOperation())`, `cycle = (long)(time / period)`,
   `t = time % period / period`; direction: Import always left→right (`var18 = mode != 1`), Export
   always right→left, Both alternates `cycle % 2 == 0` left→right and odd right→left (`var25` in
   `stage()`). The position uses smoothstep of `min(1, t / 0.8)` (`var26`, `var27`); 10 fading trail
   squares are drawn behind it (`stage()` lines 450-461). If energy mode is on, the token is a
   golden glow (`16769146` / `-3408`); otherwise the token is the next non-denied filter icon of
   the active page (`token(block, cycle)`: index `cycle % icons.size()` over slots 0..26 with a
   non-empty filter and not denied), rendered at 75% scale; if the page has no filters it draws a
   coloured square with a tier-coloured glow (`stage()` lines 462-478; `token()`). At `t >= 0.8` a
   white ring expands around the destination circle (`ring(radius 11..15)` fading; `stage()` lines
   479-485).
6. Below the stage, centered, the rate text `scc.gui.transfer.rate` = `"%s items every %s ticks"`
   with `batch()` and `ticksPerOperation` in `#9FB3C8` (`sccRender()` line 591).
7. Tooltip over the stage: `scc.gui.transfer.mode.title` + mode name, rate line in gray, and the
   status line (`scc.gui.transfer.state.<status>`) in green for `"working"` and dark gray otherwise
   (`stageTip()`).
8. Active state: `TransferCalculatorBlockEntity.setWorking()` sets `ACTIVE` for 25 ticks of glow;
   `StarFx`/the blockstate uses the active animated textures (§1.4). The screen's stage glow is
   driven by `"working".equals(status)`.

### 11.4 Other screen details

- Filter slot tooltips (`sccRender()`): item name, `#tag` in yellow, fluid/chemical/source/exact
  labels, switch hint, keep/leave line in aqua (or full/none), scroll hint in dark gray, Apotheosis
  rarity note, tag/deny hints; empty slot tooltip only when the carried stack is empty.
- Side cell tooltips: face name + kind, current mode label or automatic/off text, and whether this
  is the side touched by the panel (`scc.gui.transfer.side.own` vs `.tip`).
- The GUI is resizable/movable through `SccContainerScreen` (rail gutter and window pinning; not
  Transfer-Calculator specific) (`SccContainerScreen.init()`, `clampX()`, `clampY()`; GUESS the
  exact window persistence key—`windowKey()` uses the class simple name).
- `TransferCalculatorScreen` extends `SccContainerScreen<TransferCalculatorMenu>` and overrides
  `frameRgb()`, `frameBadge()`, `renderBg()`, `sccRender()`, `sccMouseClicked()`,
  `sccMouseScrolled()`, `sccGhostSlots()`; `hasRail()` true (`TransferCalculatorScreen`).

---

## 12. Known bugs and public reports

From `relatos/relatos.md` (user reports; wording/versions as written; status is as recorded in the
file):

- **#79 (closed, 2026-10-03) "Incompatibilidade Transfer Calculation / Hostile"**: exporting
  Apotheosis "Prediction" items loses the mob information, so nothing is exported (SCC 1.2.9,
  ATM10). This points at NBT/component identity in item export/filter matching
  (`relatos.md` lines 1204-1239).
- **#90 (closed, 2026-10-05) "Auto-crafting bug in Transfer Calculator"**: a Dyson Cube setup
  configured to request 16 Sail Packs kept accepting/requesting 512 Sail Packs multiple times,
  stalling other tasks; logs show repeated `accepted: 512x Solar Sail Package` orders (SCC 1.2.9)
  (`relatos.md` lines 1382-1422). Related to `craftExports`/`ExportOrders.join()` ordering and
  duplicate job requests.
- **#130 (closed, 2026-10-10) "2x Calculator Controller in the same network is intended?"**: a
  player used a Transfer Calculator connected to a wireless receiver and saw both ends of a network
  merged with two controllers; workaround in the report was to use a chest between networks
  (`relatos.md` lines 1872-1936). This is network merging/clarification, not Calculator item loss.
- **#190 (closed, 2026-10-18) "Tag import/export problems with apotheosis equipment and tools"**:
  importing Apotheotic equipment using pre-set affix rarity tags only counted diamond gear,
  regardless of Apotheosis rarity or other armor/tools (1.21.1) (`relatos.md` lines 2990-3023);
  relevant to `TransferCalculatorBlockEntity.hits()`'s `AffixRarity` special tag path.
- **#191 / #201 (closed, 2026-10-18 / 2026-10-19) fluid storage / Time Fluid**: a Transfer
  Calculator collecting Time Fluid put it into buckets instead of the network's fluid storage
  (SCC 1.4.7, All the Mods 10); the player asks for direct fluid insertion or a configurable output
  mode (`relatos.md` lines 3024-3036 and 3247-3298). Related to `unpackFluidContainer()`/fluid
  container handling.
- **#208 (closed, 2026-10-19) "TPS Causing Severe Lag with Transfer Calculator and Quarry"**:
  with high TPS the calculator was reported moving 16,384 items every 1 tick (Singularity
  `wormholeCap` default), causing lag; request to optimize Auto TPS behaviour (SCC 1.4.7)
  (`relatos.md` lines 3354-3397). See `batch()` and `serverTick()`/`paced()`.
- **#236 (closed, 2026-10-25) Process Calculator doesn't supply Source… and Transfer Calculator
  cannot filter it**: transferring Source with a Transfer Calculator in Export worked, but the
  Source wasn't selectable in the filter; a filled Source Jar did not behave like a bucket
  (`relatos.md` lines 4137-4190). Related to `toggleFilterFluid()` source mode/`ArsSource`.
- **#331 / #333 (closed, 2026-11-09) Transfer / Requester prediction filtering behavior
  inconsistency**: pressing Shift+right-click on a prediction slot to set `=` (wildcard/specific)
  failed to pull as expected, requiring manual per-entry additions (SCC 1.1.0, ATM10 AERO); the
  report is about transfer/requester prediction filtering (`relatos.md` lines 5768-5818).
- **#369 (closed, 2026-11-30) "Scc Transfer Calculator Autocrafting"**: "Autocraft If Missing" had
  delay between Check→Order→Receive→Send and could not keep a Bioreactor's 9 slots filled; also
  notes that creative storage did not show fluids and enchanted swords lost enchantments on some
  displays (SCC 1.7.0) (`relatos.md` lines 6627-6682). Related to `orderCooldown`, `notBefore`,
  `ExportOrders.join()` 20/200 tick rounds and `craftExports` UI.
- **#392 (closed, 2026-12-08) Improve Energy Import/Export Support…**: player could not find a way
  to import energy directly from Pipez cables and used a Sophisticated Backpacks battery as a
  workaround (`relatos.md` lines 7137-7157). Related to `energyMode`/`inlet` and energy import.
- **#171 (closed, 2026-10-15) Add Sophisticated Backpacks integration for Transfer Calculation and
  Storage Connector**: feature request, not a bug; backpacks were not recognized as inventories
  (`relatos.md` lines 2550-2569).
- **#2 (closed, 2026-09-22)** crash with Sophisticated storage controller (SCC 1.0.3) and other
  early reports are network/storage crashes; included in `docs/research/network-blocks.md` rather
  than a Transfer Calculator behaviour (`relatos.md` lines 1-…).

Source-level oddities/limits found while reading 1.7.3 (not user reports):

- **Wall panel cannot be turned with a wrench once hosted on a cable bus**: the bus block state has
  no `FACING` property, so `WrenchItem.rotated()` returns null and replies "noturn"
  (`WallTransferCalculatorBlock`; `PanelPlacement`; `network-blocks.md` §1.1).
- **Both ways with the same item in both lists**: `returnsExport()` only skips import for
  export-matching items when the import list is a blacklist or does not match the item; if the
  import whitelist explicitly includes an item that the export list also includes, `pullIn()` can
  move it in while `pushOut()` moves it out, so the item can churn between container and network.
  The port engine changes this to a hard one-direction-per-item rule in Both mode (§14).
- **Replacing a non-empty filter entry keeps its old `deny` and `keep` flags** (only clearing the
  slot resets them) because `setFilter()` clears deny and keep only when the new stack is empty
  (`TransferCalculatorBlockEntity.setFilter()`). This can surprise users changing a denied filter
  to another item.
- **The server tick cooldown comparison is `cooldown-- <= 0` before assigning `cooldown = base`**,
  making the effective interval `base + 1` ticks after the first pass (see §3.2; GUESS as an
  unnoticed off-by-one, not confirmed against gameplay).
- **A loose filter's keep uses the filter icon's exact `StackKey` for countIn** (unless it is a tag
  entry, where the turned stock key is used), not every item matching the loose rule; variants can
  therefore exceed the intended keep count (`pushOut()`, `countIn()`).
- **Fluid container unpacking sends empty containers back into the container slot**, not into
  network storage, and if the slot is full it falls back to `network.insert`/`giveBack`
  (`unpackFluidContainer()`).
- **The block is an `IItemHandler` network inlet on every side** (`NetworkInlet`, no side check);
  its energy inlet is only on the front face (`energyInlet()` side null or facing) (§1.1, §10).

---

## 13. Energy, fluids, chemicals, Source and souls

### 13.1 Energy (FE)

- `energyMode` is toggled by menu action 7/screen button `energy` (`scc.gui.transfer.energy`, icon
  `energy`; `energyMode()`, `setEnergyMode()`; NBT `energy`; default false). With FE off the block
  exposes no energy capability (`energyInlet()` returns null) and ignores energy on the target.
- `energyInlet(Direction side)` returns the internal `inlet` only when `energyMode` and `side ==
  null || side == facing()` (the front face pointing at the target; so power cables can feed the
  network through the calculator's front). `inlet.receiveEnergy(amount, simulate)`:
  - allows only `energyMode` and positive amount; limits to `inletBudget` (`reset` each tick to
    `tier().energyRate()`), simulates `network.giveEnergy(amount, true)`, then feeds via
    `SccPowerGrid.feed(network, powerSource(), accepted)` and subtracts the fed amount from
    `inletBudget`, sets `fedTicks = 40` and status `"working"` (`inlet` anonymous
    `IEnergyStorage`, `serverTick()`, `FED_TICKS=40`).
  - `getEnergyStored()`/`getMaxEnergyStored()` read `network.powerStored()/powerCapacity()`;
    `canExtract()` false, `canReceive()` true (`inlet` field).
- `moveEnergy(network, targetEnergy)` (`work()` only when `energyMode` and target has an
  `IEnergyStorage`):
  - amount per pass `max(1, min(tier().energyRate(), Integer.MAX_VALUE))` (`moveEnergy()`);
  - **import** (mode Import or Both, target `canExtract()`): simulate target `extractEnergy(amount,
    true)`, simulate `network.giveEnergy(extracted, true)`, extract actually, feed with
    `SccPowerGrid.feed(network, powerSource(), extracted)`, give back any shortfall to the target
    (`var2.receiveEnergy(acc - fed, false)`), mark worked (`moveEnergy()`);
  - **export** (mode Export or Both, target `canReceive()`, and only while `fedTicks == 0`):
    simulate target `receiveEnergy(amount, true)`, `SccPowerGrid.draw(network, "export", amount,
    false)`, receive actually, give back any excess via `SccPowerGrid.giveBack`, mark worked
    (`moveEnergy()`);
  - `energyRefused`/`energyWantsExport`: set when a direction was expected but the target could
    not extract/receive; statuses `"noenergy"` (target gives no FE) and `"noenergyin"` (target only
    takes FE — set Export) (`moveEnergy()`, `work()`; lang `scc.gui.transfer.state.noenergy*`).
  - `powerSource()` returns a cached 20-tick source id based on the block's custom label or the
    block in front (`powerSource()`, `findSource()`).
- Energy costs of the network/active state: `SccPower.costOf()` scale 100 by tier; `ACTIVE` block
  state/animation only while working (`setWorking()`).

### 13.2 Fluids

- Fluid target capability is cached (`fluidCap`); `moveFluids()` per pass budget `batch() * 250`
  mB (`MB_PER_UNIT = 250`; `moveFluids()`).
- `drainIn()` (Import or Both): iterates target `IFluidHandler.getTanks()`; for each non-empty tank
  checks `fluidAllowed(0, fluid)` (same filter/emptylist/blacklist semantics using `asFluid` slots;
  in Both mode skips a fluid that the export list names unless the import list names it and is not
  blacklisted: `flowMode() != 2 || !fluidNamed(1, fluid) || fluidNamed(0, fluid) &&
  !importBlacklist`); simulates drain/network insert, then drains/inserts actually and fills back
  any remainder into the target; status `"storagefull"` (`drainIn()`, `fluidAllowed()`,
  `fluidNamed()`).
- `fillOut()` (Export or Both): loops 27 slots with `asFluid[1][slot]`, gets fluid from the slot's
  item (`fluidOf()`), checks network count (`network.countFluid`), simulates target fill, drains
  from network and fills target, reinserts any remainder into network; status `"targetfull"`
  (`fillOut()`).
- Fluid filter slots: right-click a filter slot containing a fluid container (bucket, tank, etc.)
  cycles container↔fluid (and chemical/source if applicable) by `toggleFilterFluid()`; the icon
  stays the container item, the fluid name is shown with `scc.gui.transfer.filter.fluid`; `fluidOf()`
  asks the item capability for its first non-empty tank. `FluidBuckets`/`SubstanceItem` support the
  picker and JEI/EMI ghost slots (`TransferCalculatorScreen.sccGhostSlots()`, `pickFilter()`;
  `network/ItemFilter.fluidEntry()`).
- `pullIn()` can also unpack fluid containers from a machine's item handler when the target also
  has a fluid handler (`tankTarget`; `unpackFluidContainer()`): checks `fluidAllowed(0, fluid)`,
  drains one item, inserts fluid into network, returns the empty container to the same container
  slot (with a 40-tick `returnedSlot`/`returnedAt` grace to avoid immediately unpacking the same
  returned container), else network/giveBack; logs once `SccLog.info("transfer", ...)`.
- `plainTank`/`tankSide()` fallback tries other sides of the target for Mekanism plain tanks
  (`chemicalHandler()`, `tankSide()`).

### 13.3 Chemicals, Source and souls

- Mekanism chemicals (`MekChemicals` presence, optional): `chemicalHandler()` resolves the target
  capability; `moveChemicals()` budget `batch()*250` mB; `drainChemIn()`/`fillChemOut()` mirror
  fluids using `asChemical`/`chemIds` slots, `chemicalAllowed()`, `chemicalNamed()`, `plainTank`;
  status storagefull/targetfull; `toggleFilterFluid()` can mark a chemical container slot as
  chemical; menu `filterChemicalButton()` sets a chemical entry (`setFilterChemical()`).
- Ars Nouveau Source: `moveSource()` budget `batch()*100`; `sourceSlot()` looks for an `asSource`
  slot; import/export use `SourceHandler.extract/receive` and `network.giveSource/drawSource`;
  filter toggle via `asSource`; Status/lang source filter note (`scc.guide.integrations`); issue
  #236 says Source was not selectable in 1.4.10, fixed later in 1.7.3 source (`moveSource()`,
  `sourceAllowed()`).
- Industrial Foregoing Souls: `moveSouls()` budget `batch()*10`; `soulSlot()` finds a soul item
  filter (`IfSouls.isSoulItem`); import/export through `SoulHandler` and network souls; `soulDenied()`.
- These extra kinds are outside the pure item engine (§14); the port will add adapters when the
  network/capability layer exists.

---

## 14. Part 2 — the pure item engine on this branch

The package `versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/transfer` has no
world, block, packet or screen code. It builds on `ItemKey` and `StorageLogic` (`List<IInventory>`)
and mirrors the parts of the original that can be decided without the world:

- `TransferMode` (`IMPORT=0`, `EXPORT=1`, `BOTH=2`, default Import), `RedstoneMode`
  (`IGNORE/HIGH/LOW` + `allows(powered)`), `SideModes` (3 kinds × 6 ForgeDirection faces, AUTO/IN/
  OUT/BOTH/FUEL/OFF, cycle/back/allOff/reset/set, NBT byte[18], `effectiveMode()` mapping IN→Export,
  OUT→Import, BOTH→Both).
- `TransferTier` repeats the original's tier numbers (ticks, parallel jobs, energy, batch with
  `DEFAULT_WORMHOLE_CAP=16384`, Singularity floor 32) and `TransferPacing` repeats the idle
  `idleRuns`/`cooldown` formula (`max(base, min(20, base << min(idleRuns,5)))`, cap 8, rest at 4,
  wake reset). The block can call these later; adaptive pacing (`paced()`) is not in the engine.
- `FilterList` (27 slots each, empty = accept all on import / export nothing on export; loose
  item match, exact `ItemKey` match, deny/veto, whitelist/blacklist `accepts()` rule, keep values,
  duplicate prevention, copy). Tags are 1.7.10 Ore Dictionary names/globs (`FilterList.matchesOreDictionary()`
  uses `OreDictionary.getOreIDs()`/`getOreName()`; `*` is a wildcard), not modern item tags.
- `TransferSettings`: mode (with original list-copy on mode switch), redstone, import blacklist,
  both lists, sides, craftExports, quiet/orderLoud, energyMode; `writeToNBT()`/`readFromNBT()` with
  `mode`, `redstone`, `blacklist`, `craftExports`, `orderLoud`, `energy`, `sides` byte[18],
  `filters` list (`list`, `slot`, `id`, `damage`, `stack` via ItemStack NBT, `exact`, `tag`,
  `deny`, `keep`). Unknown/missing/wrongly typed values and unknown items fall back to defaults
  (keep clamps 0..9999 like the original; invalid sides reset; invalid filter entries are skipped).
- `TransferEngine.work(network, container, touchedFace, powered)`:
  - respects redstone before reading anything; resolves manual/auto item side mode;
  - excludes the container (and a vanilla `InventoryLargeChest` that contains it) from the network
    list and de-duplicates network references (`sameStorage()`), so the same chest on both sides
    never moves anything into itself;
  - reads the container once per call into memory, applies ISidedInventory slot accessibility and
    `canInsertItem`/`canExtractItem` for the touched face plus `isItemValidForSlot()`;
  - uses `StorageLogic.insert()`/`extract()` on in-memory views (`MemoryInventory`) to plan all
    changes, writes the real inventories only after planning, and rolls both sides back from
    snapshots if any `setInventorySlotContents`/read throws (so items are never lost or doubled;
    what does not fit stays at the source);
  - in Both mode an item matching a positive export rule is never imported (no circle); import
    leaves `leave` exact-`ItemKey` items in the container; export keeps `keep` exact-`ItemKey` items
    in the container; directions share one tier batch and alternate first direction in Both so both
    make progress;
  - reads at most `slotReadBudget` network slots per call (default 256; `slotReadBudget` configurable)
    and the container once; a full container is detected from the container snapshot without
    scanning the network; import insertion windows are capped (64 slots) and scan cursors remember
    where to continue. `MoveResult` returns moved count and status (`WORKING`, `IDLE`, `REDSTONE`,
    `TARGET_FULL`, `STORAGE_FULL`, `NO_CONTAINER`, `NO_STORAGE`, `ERROR`).
- Tests in `src/test/java/.../transfer`: 1,500 random steps in each mode with fixed seeds and
  conservation, filter rules (whitelist/blacklist/deny/exact/Ore Dictionary glob), leave/keep,
  ISidedInventory/side modes, full targets/partial fits, throwing inventories (read/write/validity),
  same chest/double chest on both sides, 1,000-kind bounded-read test, tier batch and pacing, NBT
  round trip and broken NBT fallbacks. They fill the item registry for tests via reflection because
  Forge's loader is not running under JUnit.

---

## 15. Plan for the 1.7.10 block, screen and wall version (once the cables exist)

This is a plan, not part of the research result; the block/screen/wall classes are **not** added by
this task because two other agents are changing the network/cable classes at the same time.

1. **Block + tile entity** (after `Cable`/`NetworkBlockEntity`/`NetworkView` exist in the port):
   - Add a tier-aware transfer calculator block (six tier blocks or metadata; reuse the port's
     existing registration style in `SccPort`) with `facing` (ForgeDirection/6 metadata values) and
     `active` state, default facing north, placement facing the clicked face's opposite, hardness
     2.0/resistance 6.0/metal sound, and `BlockContainer`/`ISidedInventory`-compatible tile entity.
   - The tile entity holds `TransferSettings` + `TransferEngine` + `TransferTier`, ticks with the
     `TransferPacing` numbers, reads `IInventory` at `relative(facing)` with side
     `facing.getOpposite()`, wakes on neighbor change, checks redstone, resolves the network's
     `List<IInventory>` (deduplicating connectors/own storage as in `network-blocks.md`), calls
     `engine.work(...)`, marks active/glow and syncs status; exposes an item/energy inlet on the
     front face like the original; applies a server power cost per §1.1 when the controller/power
     layer is ready.
   - Save/load `TransferSettings` NBT (same keys as §10/§14), plus facade/label/onCable inherited
     from the port's network base entity. Recipe: shaped iron/hopper/redstone/terminal; register
     tier upgrades in the Star Forge when that exists.
   - Item movement uses the tested engine. Fluids, Mekanism chemicals, energy, Source, souls and
     crafting orders are **not** in the engine yet; add thin capability adapters later (fluid
     storage/capability first, energy inlet via the RF/FE bridge, craft orders via `ExportOrders`
     equivalent), each behind its own tests. The original uses modern capabilities; in 1.7.10 use
     `IFluidHandler`/RF API as available in the dev tree (GUESS which GTNH RF API is present; see
     `network-blocks.md` §8/§10).
2. **Menu + screen**:
   - `Container` 176×230 with 3×9 player inventory at y=148 and hotbar at y=206, filter tabs at
     y=56, 3×9 18 px filter grid at (8,73), status inset (7,129,162,14), stage (7,18,162,36),
     rail buttons (mode, redstone, list, import/export tabs, craft, energy, sides, quiet), side
     panel with 6 face cells and tabs, ghost slots for JEI if present.
   - Port every GUI control/default from §2/§11 (`whitelist`/`blacklist`, 27 slots per list, keep
     scroll 1/8/64, shift-right-click exact, shift-left-click deny, Alt-scroll ore-dictionary
     tags/globs with an icon, click-to-pick item, filter tooltips, side modes, craft/quiet/FE
     toggles). Draw the stage as in §11.3 with the block in front icon, tier-coloured rings,
     arrowheads, moving token (filter icon or FE glow), pulse and rate text using the same positions
     and `SccGui`/tier colours. Use the tier textures for frame/badge. Do not copy newer-version
     assets or text (only 1.7.3 textures/lang, credited in `licenses/` and file headers).
3. **Wall version**:
   - Once the cable bus/part system exists, add `BlockWallTransferCalculator` as a `CablePart`
     panel hosted in the cable tile entity (same tile entity class as the full block, facing the
     clicked face's opposite; shape = 12×12×2 plate plus neck, cable arms from the bus; waterlogged;
     drops the cable when `onCable`; recipes shapeless full↔wall per tier). Placement goes through
     the port's panel-placement path (same block or adjacent, as `PanelPlacement.onUse()`), and the
     wrench limitation on a cable follows the cable design (either document "take off to turn" or
     provide a port-specific turn rule, decided by the cable owner). It opens the same menu/screen
     and runs the same engine/ticker; no separate item logic.
4. **Verification when the block exists**: unit tests for translation settings/NBT/tier rates and
   engine cases already exist; add gametest/server checks with item counts before/after for import,
   export, both, leave/keep, sides, full container/network, same chest on both sides, and a thrown
   inventory; test a dedicated server for NBT reload and chunk unload. Do not start the game in
   this task; the reviewer does that.
