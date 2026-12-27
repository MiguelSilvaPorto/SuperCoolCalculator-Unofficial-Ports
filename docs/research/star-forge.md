# Super Cool Calculator 1.7.3 — Star Forge, Star Anvil and star materials

Study for the 1.7.10 port, based only on the 1.7.3 sources, data and assets (MIT,
XxRonaldxX). Paths below are relative to `fonte-1.7.3/de/scc/calculator/`; data files are
`x/data/scc/recipe/...` and `x/assets/scc/...`. Line numbers refer to the supplied 1.7.3 Java
files. `GUESS` marks something inferred from surrounding code. No code was changed by this study.

## 1. Star Forge

### Blocks and shapes

| Block | Id | Properties | Shape | Source |
|---|---|---|---|---|
| Star Forge | `scc:star_forge` | hardness 2, resistance 6, metal, no occlusion; light 15 charging, else 8 | 0..16 × 0..4 × 0..16 plus 1..15 × 4..11 × 1..15; formed 0..16 × 0..9 × 0..16 | `star/StarForgeBlock.java:32-38`, `network/SccRegistry.java:339-344,893` |
| Star Forge Frame | `scc:star_forge_frame` | same device properties | full cube; formed platform 0..16 × 0..5 × 0..16 (no occlusion) | `star/StarForgeFrameBlock.java:30,109-115`, `network/SccRegistry.java:894` |
| Focus Pylon | `scc:focus_pylon` | same, no occlusion, light 5 | union: 2..14 × 0..3 × 2..14, 4..12 × 3..5 × 4..12, 5..11 × 5..13.5 × 5..11, 6..10 × 13.5..16 × 6..10 | `star/FocusPylonBlock.java:21-24,39-41`, `network/SccRegistry.java:895` |

The block item model/state hides formed frames and pylons; the Star Forge renderer draws the 3×3
base, four unfolding arms (one per pylon corner), two rings and the focus at
`(0.5, 1.75, 0.5)` (`client/star/StarForgeRenderer.java:47-51,370-420`).

### Multiblock

- Core at the centre; the eight horizontal neighbours at the same Y must be Star Forge Frames.
- The four diagonal corners at Y+1 are checked for Focus Pylons. They are recorded as a 4-bit mask
  with corners `[(-1,-1),(1,-1),(1,1),(-1,1)]`; at least one pylon is required to run a recipe
  (`status = "nopylon"`). Each pylon adds charge speed.
- The block directly above the core must have an **empty collision shape**; otherwise
  `status = "blocked"`.
- The survey runs every 10 ticks (`timer = 10`); when formed changes or the pylon mask changes,
  `applyFormed` writes the `FORMED` state on the core, frames and matched pylons and syncs the
  block entity. Becoming formed plays `FORGE_CHARGE` + `FORGE_COMPLETE` and burst kind 1.
  (`star/StarForgeBlockEntity.java:42-44,322-405,421-430`)
- Any formed frame, formed pylon or the core opens the Star Forge window; the core can be clicked
  even when incomplete. Cables connect to any frame of a formed forge or under the core via
  `NetworkProxy.members`/`StarForgeFrameBlock.links` (`star/StarForgeBlock.java:86-109`,
  `star/StarForgeFrameBlock.java:75-127`, `network/NetworkProxy.java:28-131`).
- When the core is removed, `unform` clears the formed state on all 8 frames and 4 pylon positions;
  the core drops its 3 inventory slots and 2 upgrade slots at the block centre
  (`star/StarForgeBlock.java:111-126`, `star/StarForgeBlockEntity.java:407-420`). Removing a frame
  or pylon is noticed by the next survey and unforms the rest.

### Inventory, upgrades and automation

- Slots 0/1/2 = work (input), matter, output (extract only). Slot 0 accepts items matching a
  recipe `input` (`slotFor == 0`); slot 1 accepts star matter or any recipe `matter`
  (`acceptsMatter`). `slotFor` routes an item that is both: same as existing slot 0 → 0, same as
  slot 1 → 1, else pair with the existing stack using the recipe table; ambiguous falls back to
  slot 0 if empty else slot 1. (`star/StarForgeBlockEntity.java:45-94,264-320`,
  `star/StarForgeMenu.java:28-43`, `star/StarForgingRecipe.java:77-79`)
- Automation (`automation()` / `SccCapabilities`): exposes 3 slots; insert only into slots 0/1
  according to `slotFor`, extract only from slot 2; upgrades are not exposed
  (`star/StarForgeBlockEntity.java:65-94`, `network/SccCapabilities.java:50`).
  Hoppers/pipes see the same rule in 1.7.10.
- Two upgrade slots, max 4 each: slot 3 `forge_overclock`, slot 4 `forge_regulator`
  (`star/StarForgeBlockEntity.java:95-111`). Effect on any reaction:
  `energyPercent = max(50, 100 + 12*overclock - 7*regulator)`,
  `chargePercent = 100 + 50*overclock`, `durationPercent = max(28, 100 - 18*overclock)`
  (`star/StarForgeBlockEntity.java:155-173`).

### Running a reaction (energy, time, abort)

- Constants: `GATHER_TICKS = 6`, `CHARGE_PER_PYLON = 250000`, `MAX_SETS = 64`
  (`star/StarForgeBlockEntity.java:42-44`).
- Idle scan: if work slot empty → status `idle`. Otherwise after the gather timer it checks, in
  order: formed (`incomplete`), pylon mask non-zero (`nopylon`), clear above (`blocked`), matching
  recipe for (work, matter) (`nomatter`), `sets >= 1` where
  `sets = min(64, outputRoom, work.count/input.count, matter.count/matter.count)`
  (`full` if output room is 0, else `nomatter`); then `begin`.
  (`star/StarForgeBlockEntity.java:462-500`, `star/StarForgingRecipe.java:67-86`)
- `outputRoom`: result stack count `r`; empty output → `result.maxStackSize / r`; different
  item/NBT → 0; same → `(output.maxStackSize - output.count) / r`
  (`star/StarForgeBlockEntity.java:491-500`).
- On begin: `recipe.energy` times `forgeEnergy%` (server setting, default 100) then times `sets`
  then `energyPercent%`; `energyNeeded = 0` when server `power=false`
  (`star/StarForgeBlockEntity.java:502-517`, `SccServerConfig.java:26,82,624-630`).
- Duration: base `NORMAL` 40 ticks (24 if the previous finish was `< 200` ticks ago);
  `SUPERNOVA`/`COLLAPSE` 72 (44 if quick); final `max(8, base * durationPercent / 100)`
  (`star/StarForgeBlockEntity.java:513,523-528`).
- Each charge tick, while recipe still matches with at least `sets`, formed and pylon present:
  draws up to `min(remaining, 250000 * pylonCount * chargePercent/100)` FE from the network
  (power group `"forge"`); with `power=false`, energy fills immediately. If nothing is drawn:
  status `nonetwork` when the network has no controller and no energy capacity, otherwise
  `nopower`. If recipe/input/form breaks, `abort` returns to IDLE and clears run state.
  (`star/StarForgeBlockEntity.java:530-589,658-667`, `network/SccPowerGrid.java:212-214`)
- Time is `gameTime - startTick`; if negative or `> duration + 1200` the start is reset and elapsed
  becomes 0. Finish requires both `energyHave >= energyNeeded` and elapsed `>= duration`.
  (`star/StarForgeBlockEntity.java:550-585`)
- Progress permille is `energyHave*1000/energyNeeded` (or `elapsed*1000/duration` when energy
  needed is 0); a sync happens when `permille / 50` changes (`StarForgeBlockEntity.java:574-582`).
- Sounds/events: begin `FORGE_LASER` + `FORGE_CHARGE`; `SUPERNOVA` plays `FORGE_SUPERNOVA` 14 ticks
  before the end; `COLLAPSE` plays `FORGE_COLLAPSE` 32 ticks before the end; finish (normal) plays
  `FORGE_COMPLETE` (`StarForgeBlockEntity.java:518-520,557-571,609-611`).
- Finish: `result.count * sets` into slot 2 if empty or same item/NBT and fits; consumes
  `input.count * sets` and `matter.count * sets`; copies `CUSTOM_NAME` and `BLOCK_ENTITY_DATA`
  from work to result; records `doneTick`/`doneEvent`/`doneTier`; burst kind 2 normal, 3
  supernova, 4 collapse; advances `star_forge`, plus `supernova`/`singularity`; resets to IDLE.
  (`star/StarForgeBlockEntity.java:591-656`, `star/StarForgingRecipe.java:81-93`)
- NBT keys saved: `Inventory`, `Upgrades`, `Phase` (`IDLE`/`CHARGE`), `Start`, `Duration`, `Need`,
  `Have`, `Sets`, `Recipe` (recipe id), `Event`, `Tier`, `Done`, `DoneEvent`, `DoneTier`, `Pylons`,
  `Formed`, `FormedAt`, `Status`, `Permille` (`StarForgeBlockEntity.java:760-816`).
- Client rendering: `StarForgeRenderer.render` reads `phase`, `startTick`, `duration`,
  `chargePermille`, `tier`/`doneTier`, `pylons`, `formed`, `event`, `doneTick`; beams run from each
  pylon to the focus `(0.5, 1.75, 0.5)`, with rings and collapse/supernova shockwave
  (`client/star/StarForgeRenderer.java:56-83,124-250,333-420`). Client particles are spawned in
  `ForgeClient.tick` (`client/star/ForgeClient.java:18-63`). Burst kinds are sent within 64 blocks
  (`star/StarBurstPayload.java:18-92`).

## 2. Star Anvil

- Block `scc:star_anvil`: horizontal facing (`FACING`, default north; placement uses horizontal
  direction clockwise), hardness 5, resistance 1200, anvil sound, light 4. Shape is a union of
  boxes on the facing axis: base 2..14 × 0..4 × 2..14, collar, neck, head and two horn boxes
  (`gear/StarAnvilBlock.java:28-59`, `gear/StellarGear.java:777-786`).
- Window (`StarAnvilMenu` + `StarAnvilScreen`): 236×240. Slots: tool at (19,30) max stack 1 and
  `StellarGear.isGear`; addon/core at (19,74) (`isAddon` = Star Core, elytra or Omni Mining
  upgrade, port also accepts modules for install); player inventory at (38,158), hotbar (38,216).
  Buttons send action 100 (upgrade/install) and 101 (resonance). (`gear/StarAnvilMenu.java:32-79`,
  `client/gear/StarAnvilScreen.java:27-41,48-61,106-137`)
- `canUpgrade`: wings (tier-5 Exo chest without wings + elytra), omni (Stellar Drill without omni +
  Omni Mining upgrade), or `StellarGear.isGear` + matching Star Core of `tier+1` (tier < 5).
  `canInstallWings`/`canInstallOmni` are checked first. Action 100 consumes one addon and modifies
  the gear in place (set tier, mode bits, or omni). Enchantments, name, custom NBT, energy and
  modules are not reset; `setTier` clamps energy to the new capacity. (`gear/StarAnvilMenu.java:93-119,197-257`,
  `gear/StellarGear.java:224-232`)
- Other action ids 0..47 are applied by `StellarGear.apply` (effect switches and mode buttons from
  `GearPanel`); resonance is action 101. (`gear/StarAnvilMenu.java:258-265`, `client/gear/GearPanel.java:43-145`)
- Resonance: `canResonate` requires a `StellarBladeItem`; default cap `chrononResonanceMax = 50`
  (0 disables, negative = unlimited). Cost of the next point = `resonance + 1` Chronon; paid from
  the player's inventory (original also tries a linked network). Adds 1 resonance, which adds
  `+1.0` attack damage (`RESONANCE_DAMAGE`). Sounds `BELL_RESONATE` +
  `AMETHYST_BLOCK_RESONATE`, reverse-portal particles. (`gear/StarAnvilMenu.java:122-195`,
  `gear/StellarGear.java:41,518-531`, `SccServerConfig.java:56,476-482`)
- Rox/close/item safety: original inputs are a local 2-slot `SimpleContainer`; quick move moves
  tool→slot 0, addon→slot 1, both back to player inventory; closing (`removed`) clears the two
  slots by dropping them at the block; `stillValid` requires the block still at the position
  (`gear/StarAnvilMenu.java:269-317`). The port uses a small tile entity/container with the same
  slot rules so items survive closing/block break without loss or duplication.
- Feedback: upgrade/install plays smithing-table + beacon select; tier 5 uses reverse-portal
  particles instead of end rod; wings uses armor-equip elytra; omni uses beacon power select.
  Wings set mode bits 128|256; omni sets bit 2048. (`gear/StarAnvilMenu.java:197-256`)
- Star Core tooltip lists the previous tier → tier and every effect of that tier
  (`gear/StarCoreItem.java:29-46`); Singularity cores are foil (`:25-27`).

## 3. Blocks and materials (registrations, stack sizes, rarities)

Source: `network/SccRegistry.java:339-367,893-958`, `gear/StellarGear.java:135-137,723-744`.

| Id | Kind | Stack | Rarity / notes |
|---|---|---:|---|
| `star_forge`, `star_forge_frame`, `focus_pylon` | block | 64 | metal; core light 8/15, pylon light 5 |
| `star_anvil` | block | 64 | light 4, strength 5/1200, anvil sound |
| `red_dwarf_ember`, `sun_core`, `blue_plasma` | item | 64 | uncommon; fire? no (plain Item) |
| `neutronium` | item | 64 | rare |
| `dark_matter` | item | 64 | epic |
| `chronon` | item | 64 | epic |
| `protostar_shell`, `red_dwarf_seed`, `yellow_star_seed`, `blue_giant_seed` | item | 16 | shell/common; red & yellow uncommon; blue rare |
| `solar_prism`, `plasma_prism` | item | 64 | uncommon |
| `pulsar_prism` | item | 64 | rare |
| `horizon_prism` | item | 64 | epic |
| `stellar_steel_ingot` | item | 64 | uncommon, fire resistant |
| `star_core_<tier>` (red/yellow/blue/neutron/singularity) | item | 16 | uncommon, uncommon, uncommon, rare, epic; fire resistant; singularities foil |
| `forge_overclock`, `forge_regulator` | item | 64 | plain |

Star matter item rarities: Singularity → epic, Neutron Star → rare, others → uncommon
(`SccRegistry.java:351-361`). Prism rarities are passed at registration (`:363-367,927-931`).
Icons for animated items carry `.mcmeta` (`blue_plasma`, `dark_matter`, `neutronium`,
`red_dwarf_ember`, `sun_core`, `solar_prism`, `plasma_prism`, `pulsar_prism`, `horizon_prism`,
`chronon`); `star_anvil_core_lit.png` is an animated 16×128 strip.

## 4. All recipes

### 4.1 Crafting table (relevant to this branch)

| Id | Pattern / shapeless | Result | Source |
|---|---|---|---|
| `star_forge` | `OSO / DBD / OCO`: O=obsidian, S=`c:nether_stars` (nether star), D=diamond, B=blast furnace, C=cable | 1 | `x/data/scc/recipe/star_forge.json` |
| `star_forge_frame` | `ISI / S S / ISI`: I=iron ingot, S=smooth stone | 4 | `star_forge_frame.json` |
| `focus_pylon` | ` A / GRG / I `: A=amethyst shard, G=glass, R=lightning rod, I=iron block | 1 | `focus_pylon.json` |
| `star_anvil` | `SSS / A / OOO`: S=stellar steel ingot, A=anvil, O=obsidian | 1 | `star_anvil.json` |
| `protostar_shell` | `GIG / ARA / GIG`: G=glass, I=gold ingot, A=amethyst shard, R=redstone block | 1 | `protostar_shell.json` |
| `forge_overclock` | `SRS / RPR / SRS`: S=sun core, R=redstone, P=focus pylon | 1 | `forge_overclock.json` |
| `forge_regulator` | `BQB / QPQ / BQB`: B=blue plasma, Q=quartz, P=focus pylon | 1 | `forge_regulator.json` |
| `red_dwarf_ember_from_star_shards` | shapeless 9 × star shard | 1 red dwarf ember | `red_dwarf_ember_from_star_shards.json` |
| `solar_prism` | shapeless 4 × sun core + 3 × blaze powder + 1 × blaze rod | 1 | `solar_prism.json` |
| `plasma_prism` | shapeless 8 × blue plasma + 1 × dragon's breath | 1 | `plasma_prism.json` |
| `pulsar_prism` | shapeless 8 × neutronium + 1 × echo shard | 1 | `pulsar_prism.json` |
| `horizon_prism` | shapeless 8 × dark matter + 1 × chronon | 1 | `horizon_prism.json` |
| `stellar_drill` | shapeless netherite pickaxe + axe + shovel + 2 stellar steel | 1 | `stellar_drill.json` |
| `stellar_blade` | shapeless netherite sword + 2 stellar steel | 1 | `stellar_blade.json` |
| `stellar_bow` | shapeless bow + netherite ingot + 2 stellar steel | 1 | `stellar_bow.json` |
| `stellar_exo_*` (4) | shapeless matching netherite armour piece + 2 stellar steel | 1 | `stellar_exo_*.json` |
| `star_shield` | `GSG / GHG / S`: 4 gold ingot, 2 stellar steel, shield | 1 | `star_shield.json` |
| `omni_mining_upgrade` | `XSX / NCN / XSX`: X=netherite ingot, S=stellar steel, N=neutronium, C=star core (neutron) | 1 | `omni_mining_upgrade/netherite.json` |
| `lens_basic` | `AGA / GIG / AGA`: amethyst, glass, gold ingot | 1 | `lens_basic.json` |

(The prism recipes use the internal tags `scc:lens_prism/<prism>/<part>`; those only map to the
ingredients shown in the source JSONs.)

### 4.2 Star Forge recipes (type `scc:star_forging`)

Every row consumes 1 input item and the listed matter count per set (up to 64 sets per reaction).
`E` is the base energy before `forgeEnergy%`/`energyPercent%`; `tier` is descriptive only and is
never compared as a gate (`StarForgeBlockEntity.begin` copies it for sound pitch, `:504-519`).
All 115 JSON files live in `x/data/scc/recipe/forging/`; 15 of them are conditional on
Mekanism/Ars Nouveau/Industrial Foregoing Souls and are not in the unconditional table below
(they are the 5 tier steps each of `chemical_storage`, `source_storage`, `soul_storage`, same
pattern as `fluid_storage`).

Core chains (also listed in `star-system.md` §1.5): `lens_red_dwarf` (lens_basic + 2 red dwarf
ember, 20k, red, normal), `lens_yellow_star` (lens_red_dwarf + solar prism, 80k, yellow),
`lens_blue_giant` (lens_yellow_star + plasma prism, 320k, blue), `lens_neutron_star`
(lens_blue_giant + 2 pulsar prism, 1.28M, neutron, supernova), `lens_singularity`
(lens_neutron_star + 4 horizon prism, 5.12M, singularity, collapse); `protostar_shell` +
4 red dwarf ember → `red_dwarf_seed` (20k, red); `red_dwarf_seed` + 4 sun core →
`yellow_star_seed` (80k, yellow); `yellow_star_seed` + 4 blue plasma → `blue_giant_seed`
(320k, blue).

Step stones (input redstone block), star cores (input 2 stellar steel), stellar steel (input
netherite ingot), modules and structural upgrades follow these exact families:

| Family (files) | Input (per set) | Matter (per set) by tier | E by tier | Event by tier |
|---|---|---|---|---|
| `upgrade_*_to_*` (5) | redstone block ×1 | red 2 ember / yellow 2 sun / blue 2 plasma / neutron 2 neutronium / singular 4 dark matter | 20k / 80k / 320k / 1.28M / 5.12M | normal / normal / normal / supernova / collapse |
| `star_core_<tier>` (5) | stellar steel ×2 | 4 of red ember / sun / plasma / neutronium / dark matter | 80k / 240k / 640k / 1.6M / 4M | normal / normal / normal / supernova / collapse |
| `stellar_steel_ingot` (1) | netherite ingot ×1 | red dwarf ember ×4 | 120k | normal |
| `big_sky_harvester`, `huge_sky_harvester` | sky harvester / big sky harvester ×1 | 8 red dwarf ember / 8 blue plasma | 60k / 400k | normal |
| `big_stellar_cradle`, `huge_stellar_cradle` | stellar cradle / big stellar cradle ×1 | 8 neutronium / 4 dark matter | 2M / 8M | normal |
| 5-tier machine/storage families: `calculation_crafter`, `breaking_calculator`, `processing_calculator`, `transfer_calculator`, `stellar_distributor`, `item_storage`, `fluid_storage`, `energy_storage` (40 rows); `star_quarry` (5 rows) | previous tier block ×1 | red 2 / yellow 2 / blue 2 / neutron 2 / singular 4 (star_quarry: 2/3/4/4/6) | 20k / 80k / 320k / 1.28M / 5.12M | normal / normal / normal / supernova / collapse |
| `big_calculation_crafter` (6) | calculation crafter ×1 | 8 sun core | 100k | yellow normal |
| `big_calculation_crafter_<tier>` (5) | previous big crafter ×1 | 18 red ember / 18 sun / 18 plasma / 18 neutronium / 36 dark matter | 180k / 720k / 2.88M / 11.52M / 46.08M | red..singular normal |
| `huge_calculation_crafter` (6) | big crafter ×1 | 8 blue plasma | 400k | blue normal |
| `huge_calculation_crafter_<tier>` (5) | previous huge crafter ×1 | 50 red / 50 yellow / 50 blue / 50 neutron / 64 dark | 500k / 2M / 8M / 32M / 128M | red..singular normal |
| `stellar_module_*` (20) | see module table below | 2 of tier matter | 40k red / 120k yellow / 400k blue | normal |

The 20 module rows (input item → result, all ×1, matter ×2): `armor_breaker`: netherite scrap +
blue plasma, 400k blue; `clarity`: golden carrot + sun core, 120k yellow; `critical`: blaze powder
+ sun core, 120k yellow; `detox`: honey bottle + red dwarf ember, 40k red; `efficiency`: redstone
+ red dwarf ember, 40k red; `fortune`: lapis block + blue plasma, 400k blue; `jump`: rabbit foot
+ red dwarf ember, 40k red; `light`: glowstone dust + red dwarf ember, 40k red; `looting`:
emerald + sun core, 120k yellow; `power`: arrow + red dwarf ember, 40k red; `quick_draw`: string
+ sun core, 120k yellow; `regeneration`: ghast tear + sun core, 120k yellow; `sharpness`:
quartz + red dwarf ember, 40k red; `speed`: sugar + red dwarf ember, 40k red; `star_sight`:
spyglass + blue plasma, 400k blue; `step_assist`: scaffolding + red dwarf ember, 40k red;
`trash_filter`: hopper + red dwarf ember, 40k red; `vitality`: golden apple + red dwarf ember,
40k red; `water_breathing`: nautilus shell + red dwarf ember, 40k red; `water_walk`: lily pad
+ sun core, 120k yellow. All events `normal`. (`x/data/scc/recipe/forging/stellar_module_*.json`)

Conditional 15 rows: `chemical_storage_*`, `source_storage_*`, `soul_storage_*` (5 tiers each,
same input/matter/E/event pattern as `fluid_storage`: red 2 ember 20k normal, yellow 2 sun 80k
normal, blue 2 plasma 320k normal, neutron 2 neutronium 1.28M supernova, singular 4 dark matter
5.12M collapse; files carry `neoforge:conditions`). All other 100 files are covered by the
families above; the source files are the authority for each id.

### 4.3 What 1.7.10 lacks — one substitution table

The user decides replacements later. Until then the port uses the closest available ingredient
(never silently dropping a cost) and marks it here and in the code. `ore` means an OreDictionary
lookup first when a pack provides it.

| Original ingredient | Used by | 1.7.10/GTNH status | Suggestion / current stand-in |
|---|---|---|---|
| `minecraft:netherite_ingot` | stellar steel, bow, omni mining | No in vanilla 1.7.10; GTNH Et Futurum/GT5U has it | OreDictionary `ingotNetherite`; fallback diamond |
| `minecraft:netherite_pickaxe/axe/shovel/sword` | base gear crafting | No; GTNH Et Futurum items | Resolve `etfuturum:netherite_*` / `minecraft:netherite_*`; fallback matching diamond tool |
| `minecraft:netherite_helmet/chestplate/leggings/boots` | Exo base crafting | No; GTNH Et Futurum items | Resolve Et Futurum id; fallback matching diamond armour |
| `minecraft:netherite_scrap` | module armor_breaker | No; GTNH Et Futurum has scrapDebris | Resolve Et Futurum item / ore `scrapDebris`; fallback quartz |
| `minecraft:smooth_stone` | star_forge_frame | No (1.8+) | OreDictionary `stone` (Forge `Blocks.stone`) |
| `minecraft:blast_furnace` | star_forge | No (1.14+) | Resolve registry id if a pack adds it; fallback vanilla furnace |
| `minecraft:amethyst_shard` | focus_pylon, protostar_shell | No; GTNH Et Futurum has it | OreDictionary `gemAmethyst`; fallback quartz |
| `minecraft:lightning_rod` | focus_pylon | No; Et Futurum disabled in GTNH | Proposal: 3 `ingotCopper`; one recipe slot can only take one item, so use ore `ingotCopper` (fallback gold ingot) and list as deviation |
| `minecraft:dragon_breath` | plasma_prism | No in vanilla; GTNH Et Futurum | Resolve Et Futurum/minecraft id; fallback ghast tear |
| `minecraft:echo_shard` | pulsar_prism | No 1.7.10/GTNH item found | User decides (wither star / end-game drop); current fallback nether star |
| `minecraft:elytra` | Star Anvil wings addon | No (1.9+) | Resolve if pack adds it; fallback feather (closest wing item) |
| `minecraft:shield` | star_shield | No 1.7.10/GTNH item found | Shield item is not built in this port yet; recipe not registered |
| `minecraft:nautilus_shell` | module water_breathing | No (1.13+) | Fallback fish |
| `minecraft:honey_bottle` | module detox | No (1.15+) | Forestry honey drop, else milk bucket (sugar is the Speed Module) |
| `minecraft:rabbit_foot` | module jump | No (1.8+) | Fallback slime ball |
| `minecraft:spyglass` | module star_sight | No (1.17+) | Fallback compass |
| `minecraft:scaffolding` | module step_assist | No (1.14+) | Fallback ladder block |
| `scc:*` blocks/items not in this branch (lenses, harvesters, cradles, crafters, calculators, storages, sky items) | most Star Forge tier/family recipes | Other port tasks/future work | Table keeps the full recipe data; recipes whose result item is absent are not registered until that item exists |

## 5. Port boundary and differences

- Implemented in package `forge`: all listed materials and textures/texts, Star Anvil block/window
  and its rules (tier, cores, wings, omni, modules install/remove, resonance), Star Forge core,
  frames, pylons, multiblock, energy, recipes for every result whose item exists in this branch
  (stellar steel, step stones, seeds, star cores, all 20 modules), 3 crafting utilities and base
  gear recipes with the substitutions above, progress NBT, hopper/pipe access.
- 1.7.10 mappings: 1 RF = 1 FE; network energy is drawn from Controller buffers (the port has no
  RF storage connector yet); paid "using the linked network" for resonance is inventory-only
  (no GearLink in port yet); elytra/lightning-rod/echo-shard/amethyst/etc. use the table above;
  animation is a cheap ISBRH/particle/sound approximation (original uses shaders and meshes).
- No game/server was started for this study or the port; tests cover the rules.
