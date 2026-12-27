# Super Cool Calculator 1.7.3 — Calculation Crafters, lattice, spire and starlight decoration

Study for the 1.7.10 port, based only on the 1.7.3 sources and assets (MIT, XxRonaldxX).
Java paths are relative to `fonte-1.7.3/de/scc/calculator/`; data and assets are under
`x/data/scc/` and `x/assets/scc/`. `GUESS` marks an inference. Nothing here was tested in a
running game; the numbers come from the decompiled sources, recipe JSON and textures.

## 1. Starlight decoration (`cosmos/Cosmos.java`)

Three block families in the five star colours (`STAR_COLOURS` = Red Dwarf, Yellow Star, Blue Giant,
Neutron Star, Singularity; the Basic tier has no starlight block). Ids are `starlight_lamp_<tier>`,
`starlight_glass_<tier>`, `starlight_path_<tier>`. All are creative-tab blocks of the mod.

| Family | Class / properties | Light | Shape / sound | Hardness, resistance |
|---|---|---:|---|---|
| Starlight Lamp | `Block`, map colour quartz, `SoundType.GLASS` | 15 | full cube (element `0..16`), textured `starlight_lamp_<tier>` on all faces | 0.6, 0.6 |
| Starlight Glass | `TransparentBlock`, no occlusion, not suffocating, not view-blocking, no mob spawns, not a redstone conductor, `SoundType.GLASS` | 15 | full cube, translucent, same texture all faces | 0.4, 0.4 |
| Starlight Path | `SlabBlock`, map colour stone, `requiresCorrectToolForDrops`, `SoundType.POLISHED_DEEPSLATE` | 15 | slab: bottom half `0..8`, top half `8..16`, double block `0..16`; top/bottom use `starlight_path_<tier>`, sides use `starlight_path_<tier>_side` | 1.5, 6.0 |

- **Textures**: every starlight texture is 16×16×N (lamp/glass 16×256 = 16 frames; path top and
  side also 16×256; see `textures/block/starlight_*`). Each `.png.mcmeta` is
  `{"animation":{"frametime":5,"interpolate":true}}`: a gently pulsing animation, frame every
  5 ticks, interpolated. The block models are single full cubes / slabs (no connected-texture
  logic in code; "connection" is the side/top texture assignment and the animation metadata).
- **Walking / collision**: lamp and glass are ordinary full blocks. Path is a vanilla slab:
  half-height collision on the bottom or top half, full block when double, and the step sound
  above is what the player hears when walking on it (`SlabBlock` uses its properties' sound).
  There is no speed or potion effect in 1.7.3.
- **Tooltip** (`client/cosmos/CosmosTooltips.java`): every one of the 15 blocks adds
  `scc.starlight.tip` ("Pulsing starlight - light level 15.") coloured with the tier colour
  (`SccTier.color() & 0xFFFFFF`) and `scc.starlight.tip2` ("Eight of one kind + a dye: recolor
  them.") in dark grey. Creative tab: the mod's own tab (`gearBlock`).
- **Recipes** (`x/data/scc/recipe/starlight_*`; tags are the five items of that family):
  - Lamp: shaped ` G / GMG / G `, G = `minecraft:glowstone` ×4, M = the tier matter
    (`red_dwarf_ember`, `sun_core`, `blue_plasma`, `neutronium`, `dark_matter` ×1) → 4 lamps.
  - Glass: shaped `GGG / GMG / GGG`, G = clear glass tag (`c:glass_blocks/colorless`; 1.7.10
    `blockGlassColorless`/`blockGlass`) ×8, M = tier matter ×1 → 8 glass.
  - Path: shaped `LLL`, L = 3 lamps of the tier → 6 paths; stonecutter `lamp -> 2 paths`
    (5 files, no stonecutter block in 1.7.10).
  - Dyeing / recolour: shaped `LLL / LDL / LLL`, L = 8 blocks of any of the five kinds of the
    family (internal tag `scc:starlight_lamps`, `scc:starlight_glass`, `scc:starlight_paths`),
    D = dye (red_dwarf → red dye 1, yellow_star → yellow dye 11, blue_giant → light blue dye 12,
    neutron_star → white dye 19, singularity → purple dye 5) → 8 blocks of the target tier.
    Recipe ids end in `_dyeing`.

## 2. Calculation Crafter (`network/CalculationCrafterBlock.java`, `CalculationCrafterBlockEntity.java`)

### 2.1 Blocks and tiers

Six blocks: `calculation_crafter` (Basic, no suffix) and `calculation_crafter_<tier>` for the
other five. They use `deviceProps()`: `strength(2.0F, 6.0F)`, `SoundType.METAL`, full cube,
`NetworkBlockEntity` with boolean `ACTIVE`. The active state swaps the side texture to
`calculation_crafter_<tier>_active` and the top to `_top_active` (the model is a hollow square
frame: top/bottom slabs, four 3×10×3 corner pillars and a 10×10×10 inner core, 7 boxes total).
Active textures are 16×128 (8 frames, Singularity 16×256 = 16 frames) with a `.mcmeta`
animation. No light level, no window: right-click prints chat info.

| Tier | Id | `ticksPerOperation` (speed) | `parallelJobs` (capacity) | Energy (raw hundredths FE/t, `SccPower`) |
|---|---|---:|---:|---:|
| Basic | `basic` | 40 | 1 | 200 (2 FE/t) |
| Red Dwarf | `red_dwarf` | 20 | 2 | 300 (3 FE/t) |
| Yellow Star | `yellow_star` | 10 | 4 | 400 (4 FE/t) |
| Blue Giant | `blue_giant` | 5 | 8 | 600 (6 FE/t) |
| Neutron Star | `neutron_star` | 2 | 16 | 800 (8 FE/t) |
| Singularity | `singularity` | 1 | 64 | 1200 (12 FE/t) |

`scale(200, tier)` is ×1, ×1.5, ×2, ×3, ×4, ×6. Power group is `"crafters"`
(`SccPowerGrid.group("crafters", true, 70, 0xB494B0)`); while the network is offline or the group is
shed the crafter does nothing (`SccPowerGrid.powered(view, "crafters")`). The controller bills each
crafter every second; the crafter itself does not draw energy per craft.

### 2.2 What one crafter holds

- A list `jobs`, `long completed`, and transient `pace` (double, starts at 1 when the first job is
  accepted), `horizonTick`/`horizonUsed` for Singularity instant crafts, `lastSignature`.
- Each `Job` holds: a 9-slot `StackKey[] pattern` (the 3×3 grid), optional recipe id
  (`ResourceLocation`), optional result `StackKey`, `remaining` crafts (long), `owner` (job id,
  long), and `status` (string). A job is busy while `remaining > 0`.
- `JobInfo(result, remaining, status)` is what the Great Crafter window lists.
- NBT (`saveAdditional`/`loadAdditional`): `"jobs"` list of compounds with `"pattern"` (list of
  `{s, i}` slot + encoded StackKey), `"remaining"`, `"owner"`, optional `"recipe"`, `"result"`,
  `"status"`; plus `"completed"`. Legacy single job `"pattern"` is read when `"jobs"` is empty.
- Capacity = `max(1, tier.parallelJobs)`; speed = `tier.ticksPerOperation`.
- Public job queries: `hasFreeSlot/freeSlots/capacity/speed/isBusy/remaining/completed/busySlots/
  status/resultItem/patternCopy`, `startJob(pattern, recipeId, count[, owner])`,
  `cancelJob([owner])`, `releaseJob(owner)`, `renameOwner`, `releaseOrphans`, `jobInfos`.

### 2.3 Running crafts

- Every server tick with at least one busy job and a powered network:
  `pace = min(pace + network.jobSpeed() / max(1, speed), 64.0)` (`jobSpeed` is 1 without job
  accelerators; the port has no Job Accelerator block yet). `int rounds = (int) pace;
  pace -= rounds; attempts = capacity * rounds`, capped by 64×rounds loop rounds. For every busy
  slot, `craftOnce` runs one craft.
- `craftOnce` looks up the recipe by id. If missing: status `"recipe"`, remaining cleared, wake the
  owner. Otherwise it builds a 3×3 `CraftingInput` from the pattern and:
  1. counts pattern items; if stock isn't enough, tries to substitute an available variant with the
     same item, different damage/NBT, not bred/enchanted (`variantFor`, stock snapshot cache 20
     ticks);
  2. if still short: status `"missing"`, wake owner, return false;
  3. extracts items from the network (through `NetworkView.availableFor`/`extract`), placing one
     per pattern slot; shortage returns all extracted items (`giveBack`) and sets `"missing"`;
  4. matches the recipe; a failed match returns the grid and sets `"missing"` (or `"nomatch"` and
     clears remaining when no substitution was tried); `assemble` empty → `"empty"`, grid returned;
  5. on success: `getRemainingItems` (tools/containers) given back, recipe credit to the owner job,
     result given back to the network (`giveBack`), `remaining--`, `completed++`, status cleared;
     at zero wakes owner and `JobWake.freed()`.
- If no craft succeeded in a tick, status stays as set and the owner is woken; `jobSignature`
  (`remaining:status:owner|…`) triggers a network sync when it changes.
- `releaseOrphans(setOfLiveJobIds)` removes every job whose owner is not 0 and not in the set
  (terminal job vanished); returns the count.
- **Singularity instant crafts** (`horizon`, `SccServerConfig.instantCrafts` default 256,
  range 0..100,000): on `startJob`, while powered and `horizonUsed < instantCrafts` in that game
  tick, it immediately crafts the job with `craftOnce` (so single-step crafts can finish in the
  tick they arrive). `SccPowerGrid` group `"crafters"` must be powered.
- Right-click message (`CalculationCrafterBlock.useWithoutItem`): `scc.msg.crafter.info` with
  tier id, capacity, speed, network node count, storage count; if busy also
  `scc.msg.crafter.job` with remaining, completed and status. (Port: chat message.)

### 2.4 Orders and crafters

`CraftJob` delegates each crafting-grid step to calculation crafters: it stops when no crafter has
a free slot (`"nocrafter"`), assigns as many crafts as fit across crafter slots (spread evenly,
at most 16 per crafter when sharing with other jobs), waits for `remaining` to reach zero, and on
failure/cancel calls `cancelJob(this.id)` on every delegate. `Formula` used in the original order
preview/ETA (`SccOrderCommand.eta`, `OrderPreview.rates`): fastest crafter speed =
`min(ticksPerOperation)` (default 40), biggest crafter capacity = `max(capacity)` (default 1), time
for a crafting step = `ceil(crafts / capacity) * speed`, divided by `jobSpeed()`. 1.7.3 has no
order without a crafter (`scc.msg.craft.nocrafter`); the port's order package already executes
orders without one and keeps that path.

## 3. Big and Huge Calculation Crafters (`star/GreatCrafterBlock.java`, `GreatCrafterBlockEntity.java`, `Multiblock.java`)

- Base ids `big_calculation_crafter`, `huge_calculation_crafter`; tier suffixes like the single
  crafters. Big = multiblock size 3 (`units = 3² = 9`), Huge = size 5 (`units = 25`).
  Properties `panelProps()` (no occlusion) with `lightLevel` 7 (Big) and 9 (Huge);
  `strength(2.0F, 6.0F)`, metal sound. Block states `ACTIVE` and `FORMED`. Unformed shape full
  cube; formed shape = box `0..16 × 0..6 × 0..16` plus `3..13 × 6..12 × 3..13` (core).
- **Structure**: the core in the middle; every other block in the horizontal square of radius
  `reach = size / 2` (1 for Big, 2 for Huge) at the same Y must be `crafter_lattice`
  (Big 8, Huge 24). At the four corners of the ring, each column `y+1 .. pillarHeight(size)`
  (1 for size 3, 2 for size 5) must be `crafter_spire` (Big 4, Huge 8). Survey also checks a
  square of radius `reach + 2` for another multiblock core whose reach overlaps (`blocked`, text
  `scc.gui.greatcrafter.blocked`). Survey runs when `(gameTime + pos.asLong) % 10 == 0` and on
  the first tick; if any needed chunk is not loaded the survey returns `null` (nothing changes,
  no loading). Formed changes set `FORMED` on core, every lattice and every spire and play
  `BEACON_ACTIVATE`/`BEACON_DEACTIVATE` (0.8/1.3); while formed it re-applies `FORMED` every 40
  ticks. Breaking the core clears `FORMED` on ring and spires.
- **Capacity**: `unitCapacity = max(1, tier.parallelJobs)`, `fullCapacity = unitCapacity * units`,
  `capacity = complete ? fullCapacity : 0`. Speed and all other job rules are inherited from
  `CalculationCrafterBlockEntity` (same NBT keys plus `gcComplete/gcDecks/gcPillars/gcBlocked/
  gcFirst/gcFirstPillar`).
- **Lattice / Spire building parts** (`star/MultiblockDeckBlock.java`,
  `MultiblockPillarBlock.java`): `crafter_lattice` has `FORMED` + six `link_*` states, light 3
  (`panelProps`), shape full cube unformed / `0..16 × 0..6 × 0..16` formed, no occlusion;
  `crafter_spire` has `FORMED`, shape `4..12 × 0..16 × 4..12` (column), light 0 unformed / 12
  formed (`FORMED ? 12 : 0`). `crafter_lattice` model has plate base, vent middle and trim/grid
  top; `crafter_spire` is a base trim 4..12, steel shaft 5..11 × 3..13, top trim 4..12 × 13..16
  and two crossed crystal boxes; formed lattice is a 6-pixel platform, formed spire extends
  downward 10 pixels under it. Formed parts and spires forward a click to the core. Cables connect
  to any lattice or spire of a formed multiblock; `Multiblock.coreForDeck/coreForPillar` find the
  core within reach; unform on core removal.
- **Window** (`GreatCrafterMenu` + `client/screen/GreatCrafterScreen.java`): 176×170, no item
  slots. Header shows tier colour/name, formed state ("Formed - works like Ns crafters" or
  "Not built yet" / "Blocked" and missing lattice/spire counts), a 5-row scrollable job list
  (`LIST_X=8, LIST_Y=46, LIST_W=160, ROW_H=18, 92 px stage`): result icon, name, `x<remaining>`,
  green/amber status dot; tooltips show name, `<remaining> left to craft`, "Waiting for
  ingredients"; empty text differs formed/idle vs build. Bottom glass bar shows
  `busySlots / fullCapacity`; scroll wheel moves the list; tooltip over header lists units,
  "One block that does the work of Ns Calculation Crafters.", and first missing position
  (`x, y, z` short string).
- **Animation** (`client/star/GreatCrafterRenderer.java`): formed core draws an energy ring
  (shockwave for 30 ticks after forming), four corner beams, central glow, orbiting result item
  and the first job's pattern items, plus up to 12 other job result items; unformed draws a
  preview. The port approximates this with a block renderer and a TESR: formed shape boxes,
  pulsing active textures, and orbiting result stack over the core while busy.
- **Energy**: Great/Huge raw cost `scale(200, tier) * (complete ? units : 1)`; power group
  `"crafters"`.

## 4. Crafting Monitor (`network/CraftingMonitorBlockEntity.java`)

- Already a network wall panel (`BlockMonitor` in the port). In 1.7.3 the block entity samples
  every 20 ticks (`SAMPLE = 20`) the active craft jobs on its network, up to 6 lines
  (`MAX_LINES = 6`) or the wall capacity; each line is
  `resultKey \t resultCount \t stepIndex+1 \t stepCount \t status \t done`, where `status` falls
  back to `"start"` when blank and `done = max(0, resultCount - outstanding(result))`.
  Lines are saved as NBT `"jobs"`; `slot` (0..9, 0 = automatic assignment shared among monitors),
  `display3d` and wall settings are saved too.
- Right-click opens the job report (`JobDetails.openMonitor`) listing every active job as
  `"%sx %s - step %s of %s, %s"` (`scc.craftmon.line`), titled `scc.gui.craftmon.title`, or
  `scc.craftmon.none` ("no jobs running"); sneak + right-click cycles the pinned job slot.
- Recipe: `crafting_monitor.json` shaped `IGI / GCG / IRI`, I = iron ingot ×4, G = glass pane ×3,
  R = redstone ×1, C = **calculation_crafter** ×1 → 1.
- The port currently keeps only a live stock summary in the report (`MonitorActions.report`) and
  uses the Crafting Terminal as the recipe centre. The port change: collect the running order jobs
  from the network's crafters, show them in the report and on the monitor face (up to 6 lines,
  sampled every 20 ticks, saved in NBT) and use the Calculation Crafter in the recipe.

## 5. Recipes

Crafting table (`x/data/scc/recipe/`):
- `calculation_crafter`: `IRI / RTR / IRI`, I = iron ingot ×4, R = redstone ×4,
  T = crafting table ×1 → 1.
- `crafter_lattice`: `QIQ / ICI / QIQ`, Q = quartz ×4, I = iron ingot ×4,
  C = calculation_crafter (Basic) ×1 → 1.
- `crafter_spire`: ` A / L / B `, A = amethyst shard, L = lightning rod, B = iron block → 2.
  (1.7.10 has no amethyst or lightning rod; the port's established substitution is
  `gemAmethyst` → quartz and `ingotCopper` → gold ingot, as in `ForgeRecipes`.)
- `crafting_monitor`: `IGI / GCG / IRI`, I = iron ingot ×4, G = glass pane ×3, R = redstone,
  C = calculation_crafter → 1.
- All starlight recipes above (30 crafting-table recipes: 15 base shapes + 15 dyeing; the five
  stonecutting files have no 1.7.10 equivalent).

Star Forge (`x/data/scc/recipe/forging/`, type `scc:star_forging`, result ×1, input ×1, event
normal unless noted):
- `calculation_crafter_<tier>` (5): input previous crafter (Basic → red_dwarf), matter 2 of the
  tier (red ember/sun core/blue plasma/neutronium; singular 4 dark matter), energy 20k / 80k /
  320k / 1.28M / 5.12M, events normal/normal/normal/supernova/collapse.
- `big_calculation_crafter` (6): base from `calculation_crafter` + 8 sun core, 100k, yellow
  normal; `_red_dwarf` from `big_calculation_crafter` + 18 red ember, 180k; `_yellow_star` from
  `_red_dwarf` + 18 sun core, 720k; `_blue_giant` from `_yellow_star` + 18 blue plasma, 2.88M;
  `_neutron_star` from `_blue_giant` + 18 neutronium, 11.52M; `_singularity` from `_neutron_star`
  + 36 dark matter, 46.08M; all normal.
- `huge_calculation_crafter` (6): base from `big_calculation_crafter` + 8 blue plasma, 400k, blue
  normal; `_red_dwarf` from `huge_calculation_crafter` + 50 red ember, 500k; `_yellow_star` from
  `_red_dwarf` + 50 sun core, 2M; `_blue_giant` from `_yellow_star` + 50 blue plasma, 8M;
  `_neutron_star` from `_blue_giant` + 50 neutronium, 32M; `_singularity` from `_neutron_star`
  + 64 dark matter, 128M; all normal.

## 6. What 1.7.10 lacks

- No JSON block states/models, no `BlockState` properties, no `TransparentBlock`, no `SlabBlock`
  class: 1.7.10 uses block metadata (`ACTIVE=1`, `FORMED=2`, slab half 0/8, double handled by
  `BlockSlab` neighbours), `Material.glass` + `isOpaqueCube/renderAsNormalBlock/getRenderBlockPass`
  for glass, `BlockSlab`/`BlockHalfSlab`, `IIcon`/`registerBlockIcons`, and ISBRHs/TESRs for the
  models and animations. Textures keep the original `.mcmeta` animation files (16 frames,
  frametime 5, interpolate) and are registered on every resource reload.
- `SoundType.POLISHED_DEEPSLATE` does not exist; the nearest 1.7.10 step sound for the path is
  `Block.soundTypeStone` (closest walking/collision sound). Glass and lamp use
  `Block.soundTypeGlass`.
- No block/item tags (`scc:starlight_*`, `c:glass_blocks/colorless`): the port uses explicit
  items and Ore Dictionary (`blockGlassColorless`/`blockGlass`) for clear glass, and shaped
  recipes over the five family members for dyeing (same ingredients, no tag).
- No stonecutter block: the five `starlight_path_*_stonecutting.json` recipes are not registered
  (crafting `3 lamps -> 6 paths` remains).
- No `minecraft:amethyst_shard`, `minecraft:lightning_rod`, `netherite`, `dragon_breath`,
  `echo_shard`, `honey_bottle`, `spyglass`, `scaffolding`, `nautilus_shell`, etc.; the port uses
  the documented substitutes (`gemAmethyst`/quartz, `ingotCopper`/gold ingot for the lightning
  rod, etc.).
- No NeoForge capability system, `BlockEntityTicker`, `MenuType`/`AbstractContainerMenu`: 1.7.10
  uses `TileEntity.updateEntity`, `Container`/`GuiContainer` and `IGuiHandler`; the port's GUI
  ids are namespaced per mod (`scc_crafters` gets its own id, never reusing `SccPort` or
  `TerminalGuiHandler` numbers).
- No `SccServerConfig.instantCrafts` setting in the port's config; Singularity instant crafts use
  the original default 256. No Job Accelerator block in this branch (`jobSpeed = 1`).
- The original wires crafter jobs to terminal `CraftJob` queues; the 1.7.10 port's order package
  executes orders atomically without crafters. The port keeps that fallback, routes orders that
  happen while a crafter is available through the crafter's job slots (capacity = parallel jobs,
  speed = ticks per craft, plan applied atomically when the job finishes, so no item is ever held
  outside storage), and persists jobs in the tile entity NBT.

## 7. Port implementation notes (task 37)

- **Packages and entry points**: `deco` (modid `scc_deco`) owns the 15 starlight blocks
  (plus the five hidden 1.7.10 double-slab blocks), their 30 shaped recipes and Ore Dictionary
  family entries. `crafter` (modid `scc_crafters`) owns the 6 calculation, 6 Big, 6 Huge
  crafters, `crafter_lattice`, `crafter_spire`, their tile entities and recipes. Separate
  `@Mod`s keep the reserved `SccPort.java` and shared language files untouched.
- **Jobs**: `CrafterJob` stores the order plan's net item/fluid deltas and step counters in the
  tile's NBT. Starting a job consumes nothing; when its last craft finishes, `CraftExecutor`
  applies the whole plan atomically against the live network. Short stock or full output leaves
  the job in `missing` / `storagefull` and retries every 20 ticks; items are rolled back (or
  dropped at the block if storage refuses the rollback) and never held half-used in the block.
  Capacity is `max(1, tier.parallelJobs)`; a Great Crafter multiplies it by 9 (Big) or 25 (Huge)
  only while the multiblock survey is complete. Speed is `tier.ticksPerOperation`; Singularity
  adds up to 256 instant crafts per tick through `horizonCrafts`.
- **Multiblock**: `Multiblock.survey` checks the ring of radius 1/2 at the core's Y and four
  corner columns of height 1/2. It returns null when a footprint chunk is unloaded, marks
  overlapping cores blocked, and `applyFormed` writes the `FORMED` metadata bit on every part.
  Formed lattice/spire blocks are network nodes; breaking the core or a part clears the bit.
- **Orders**: `OrderServer` routes a possible plan to a free working crafter through
  `CrafterOrderRouting`; jobs are listed on the terminal monitor from `CrafterNetwork`. With no
  working crafter (or only unformed multiblocks) the existing direct order execution path is
  used unchanged; when all working crafters are full the order returns busy.
- **Power**: cores cost `200 * scale(tier)` hundredths of FE/t (`200/300/400/600/800/1200`) in
  the `crafters` group, multiplied by 9/25 only while formed. Crafters tick jobs only while the
  controller is online (or `ControllerConfig.power()` is off, which disables the whole bill).
- **Crafting Monitor**: `TileEntityMonitor` samples running crafter jobs every 20 ticks, keeps
  up to six text lines in NBT (`JobLines`) and description packets, and `MonitorTextRenderer`
  draws them on the screen face. Right-clicking a Crafting Monitor reports stock plus every
  job line (`scc.craftmon.line` / `scc.craftmon.none`). Its recipe centre is the Basic
  Calculation Crafter (`TerminalMod` depends on `scc_crafters`).
- **Star Forge**: `ForgeRecipes` appends 17 crafter rows (5 calculation upgrades, 6 Big and 6
  Huge) with the original matter counts, energies, tiers and events; the existing 34 rows are
  unchanged.
- **1.7.10 differences found while implementing**: `Block.setResistance` multiplies by 3 and
  `getExplosionResistance` divides by 5, so starlight values use `setResistance(1.0f / 0.6667f /
  10.0f)` to display the original 0.6 / 0.4 / 6.0 explosion resistance; 1.7.10 white dye is
  metadata 15 (the 1.7.3 JSON value 19 would not match any 1.7.10 dye); rendered models are
  ISBRH boxes because 1.7.10 has no blockstate JSON models.
