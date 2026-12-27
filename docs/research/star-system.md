# Super Cool Calculator 1.7.3 — star system and sky

This document describes the star system and the sky of Super Cool Calculator 1.7.3 from the supplied
material only. It is meant as a porting reference for Minecraft 1.7.10. No code was changed in this task.

## Sources and conventions

- Java paths are relative to `fonte-1.7.3/de/scc/calculator/` (for example `SkyObject.java` means
  `fonte-1.7.3/de/scc/calculator/star/SkyObject.java`; the package is shown in the text when it helps).
- Data paths are relative to the material root: `x/data/scc/...`, `x/assets/scc/...`, `estrelas/...`.
  Shorter names such as `scc_balance/...`, `forging/...` and `lens/...` are relative to `x/data/scc/`
  (for recipes, `x/data/scc/recipe/`).
- A source reference has the form `File, method` (or `File, field` / the data file itself).
  Commands and other server-side behaviour are cited by class and method.
- `GUESS` marks something I inferred and could not prove from the material. “Not in the material” marks
  a gap rather than a guess.
- The decompiled code is 1.7.3 for a modern NeoForge/Mojmap tree. Comments and some names were lost in
  decompilation; the bytecode in `estrelas/javap/` was not needed to resolve any method described here.
- The mod is MIT licensed (credit: XxRonaldxX). Textures, formulas and constants can be reused with
  attribution; the project's own rules are in `SCOPE.md` and `CONTRIBUTING.md`.

## 1. What the player does

The short loop is: a **Sky Harvester** with a **lens** pulls star matter out of five objects that move
through the sky; a **Star Forge** spends that matter to raise lenses, seeds, star cores and blocks one
tier; a **Stellar Cradle** burns seeds as real, temporary stars that make FE (and can end in a supernova,
pulsar and black hole); **meteors**, **conjunctions**, the **Star Chart**, the **Sky Sensor** and the
**Star Logbook** are the surrounding events and information tools. The relevant code is the `star`,
`client/star`, `cosmos`, `client/cosmos` and `data` packages plus the data files under `x/data/scc`.

### 1.1 The five sky objects: where the sky comes from

The sky has exactly five objects, defined by the enum `SkyObject`: `RED_DWARF`, `YELLOW_STAR`,
`BLUE_GIANT`, `NEUTRON_STAR`, `SINGULARITY` (`SkyObject.java`, enum constants and constructor).

Each object is a point on a fixed circle around a celestial pole that stands at 45° altitude. The code
builds the pole vector `(0, sin 45°, -cos 45°)` and a basis perpendicular to it, then:

- `turn = (dayTime + partialTick) / 24000`
- `orbitDegrees = phase + turn * (360 + drift)`
- `direction = normalize(pole * cos(polarDistance) + (east * cos(orbitDegrees) + side * sin(orbitDegrees)) * sin(polarDistance))`
- `altitude = degrees(asin(direction.y))`
- `heightFactor = 0.5 + sin(degrees(max(0, altitude)))`

(`SkyObject.java`, `turn`, `orbitDegrees`, `direction`, `altitude`, `heightFactor`).

All five circles keep their objects above the horizon all day: the altitude range is
`45° - polarDistance` to `45° + polarDistance`, and the highest point (the “peak”) is at
`45° + polarDistance` (`SkyObject.java`, `direction`, `daysUntilPeak`; values in the table below are
computed from those formulas). Objects drift relative to each other: the orbit takes
`360 / (360 + drift)` Minecraft days (about one day, between 0.923 and 1.026 days), and `daysUntilPeak`
returns the time until `orbitDegrees` reaches 90° (`SkyObject.java`, `orbitDegrees`, `daysUntilPeak`).

Two multipliers change yield:

- **Day bonus** is checked from `dayTime % 24000`: true when the remainder is `< 12300` or `> 23850`.
  `day_bonus` from the balance files is applied then. Only the Yellow Star has a non-1 value by default
  (1.5). (`SkyObject.java`, `bonus(long,int)`; `x/data/scc/scc_balance/sky_object/yellow_star.json`.)
- **Moon bonus** uses `moonPhase = ((dayTime / 24000) % 8 + 8) % 8`; phase `0` is full moon and phase `4`
  is new moon. The Neutron Star has `full_moon_bonus = 2.0`; the Singularity has
  `new_moon_bonus = 2.0`. (`SkyObject.java`, `moonPhase`, `bonus(long,int)`;
  `scc_balance/sky_object/neutron_star.json`, `singularity.json`.)

A third multiplier, **conjunction x2**, is described in section 1.9 (`Conjunctions.java`, `factor`).

The **Star Chart** is a crafted item (`star_chart`: amethyst shard + gold nugget + map) that opens
`StarChartScreen` on the client. The screen draws a map of the whole sky from below (centre = straight up,
rim = horizon, north at the top), lists the objects by current altitude with rising/falling arrows and
time to peak, shows the moon phase and countdowns, the next conjunction, and a 48-bar photon forecast
(500 ticks per bar = one Minecraft day) for a selectable lens (`StarChartScreen.java`, `sccRender`,
`drawObjects`, `drawConjunction`, `drawMoon`, `drawForecast`, `forecast`; `SkyMap.java`, `draw`,
`project`; `x/data/scc/recipe/star_chart.json`; text `scc.jei.star_chart` in `estrelas/textos-en.txt`).
The lens selector starts at the highest lens found in the player's inventory (`StarChartScreen.java`,
constructor). The **spyglass** overlay identifies the object under the crosshair (when scoped, first
person, in a sky world, with no fluid fog and visibility > 0.01); it plays a chime when the target changes
and shows name, what it gives, height, current harvest multiplier and time to peak; the target tolerance
is `max(1.5°, atan(size * 1.2 / 100))` (`SpyglassSky.java`, `target`, `render`, `lines`).

The **Star Logbook** (`book + glowstone dust + gold nugget`) records per-player milestones with the
in-game day, including lens, every matter tier, Star Forge, Cradle, supernova, pulsar, singularity,
Chronon, meteor, meteor shower, Sky Sensor, quarry and Stellar Gear (`StarLog.java`, `ALL`, `awardNear`,
`scan`; `StarLogbookItem.java`, `use`; `x/data/scc/recipe/star_logbook.json`; text
`scc.jei.star_logbook`). It records progress; it is not a currency or reward (`StarLog.java`,
`record`, `sync`).

### 1.2 Sky Harvester (single block) — the first collection

Crafting: shaped recipe `GDG / ICI / III` = glass, daylight detector, iron ingots and one SCC cable
(`x/data/scc/recipe/sky_harvester.json`).

Structure and operation:

- The core is one **Sky Harvester** block. To form it, the two blocks directly above it must be
  **Harvester Masts**; the formed shape includes the base and tower (`SkyHarvesterBlockEntity.java`,
  `formed`; `GreatHarvester.java`, `masts`). The lens floats at `y + 3.15` above the core
  (`SkyHarvesterBlockEntity.java`, `lensHeight`, `lensY`).
- The core has two kinds of slots: slot 0 accepts only a `LensItem` (stack limit 1), and slots 1..5
  accept only the matter belonging to each of the five `SkyObject`s (stack limit 64). Automation may
  insert only lenses and may extract only matter; it is a `NetworkBlockEntity`, so a cable connects it to
  the SCC network (`SkyHarvesterBlockEntity.java`, `inventory`, `automation`, `SLOT_LENS`,
  `SLOT_FIRST_OUTPUT`).
- The **lens** decides which objects are reached: `LensItem.reaches(object)` is
  `object.ordinal() < objects()`, and `objects()` is `min(5, lens.objects)` from the balance table.
  The enum order is Red Dwarf, Yellow Star, Blue Giant, Neutron Star, Singularity, so a lens always
  reaches a prefix of that order (`LensItem.java`, `objects`, `reaches`; `SkyObject.java`, enum order).
  Default lens values are in section 2.
- The block only works in a **sky world**: the dimension type must have skylight, no ceiling, and either
  the Overworld effects location or the `scc:sky_objects` dimension-type tag. The tag ships with Ad Astra
  planet/orbit dimension types, all optional (`SkyHarvesterBlockEntity.java`, `skyWorld`, `SKY_DIMENSIONS`;
  `x/data/scc/tags/dimension_type/sky_objects.json`).

Server state machine (`SkyHarvesterBlockEntity.java`, `tick`, `photonTick`):

1. Every 20 game ticks (`timer`), the harvester checks its status:
   - `incomplete` if not formed; `nolens` if there is no lens;
   - if the server allows “no sky” (`skyHarvesterNoSky`, default false) and either the dimension is
     not a sky world or the block cannot see the sky, it switches to `blind` and multiplies energy
     cost by `skyHarvesterNoSkyCost` (default 200%). Without that option: `nodim` for a non-sky world
     or `nosky` if `canSeeSky(skyCheck)` fails. `skyCheck` is `above(masts(size) + 1)`, i.e. 3 blocks
     above a single harvester;
   - `rain` if `isRainingAt(skyCheck)`;
   - `nopower` if power is enabled and the network is missing/offline; `shed` if the load-shedding
     power group `"harvesters"` is not powered;
   - otherwise `harvesting` (or `blind`).
2. If the status is harvestable, it computes the lens energy per tick
   `energyPerTickScaled = energyPerTick * harvestEnergy / 100` (0 when the server disables power),
   multiplies by the size factor (`1`, `3`, or `9`), and draws `cost * 20` FE per second from the
   network. If the network cannot pay, the status becomes `lowpower` and nothing progresses.
   (`LensItem.java`, `energyPerTickScaled`; `SkyHarvesterBlockEntity.java`, `tick`, `lensEnergy`,
   `energyFactor`; `SccServerConfig.java`, `power`, `harvestEnergy`.)
3. Matter progress is accumulated separately for every reached `SkyObject`:
   - `progress[i] += 20 * lens.speed * (harvestSpeed/100) * sizeMatterFactor * heightFactor(turn) * bonus(level) * conjunctionFactor(object, dayTime) / baseTicks(object)`
   - `speed` is the lens speed (1.0 for all except Singularity 3.5), `harvestSpeed` is a server
     percentage (default 100), `sizeMatterFactor` is 1, 4, 12 for single/Big/Huge (`matterFactor`;
     `GreatHarvester.java`, `matterFactor`), and `baseTicks` is `max(1, ticks_per_item)` from the
     balance file (defaults 400/600/900/1200/1800).
   - If the object is marked **pulsing** (Neutron Star by default), progress is only added on every
     other second (`gameTime/20 % 2 == 0`), doubled on those seconds, and a pulse sound is played;
     the average over two seconds equals the non-pulsing rate. (`SkyHarvesterBlockEntity.java`, `tick`;
     `SccBalance.java`, `SkyValues`.)
   - While `progress[i] >= 1`, one stack of `matterCount(object)` (default 1) is produced. It is first
     inserted into the SCC network; if the network has no room it goes into that object's output slot
     (1..5); if that is also full, progress stops at 1.0 and status becomes `full`
     (`SkyHarvesterBlockEntity.java`, `tick`, `deliver`, `matterFor`, `matterCount`).
   - Each produced piece plays `HARVESTER_COLLECT` at `skyCheck`, awards the Star Log milestone
     `matter_<tier>` to players within 32 blocks, and the first piece awards the `sky_harvester`
     advancement. (`SkyHarvesterBlockEntity.java`, `tick`; `StarLog.java`, `ALL`, `awardNear`;
     `SccAdvancements.java` not inspected separately — advancement IDs come from
     `x/data/scc/advancement/*.json`.)
4. `beams` is a bitmask of the objects that were reached in the last active tick. It is synced to the
  client and drives the harvester beam rendering (section 3.7). `SccServerConfig.harvestSpeed`
   changes speed; `conjunctions` can switch conjunctions off (`SccServerConfig.java`, fields around
   `harvestSpeed`; `SkyHarvesterBlockEntity.java`, `tick`, `beams`).

The output item defaults to the tier's matter item (`red_dwarf_ember`, `sun_core`, `blue_plasma`,
`neutronium`, `dark_matter`). `matterFor` reads `outputItem` from the balance file and falls back to
the tier's registered `STAR_MATTER` item if the balance output is `minecraft:air`
(`SkyHarvesterBlockEntity.java`, `matterFor`; `SccRegistry.java`, `STAR_MATTER`; `SccBalance.java`,
`SkyValues.defaults`).

The harvester window (`SkyHarvesterMenu`, `SkyHarvesterScreen`) also offers two toggles:
`ACTION_PHOTON = 1` switches between Matter and Photon mode and `ACTION_BEAMS = 2` hides/shows beams
for everyone (`SkyHarvesterMenu.java`, constants and `clickMenuButton`; `SkyHarvesterScreen.java`,
`modeButton`, `beamsButton`).

### 1.3 Big and Huge Sky Harvester

Two multiblock versions exist (`GreatHarvesterBlock.java`, constructor; `SccRegistry.java`,
`BIG_SKY_HARVESTER`, `HUGE_SKY_HARVESTER`):

| Block | Structure | Size `s` | Masts | Mirror area | Lens height | Photon factor | Matter factor | Energy factor |
|---|---|---|---|---|---|---|---|---|
| Big Sky Harvester | core + 8 Sky Mirrors in the 3×3 ring + 3 Harvester Masts on the core | 3 | 3 | radius 1, 8 mirrors | 6.1 | 8.0 (800%) | 4.0 (400%) | 3.0 |
| Huge Sky Harvester | core + 24 Sky Mirrors in the 5×5 ring + 5 Harvester Masts on the core | 5 | 5 | radius 2, 24 mirrors | 10.2 | 25.0 (2500%) | 12.0 (1200%) | 9.0 |

All values in the table come from `GreatHarvester.java` (`masts`, `reach`, `lensHeight`,
`photonFactor`, `matterFactor`, `energyFactor`), and the sizes/registrations from
`GreatHarvesterBlock.java` and `SccRegistry.java` (`BIG_SKY_HARVESTER`, `HUGE_SKY_HARVESTER`). Defaults
for the four percentage configs are in `SccServerConfig.java`
(`bigHarvesterPhotons`, `hugeHarvesterPhotons`, `bigHarvesterMatter`, `hugeHarvesterMatter`).
The energy factor is `max(1, matterFactor * 0.75)` (`GreatHarvester.java`, `energyFactor`).

- Formation checks mirrors, masts, and overlap: another big/huge harvester whose footprint would overlap
  makes the survey incomplete (`GreatHarvester.java`, `survey`; `SkyHarvesterBlockEntity.java`,
  `surveyGreat`). The survey runs every 5 game ticks (staggered by position) and only syncs when counts
  change (`SkyHarvesterBlockEntity.java`, `surveyGreat`). Formed mirrors/masts open the core window when
  clicked (`HarvesterMirrorBlock.java`, `HarvesterMastBlock.java`, `useWithoutItem`).
- They are forged in the Star Forge: Big = `sky_harvester` + 8 Red Dwarf Ember, energy 60,000, tier
  `red_dwarf`, event `normal`; Huge = `big_sky_harvester` + 8 Blue Plasma, energy 400,000, tier
  `blue_giant`, event `normal` (`x/data/scc/recipe/forging/big_sky_harvester.json`,
  `huge_sky_harvester.json`).
- They use the same slots, statuses and formulas as a single harvester, with the size factors above
  (`SkyHarvesterBlockEntity.java`, `tick`, `photonTick`). Their rendering is a rotating mirror dish that
  aims at the weighted sky target and draws a larger main beam (`GreatHarvesterRenderer.java`, `render`,
  `aim`, `mainBeam`; described in section 3.7).

### 1.4 Photon mode

Photon mode turns the sky into FE instead of matter. It is toggled from the harvester menu
(`SkyHarvesterMenu.java`, `ACTION_PHOTON`; `SkyHarvesterBlockEntity.java`, `setPhotonMode`).

- Requirements: formed, a lens, a sky world, `Photons.allowed()` (server `photonOutput > 0`, default 100),
  open sky at `skyCheck`, and no rain. The server config `skyHarvesterNoSky` does not help photon mode:
  it still needs real open sky. (`SkyHarvesterBlockEntity.java`, `photonTick`.)
- Rate: `rate = lens.photonPerTick * skyFactor * photonOutput / 100`, multiplied by the size photon
  factor (`1`, `8`, or `25`). `skyFactor` is the arithmetic mean over all objects the lens reaches of
  `heightFactor(turn) * bonus(level) * conjunctionFactor(object, dayTime)`. `photonPerTick` defaults
  are 50/120/300/600/1000/1600 for Basic/Red Dwarf/Yellow Star/Blue Giant/Neutron Star/Singularity
  (`Photons.java`, `skyFactor`, `rate`; `SccBalance.java`, `LensValues.defaults`).
- Sharing: other active photon harvesters in the same level within `photonRange` (default 16 blocks)
  plus the two structures' reaches are compared. A harvester multiplies its output by
  `0.5 ^ (number of nearby harvesters that have a strictly higher raw rate, or equal rate and lower
  BlockPos.asLong)`, capped at 30; `share` is that percentage shown in the window.
  (`Photons.java`, `share`, `SccServerConfig.java`, `photonRange`; `SkyHarvesterBlockEntity.java`,
  `photonTick`.)
- The resulting FE per second is `round(rate * share * 20)`; it is offered first to controllers
  (`CalculatorControllerBlockEntity.acceptFromNetwork`) and then to the network's energy storage
  (`NetworkView.giveEnergy`). `producing` is the FE/t actually accepted. If the network cannot take it,
  status is `nonetwork` (no controllers and no capacity) or `powerfull`. It uses no energy itself, so it
  can start an empty network. (`SkyHarvesterBlockEntity.java`, `photonTick`; text
  `scc.gui.harvester.mode.tip` in `estrelas/textos-en.txt`.)
- `photons` advancement is awarded on the first positive accepted FE (`SkyHarvesterBlockEntity.java`,
  `photonTick`; `x/data/scc/advancement/photons.json`).

### 1.5 Star Forge

Crafting: `OSO / DBD / OCO` = obsidian, nether-star tag (`c:nether_stars`), diamond, blast furnace, SCC
cable (`x/data/scc/recipe/star_forge.json`).

Structure (`StarForgeBlockEntity.java`, `survey`, `CORNERS`, `applyFormed`):

- Core **Star Forge** in the centre of a 3×3 ring of eight **Star Forge Frames** on the same level.
- Zero to four **Focus Pylons** on the four corner positions one block above the corners. At least one
  pylon is required to start (`pylons == 0` → status `nopylon`); each pylon adds to charge speed.
- The block directly above the core must have an empty collision shape (`clear`), otherwise `blocked`.
- Formation is checked every 10 ticks (`timer`), and `applyFormed` marks frames/pylons formed; any formed
  frame or pylon opens the forge window (`StarForgeBlock.java`, `StarForgeFrameBlock.java`,
  `FocusPylonBlock.java`).

Inventory and upgrades (`StarForgeBlockEntity.java`):

- Slot 0 work item (anything matching a star-forging recipe's `input`), slot 1 matter (any star matter,
  or anything matching a recipe's `matter`; lenses use lens prisms), slot 2 output (extract only).
  `slotFor` decides whether an ambiguous item goes to work or matter by checking existing stacks and
  recipe pairs. Automation can insert into 0/1 and extract only from 2 (`inventory`, `automation`,
  `slotFor`, `pairs`, `acceptsMatter`, `forgeable`).
- Two upgrade slots, stack limit 4 each: **Forge Overclock** (`UP_OVERCLOCK=0`) and **Forge Regulator**
  (`UP_REGULATOR=1`). Defaults (`StarForgeBlockEntity.java`, `overclock`, `regulator`,
  `energyPercent`, `chargePercent`, `durationPercent`):
  - `energyPercent = max(50, 100 + 12*overclock - 7*regulator)` %
  - `chargePercent = 100 + 50*overclock` %
  - `durationPercent = max(28, 100 - 18*overclock)` %
  - overclock/regulator recipes are in `x/data/scc/recipe/forge_overclock.json` and `forge_regulator.json`;
    tooltips in `textos-en.txt` (`scc.tip.forge_overclock`, `scc.tip.forge_regulator`).
- `GATHER_TICKS = 6` is the idle scan interval; `MAX_SETS = 64` is the most reactions batched in one
  charge.

Starting and timing (`StarForgeBlockEntity.java`, `tickIdle`, `begin`, `minDuration`, `tickCharge`,
`finish`):

- While idle and not empty, after `gather >= 6` it checks formed, at least one pylon, clear space, then
  finds a recipe matching `(work, matter)` via the `scc:star_forging` recipe type.
- `sets = recipe.sets(input, min(64, outputRoom))`: limited by work count, matter count and output room.
- `energyNeeded = recipe.energy * forgeEnergy/100 * sets * energyPercent/100` (0 when server `power` is
  false); `energyHave` starts at 0.
- Minimum reaction duration by event: `NORMAL` 40 ticks (24 if the previous reaction finished less than
  200 ticks ago), `SUPERNOVA`/`COLLAPSE` 72 ticks (44 if quick). Final duration is
  `max(8, minDuration * durationPercent / 100)` ticks.
- Each tick, if the recipe still matches and the structure is formed with a pylon, it draws up to
  `250000 * pylonCount * chargePercent/100` FE from the network (power group `"forge"`). If power is
  disabled it fills instantly. The reaction finishes only when both `energyHave >= energyNeeded` and
  elapsed ticks `>= duration`; if the recipe/input/form is broken it aborts (`abort`).
- On finish it consumes `input.count * sets` and `matter.count * sets`, adds the result multiplied by
  `sets` to slot 2 (copies `BLOCK_ENTITY_DATA` and `CUSTOM_NAME` components from the work item via
  `StarForgingRecipe.assemble`), records `doneTick`, plays sounds, spawns a server burst, awards the
  `star_forge` advancement and increments StarStats `forged`; `SUPERNOVA` also awards `supernova`,
  `COLLAPSE` awards `singularity` (`StarForgeBlockEntity.java`, `finish`; `StarForgingRecipe.java`,
  `assemble`).
- Recipe energy values in the data files are the base `recipe.energy`, shown in the table below.
- If a Processing Calculator is placed at the forge core (or on its cable bus) facing it, the forge no
  longer runs its own embedded processor; otherwise `ForgeNetProcessor extends
  ProcessingCalculatorBlockEntity` lets the forge take network crafting orders directly
  (`StarForgeBlockEntity.java`, `netProcessor`, `hasOuterProcessor`; `ForgeNetProcessor.java`).

The forge's visual charge tells the event apart: `renderCharge` draws beams from each pylon to the focus
at `(0.5, 1.75, 0.5)`, arcs, and a collapsing black hole for `COLLAPSE`; `renderAfterglow` draws a
expanding shockwave for `SUPERNOVA`/`COLLAPSE` (`StarForgeRenderer.java`, `renderCharge`,
`renderCollapse`, `renderAfterglow`; section 3.7).

**Events** are part of `StarForgingRecipe` (`StarForgingRecipe.java`, `Event`) and only change timing,
sound and visuals; the result is whatever the data recipe says:

- `NORMAL` — standard forge sounds and a small `StarBurstPayload` kind 2; duration 40/24 ticks.
- `SUPERNOVA` — a white/blue expanding shockwave; `FORGE_SUPERNOVA` sound 14 ticks before the end;
  burst kind 3 (flash + 80 END_ROD + explosion particle); duration 72/44 ticks; awards `supernova`.
- `COLLAPSE` — a black hole (mesh if no shader pack, 32-frame sprite otherwise) grows and collapses in
  the last 32 ticks; `FORGE_COLLAPSE` sound 32 ticks before the end; burst kind 4 (120 REVERSE_PORTAL,
  40 LARGE_SMOKE, 20 SQUID_INK); duration 72/44 ticks; awards `singularity`.

`StarBurstPayload` particles are sent to players within 64 blocks and are client-side gated by
`SccConfig.starAnimations` (`StarBurstPayload.java`, `send`, `handle`; section 4).

The main Star Forge recipe chains (full list in `x/data/scc/recipe/forging/`) are:

| Product | Work input | Matter | Base FE | Tier | Event | Source |
|---|---|---|---|---|---|---|
| `lens_red_dwarf` | `lens_basic` ×1 | `red_dwarf_ember` ×2 | 20,000 | red_dwarf | normal | `forging/lens_red_dwarf.json` |
| `lens_yellow_star` | `lens_red_dwarf` ×1 | `solar_prism` ×1 | 80,000 | yellow_star | normal | `forging/lens_yellow_star.json` |
| `lens_blue_giant` | `lens_yellow_star` ×1 | `plasma_prism` ×1 | 320,000 | blue_giant | normal | `forging/lens_blue_giant.json` |
| `lens_neutron_star` | `lens_blue_giant` ×1 | `pulsar_prism` ×2 | 1,280,000 | neutron_star | supernova | `forging/lens_neutron_star.json` |
| `lens_singularity` | `lens_neutron_star` ×1 | `horizon_prism` ×4 | 5,120,000 | singularity | collapse | `forging/lens_singularity.json` |
| `red_dwarf_seed` | `protostar_shell` ×1 | `red_dwarf_ember` ×4 | 20,000 | red_dwarf | normal | `forging/red_dwarf_seed.json` |
| `yellow_star_seed` | `red_dwarf_seed` ×1 | `sun_core` ×4 | 80,000 | yellow_star | normal | `forging/yellow_star_seed.json` |
| `blue_giant_seed` | `yellow_star_seed` ×1 | `blue_plasma` ×4 | 320,000 | blue_giant | normal | `forging/blue_giant_seed.json` |
| `star_core_red_dwarf` | `stellar_steel_ingot` ×2 | `red_dwarf_ember` ×4 | 80,000 | red_dwarf | normal | `forging/star_core_red_dwarf.json` |
| `star_core_yellow_star` | `stellar_steel_ingot` ×2 | `sun_core` ×4 | 240,000 | yellow_star | normal | `forging/star_core_yellow_star.json` |
| `star_core_blue_giant` | `stellar_steel_ingot` ×2 | `blue_plasma` ×4 | 640,000 | blue_giant | normal | `forging/star_core_blue_giant.json` |
| `star_core_neutron_star` | `stellar_steel_ingot` ×2 | `neutronium` ×4 | 1,600,000 | neutron_star | supernova | `forging/star_core_neutron_star.json` |
| `star_core_singularity` | `stellar_steel_ingot` ×2 | `dark_matter` ×4 | 4,000,000 | singularity | collapse | `forging/star_core_singularity.json` |
| `stellar_steel_ingot` | `netherite_ingot` ×1 | `red_dwarf_ember` ×4 | 120,000 | red_dwarf | normal | `forging/stellar_steel_ingot.json` |
| `big_sky_harvester` | `sky_harvester` ×1 | `red_dwarf_ember` ×8 | 60,000 | red_dwarf | normal | `forging/big_sky_harvester.json` |
| `huge_sky_harvester` | `big_sky_harvester` ×1 | `blue_plasma` ×8 | 400,000 | blue_giant | normal | `forging/huge_sky_harvester.json` |
| `big_stellar_cradle` | `stellar_cradle` ×1 | `neutronium` ×8 | 2,000,000 | neutron_star | normal | `forging/big_stellar_cradle.json` |
| `huge_stellar_cradle` | `big_stellar_cradle` ×1 | `dark_matter` ×4 | 8,000,000 | singularity | normal | `forging/huge_stellar_cradle.json` |
| `upgrade_basic_to_red_dwarf` | `redstone_block` ×1 | `red_dwarf_ember` ×2 | 20,000 | red_dwarf | normal | `forging/upgrade_basic_to_red_dwarf.json` |
| `upgrade_red_dwarf_to_yellow_star` | `redstone_block` ×1 | `sun_core` ×2 | 80,000 | yellow_star | normal | `forging/upgrade_red_dwarf_to_yellow_star.json` |
| `upgrade_yellow_star_to_blue_giant` | `redstone_block` ×1 | `blue_plasma` ×2 | 320,000 | blue_giant | normal | `forging/upgrade_yellow_star_to_blue_giant.json` |
| `upgrade_blue_giant_to_neutron_star` | `redstone_block` ×1 | `neutronium` ×2 | 1,280,000 | neutron_star | supernova | `forging/upgrade_blue_giant_to_neutron_star.json` |
| `upgrade_neutron_star_to_singularity` | `redstone_block` ×1 | `dark_matter` ×4 | 5,120,000 | singularity | collapse | `forging/upgrade_neutron_star_to_singularity.json` |

The same forge upgrades blocks and machines one tier (e.g. item storage, fluid storage, processing
calculators, calculation crafters, Star Quarries; all recipes in `x/data/scc/recipe/forging/`). The
`*_basic_to_*` shortcut items are shapeless crafting combinations of the step stones
(`x/data/scc/recipe/upgrade_basic_to_*.json`); the step stones are the ones used one at a time by hand
or by the controller's network upgrade (`TierUpgradeItem.java`, `useOn`; `MachineTier.java`, `stones`;
text `scc.guide.tiers.ladder2`, `scc.guide.power.upgradeall` in `estrelas/textos-en.txt`).

### 1.6 Seeds, prisms and the Stellar Cradle

**Seeds and prisms** are the gate into “your own star” content:

- Seed chain: `red_dwarf_seed` from `protostar_shell + 4 red_dwarf_ember` (forged, 20k FE, normal);
  `yellow_star_seed` from `red_dwarf_seed + 4 sun_core` (80k, normal); `blue_giant_seed` from
  `yellow_star_seed + 4 blue_plasma` (320k, normal). The Protostar Shell itself is crafted from glass,
  gold, amethyst and a redstone block (`x/data/scc/recipe/protostar_shell.json`,
  `forging/red_dwarf_seed.json`, `forging/yellow_star_seed.json`, `forging/blue_giant_seed.json`).
- Prisms are shapeless crafting recipes (not forged):
  - Solar Prism: 4 Sun Core + 3 blaze powder + 1 blaze rod / `#c:rods/blaze`
    (`x/data/scc/recipe/solar_prism.json`; tags under `x/data/scc/tags/item/lens_prism/solar/`).
  - Plasma Prism: 8 Blue Plasma + 1 dragon breath (`plasma_prism.json`;
    `lens_prism/plasma/`).
  - Pulsar Prism: 8 Neutronium + 1 echo shard (`pulsar_prism.json`; `lens_prism/pulsar/`).
  - Horizon Prism: 8 Dark Matter + 1 Chronon (`horizon_prism.json`; `lens_prism/horizon/`).
- Item rarities in `SccRegistry.java`: Red/Yellow seeds `UNCOMMON`, Blue Giant seed `RARE`, all lenses
  `COMMON` except Singularity `EPIC`; Prisms: solar/plasma `UNCOMMON`, pulsar `RARE`, horizon `EPIC`;
  `star_shard` `UNCOMMON`; `chronon` `EPIC` (`SccRegistry.java`, `RED_DWARF_SEED`, `LENSES`,
  `LENS_PRISMS`, `CHRONON`; `Cosmos.java`, `STAR_SHARD`).

Crafting: `GAG / DLD / OCO` = gold blocks, amethyst block, diamonds, lodestone, obsidian, SCC cable
(`x/data/scc/recipe/stellar_cradle.json`).

**Stellar Cradle structures** (`StellarCradleBlockEntity.java`, `survey`, constants;
`GreatCradleBlock.java`, `multiplier`, `clearHeight`; `SccRegistry.java`):

| Block | Size | Structure | Clear space above core | Multiplier `mult()` |
|---|---|---|---|---|
| Stellar Cradle | 3×3 | core + 8 Star Forge Frames in the 3×3 ring + 4 Confinement Coils on the corner positions one block higher | 2 blocks | 1 |
| Big Stellar Cradle | 5×5 | core + 24 Cradle Decks in the 5×5 ring + 4 corner Cradle Obelisks, each 2 blocks high (8 blocks) | 3 blocks | 3 |
| Huge Stellar Cradle | 7×7 | core + 48 Cradle Decks in the 7×7 ring + 4 corner Cradle Obelisks, each 2 blocks high (8 blocks) | 4 blocks | 6 |

The normal cradle count matches the language hint “8 frames around the core, 4 coils on the corners”
(`estrelas/textos-en.txt`, `scc.gui.cradle.state.incomplete`). The great cradles use
`Multiblock.survey`: all non-centre blocks within reach (`size/2`) must be decks, the four corner
columns must be obelisks of `pillarHeight` 2 for sizes 5 and 7, and no other multiblock core or great
harvester may overlap (`Multiblock.java`, `survey`, `pillarHeight`; `CradleDeckBlock.java`,
`CradleObeliskBlock.java`). Their recipes are in the forge table above. Decks and obelisks arrange
their visual states (`CradleDeckBlock.arrange`, `CradleObeliskBlock.arrange`).

Inventory: seed slot 0 (`seedStage` accepts the three seeds), matter slot 1 (any of Sun Core,
Neutronium or Dark Matter; the balance has four fuel/catalyst entries, with Neutronium used for both
Blue Giant and Pulsar), output slot 2 (extract only; the supernova also puts Neutronium there). The seed
is consumed when ignition starts; a great cradle needs `mult()` seeds of the same kind and consumes
`mult()` (`StellarCradleBlockEntity.java`, `inventory`, `tickEmpty`, `ignitingSeed`,
`seedStage`, `isFuel`).

Lifecycle (`StellarCradleBlockEntity.java`, `tick`, `tickEmpty`, `tickIgnite`, `tickStar`, `die`,
`startSupernova`, `tickSupernova`, `holdSupernova`, `loseSupernova`, `tickPulsar`, `tickCollapse`,
`tickHole`, `evaporate`; defaults from `SccBalance.java` and `scc_balance/star_class/*.json`):

1. **EMPTY → IGNITING.** With a valid seed stack of at least `mult()` in a formed, clear cradle, it
   consumes the seeds and sets `igniteTarget` to Red Dwarf, Yellow Star or Blue Giant. Ignition lasts
   at least `IGNITE_TICKS = 60` ticks; it also must accumulate `ignite_fe * mult()` FE from the network
   at up to `250000 * mult()` per tick (0 if server power is off). On completion it awards `cradle`,
   plays `FORGE_COMPLETE`, burst kind 2, and enters the star stage. Default ignition costs:
   Red Dwarf 20,000 FE, Yellow Star 200,000 FE, Blue Giant 1,000,000 FE.
2. **Main sequence (RED_DWARF / YELLOW_STAR / BLUE_GIANT).** `age` advances by `clock()` each tick;
   `clock()` adds the server `cradleSpeed` percent (default 100) and returns whole ticks, so
   `cradleSpeed` scales lifetimes/pulsar spin-down/black-hole hunger but not fixed `stageTicks` waits
   such as ignition, supernova and collapse (`StellarCradleBlockEntity.java`, `clock`, `tick`;
   `SccServerConfig.java`, `cradleSpeed`). `lifespan = lifetimeMinutes * 1200` ticks. Output is
   `fePerTick * mult()`:
   - Red Dwarf: 80 FE/t for 1,440 min (24 h); ends quietly (EVENT_DEATH 2) and returns to EMPTY.
   - Yellow Star: 500 FE/t for 600 min (10 h); 1.25× during the day (`isDay`: dayTime % 24000
     `< 12300` or `> 23850`); **Sun Core** in matter slot extends life by 30 min per *mult* items,
     but only while the new lifespan would not exceed the base lifespan; when age reaches lifespan it
     dies quietly. (`tickStar`, `baseLife`, `wants`.)
   - Blue Giant: 2,500 FE/t for 180 min (3 h); **Neutronium** in the matter slot ages it by 30 min per
     *mult* items (earlier supernova), and does not extend life. At lifespan it starts SUPERNOVA.
     (`tickStar`.)
3. **SUPERNOVA.** `barrierNeed = blueGiantBarrierFe (2,000,000) * mult()` (0 if power off). Over
   `SUPERNOVA_TICKS = 200` ticks it draws up to `max(1, barrierNeed/150)` FE per tick from the network
   into `barrierHave`. `FORGE_SUPERNOVA` plays at `stageTicks == 186`. At tick 200:
   - barrier full → **held**: `supernovaYield` = 2 Neutronium × `mult()` (default) goes to output slot 2
     or drops if full; stage becomes PULSAR; `spin = 0`; EVENT_NOVA_HELD 3; burst 3; awards both
     `supernova` and `pulsar`; state `spin` is saved.
   - barrier not full (or structure broken) → **lost**: stage becomes EMPTY; EVENT_NOVA_LOST 4; burst 3;
     all Confinement Coils are destroyed with drops (great cradle: the 4 corner obelisk columns are
     destroyed); if `cradleBlast` is true an explosion radius 4 is created (default false). No
     Neutronium and no pulsar. (`loseSupernova`; `SccServerConfig.java`, `cradleBlast`.)
4. **PULSAR.** Spin increases with `clock()` up to `spin_down_minutes * 1200` (default 360 min = 6 h).
   `spinFactor = 1.5 - min(1, spin / (360*1200))`, i.e. 150% down to 50%. Output is bursty: only
   `gameTime % 40 < 20` (half of a 2-second cycle), returning
   `pulsarFePerTick (10,000) * spinFactor * moonBonus * 2.0 * mult()`; `moonBonus` is
   `pulsarFullMoonBonus` 1.25 at full moon (`moonPhase() == 0`, server `level.getMoonPhase()` in this
   code path), else 1.0. Average at full spin is 15,000 FE/t × mult. A **Neutronium** stack in the
   matter slot, when count ≥ mult and spin ≥ 20 min, consumes mult items and subtracts 20 min of spin;
   it does **not** refill beyond the spin-down clock. 4 Dark Matter × mult in the matter slot collapses
   it to COLLAPSE. (`tickPulsar`, `spinFactor`; `scc_balance/star_class/pulsar.json`.)
5. **COLLAPSE.** Fixed `COLLAPSE_TICKS = 72`; `FORGE_COLLAPSE` at `stageTicks == 40`; at 72 it resets
   hunger/pool/merges, records `holeBorn = gameTime`, becomes BLACK_HOLE, EVENT_COLLAPSE 5, burst 4,
   awards `singularity`. (`tickCollapse`.)
6. **BLACK_HOLE.** This is the “own black hole” mechanic; it is not the sky Singularity object.
   - Every 10 game ticks (when `feeding`, default true) it eats from the network according to a 9-slot
     **diet filter** (`filter[0..8]`, set through the menu). Fluids (including buckets recognised by
     `FluidBuckets.fluidOf`) give `fe_per_bucket = 20,000` FE per 1,000 mB; items give
     `holeValue(item)` = `fe_per_item = 20,000` FE unless overridden in the balance `item_values` map.
     Feeding stops once `pool >= holeCap * 20` (one second of output). (`feed`, `holeValue`,
     `SccBalance.java`, `readStar` (`black_hole`); `scc_balance/star_class/black_hole.json`.)
   - It produces from stored pool up to `holeCap = (holeMaxFePerTick 40,000 + merges * cradleHoleMergeBonus 10,000) * mult()` per tick;
     new moon (`level.getMoonPhase() == 4`) multiplies production by `holeNewMoonBonus` 1.25. Unfed
     hunger accumulates by `clock()` per tick; after `holeHawkingMinutes * 1200` (30 min) without food
     it evaporates to EMPTY (EVENT_EVAPORATE 6; burst 4). (`tickHole`, `evaporate`.)
   - **Chronon**: every `cradleFoodPerChronon` (default 40) food units produces one Chronon item; one
     item = 1,000 units, one 1,000 mB fluid bucket = 1,000 units, so 40 items or 40 buckets = 1
     Chronon. It is delivered to the network, or to output slot 2, or held in memory up to 4,096.
     (`digestChronon`, `deliverChronon`, `takeChronons`; `SccServerConfig.java`,
     `cradleFoodPerChronon`; text `scc.jei.chronon`.)
   - **Merging**: within `cradleRange` (default 64 blocks), two black holes may merge if
     `merges + 1 + other.merges <= cradleHoleMerges` (default 1). The older hole (`holeBorn`; tie:
     lower `BlockPos.asLong`) absorbs the other, adds its `merges + other.merges + 1`, adds its pool,
     resets hunger, EVENT_MERGE 7, and the loser becomes EMPTY. Each absorbed hole adds
     `cradleHoleMergeBonus` (10,000 FE/t) to the cap and lets it eat more. (`mergeHoles`;
     `SccServerConfig.java`, `cradleRange`, `cradleHoleMerges`, `cradleHoleMergeBonus`.)
   - **Interference**: every second each cradle computes `potential()` from its stage (`fePerTick * mult`,
     pulsar spin, or hole cap). Cradles that are “near” (same netKey of the first network controller, or
     same level within `cradleRange`) rank by potential, tie break lower pos. Each cradle's output is
     multiplied by `0.5 ^ (number of higher-ranked cradles)`, capped at 20 (so 100%, 50%, 25%, …).
     Same network counts as near regardless of distance; this is the behaviour reported in issue 404
     of `relatos/relatos.md` (`StellarCradleBlockEntity.java`, `potential`, `ahead`, `near`,
     `interfere`, `everySecond`; `SccServerConfig.java`, `cradleRange`).
   - A carefully placed cradle can be emptied by interacting with the black hole through a terminal:
     `HoleDumpPayload` throws carried items or network stock into a black hole (`devour(item, count)`,
     giving `count * holeValue(item)` FE + Chronon accounting). It requires terminal access and security
     rights (`HoleDumpPayload.java`, `serve`, `handle`; `StellarCradleBlockEntity.java`, `devour`; text
     `scc.msg.hole.thrown`, `key.scc.hole`). This is separate from the diet filter.
7. **Delivering power.** Each tick the cradle adds the stage output (after interference) to its output
   buffer and sends it: first to adjacent non-SCC energy-capability blocks (`pushOut`, via
   `Capabilities.EnergyStorage`), then into the SCC network (`SccPowerGrid.feed(network, "stellar_cradle", ...)`),
   and what cannot be taken stays in `buffer` up to `BUFFER = 1,000,000` while it waits for cables of
   other mods (`deliver`, `pushOut`; `energyOut` capability; text `scc.gui.cradle.output.tip`). It also
   gives a full redstone signal (`StellarCradleBlock.getSignal`) while `dying` is true: last 10% of
   life, during SUPERNOVA, or a starving black hole (`StellarCradleBlockEntity.java`, `everySecond`,
   `StellarCradleBlock.java`, `getSignal`).
8. **Keep burning / order food.** The cradle has optional automation flags:
   - `keepSeed` cycles off → Red Dwarf → Yellow Star → Blue Giant. When on, it pulls/orders a seed of
     that class when EMPTY, refills Sun Cores for a Yellow Star, and Neutronium for a Pulsar, using the
     network stock or `FuelOrders.request` (autocrafting), one batch at a time. It does not auto-order
     Dark Matter for collapse; for Blue Giant it refuses to refill if storage is below barrier need in
     the last 10,000 ticks. (`keepBurning`, `lacks`, `seedOf`; `StellarCradleMenu.java`, `ACTION_KEEP`;
     text `scc.gui.cradle.keep.tip`.)
   - `orderFood` for a black hole orders the first non-fluid diet item with `holeValue > 0` when none is
     in stock; up to a stack at a time, at most every 10 seconds, never while one is already ordered;
     fluids are not ordered. (`orderFood`; `StellarCradleMenu.java`, `ACTION_ORDER_FOOD`; text
     `scc.gui.cradle.food.tip`.)
   - `feeding` can be switched off, making the hole starve; `ACTION_FEEDING = 1`
     (`StellarCradleBlockEntity.java`, `toggleFeeding`; `StellarCradleMenu.java`).
9. **Great cradle multiplier** applies to ignition cost, barrier, output, supernova yield, hole cap and
   fuel consumption (`mult()` used throughout `tick*`; `GreatCradleBlock.java`, `multiplier`).

The cradle's own renderer draws the star, pulsar, collapse and black hole; it is covered in section 3.7.
The in-game guide text summarises the intended balance in `estrelas/textos-en.txt`, keys
`scc.jei.star_life`, `scc.gui.cradle.about.*`, `scc.gui.cradle.hint.*`, and `scc.jei.cradle_build`.

### 1.7 Star Quarry — what the star tiers are also spent on

A Star Quarry is a single block (six tier variants), not a multiblock. Its base recipe is
`GLG / IDI / RPR` = gold ingot, glowstone, iron ingot, Destructor, redstone, iron pickaxe
(`x/data/scc/recipe/star_quarry.json`). Higher tiers are forged in the Star Forge:

- Red Dwarf: `star_quarry` + 2 Red Dwarf Ember (20k, normal)
- Yellow Star: `star_quarry_red_dwarf` + 3 Sun Core (80k, normal)
- Blue Giant: `star_quarry_yellow_star` + 4 Blue Plasma (320k, normal)
- Neutron Star: `star_quarry_blue_giant` + 4 Neutronium (1.28M, supernova)
- Singularity: `star_quarry_neutron_star` + 6 Dark Matter (5.12M, collapse)

(`x/data/scc/recipe/forging/star_quarry_*.json`.)

It mines a rectangular area layer by layer, using a virtual pickaxe (iron/diamond/netherite by tier,
optionally enchanting it with Silk Touch or Fortune) and a fake player for drops/protection checks. It
has 6 card slots (`unlockedCards = min(6, tier.ordinal()+1)`), a survey slot, 9 buffer slots and an
energy input. Power is `fePerBlock * (1 + min(50, destroySpeed)/10)` with card surcharges; cards are
`VOID` (+10%), `SILK` (+50%), `FORTUNE` (+100%), `ORES` (+10%), `FLUIDS` (+25%), `FILL` (+25%),
`ORBITAL` (0%), `FILTER` (+10%) (`StarQuarryBlockEntity.java`, `cost`, `cardSurcharge`,
`QuarryCardItem.java`, `Kind`; `SccRegistry.java`, `STAR_QUARRY`). The tier stats are in section 2.

`ORBITAL` mode replaces area mining with a repeating haul: it costs `orbital/ores.fe_per_haul`
(250,000 FE) every `orbitalTicks` and rolls items from the tier's `quarry/orbital/<tier>` loot table,
or from worldgen-weighted `OrbitalOres.haul` when `use_worldgen` is true; all data is in
`x/data/scc/scc_balance/orbital/ores.json` and `x/data/scc/loot_table/quarry/orbital/*.json`
(`StarQuarryBlockEntity.java`, `orbitalRoll`, `orbitalFe`; `SccBalance.java`, `OrbitalValues`).
Its renderer floats a star over the pit (or a shape-1 voxel black hole for Singularity) and draws
lasers moving blocks into the star; see section 3.7 (`StarQuarryRenderer.java`, `render`, `drawStar`,
`drawHole`; `VoxelHole.java`).

### 1.8 Other star items, blocks and destinations

- **Lenses**: crafted Basic (`AGA / GIG / AGA` = amethyst shard, glass, gold ingot tag; energy 40
  FE/t, reaches Red Dwarf only), then forged up the chain in the Star Forge (`x/data/scc/recipe/lens_basic.json`;
  `forging/lens_*.json`). The harvester window can swap in a higher lens from network stock or order one
  through autocrafting; the old lens goes back to the network. If an ordered lens has not arrived in
  `WAIT_MS = 30 real minutes`, the order is abandoned, the old lens is restored if still in the network,
  and the player is warned (`LensUpgrade.java`, `handle`, `swapIn`, `onServerTick`; text
  `scc.msg.lensup.*`). Tools show objects reached, speed, FE/t and photons/t (`LensItem.java`,
  `appendHoverText`).
- **Star matter**: `red_dwarf_ember`, `sun_core`, `blue_plasma`, `neutronium`, `dark_matter`; harvested
  from the five sky objects; used in forging, lamps/glass/paths, prisms, seeds, star cores, upgrade
  stones (`SccRegistry.java`, `matter(SccTier, id)`; `SkyHarvesterBlockEntity.java`, `matterFor`;
  text tooltips `scc.tip.*`).
- **Star Shard**: dropped by meteorites; nine shards craft one Red Dwarf Ember
  (`x/data/scc/recipe/red_dwarf_ember_from_star_shards.json`; `Cosmos.java`, `STAR_SHARD`; text
  `scc.star_shard.tip`). Meteorites also give Star Shards to Sky Harvesters catching meteors
  (`MeteorLoot.java`, `caught`).
- **Starlight blocks**: lamps, glass and path slabs in the five star colours, light level 15 and
  pulsing textures; lamps = glowstone + star matter, glass = clear glass + star matter, paths = 3 lamps
  or stonecutting, recolour recipes with dyes (`Cosmos.java`, `STARLIGHT_LAMPS`, `STARLIGHT_GLASS`,
  `STARLIGHT_PATHS`; recipes `x/data/scc/recipe/starlight_*`; text `scc.jei.starlight`).
- **Star Cores and Stellar Gear**: Star Cores (table above) are used at the Star Anvil to raise
  Stellar Drill/Blade/Bow/Exo pieces and shields one tier; Stellar Steel is forged from netherite + Red
  Dwarf Ember (`x/data/scc/recipe/star_anvil.json`; text `scc.jei.stellar_gear`, `scc.jei.stellar_*`;
  `gear/StellarGear.java` not inspected in depth). This is a separate gear system built on the star
  items.
- **Tier Upgrade stones**: forged one step at a time (table above); use on a machine block (or a cable
  bus part) of the matching tier to upgrade it, preserving settings/facing/facade; multiblock cores
  consume `size²` stones; the controller can upgrade a whole network one block per second using step
  stones (`TierUpgradeItem.java`, `useOn`; `MachineTier.java`, `stones`; text
  `scc.guide.power.upgradeall`). Tier stats are in section 2.
- **Sky Sensor**: a redstone block in all nine modes (conjunction, star above, star at peak, meteor,
  shower, night, day, new moon, harvest factor), with comparator support and a menu; details in
  section 1.10 / 2 (`SkySensorBlockEntity.java`, `Mode`, `evaluate`; `SkySensorBlock.java`;
  `SkySensorMenu.java`; `x/data/scc/recipe/sky_sensor.json`).
- **Chronon**: produced only by feeding black holes (see 1.6); used as a catalyst for Horizon Prisms
  and by Singularity Processing Calculators for Time Dilation and by some gear features
  (`SccRegistry.java`, `CHRONON`; `horizon_prism.json`; text `scc.jei.chronon`, `scc.guide.singularity.p.processing`).

### 1.9 Conjunctions

A conjunction is a window where two sky objects stand close to each other and both give double yield.

- **Which pairs**: `Conjunctions.pairs()` takes every pair of distinct `SkyObject`s with different drift
  and `abs(polarDistanceA - polarDistanceB) <= 12`. The pairs are therefore Red Dwarf + Yellow Star,
  Yellow Star + Blue Giant, Yellow Star + Neutron Star, Blue Giant + Neutron Star, and Blue Giant +
  Singularity (`Conjunctions.java`, `pairs`, `MAX_SEPARATION`; `SkyObject.java`, constants).
- **When**: the code finds times when the two `orbitDegrees` coincide (mod 360); the event period is
  `360 / |driftA - driftB|` days, and the peak is when they align. The window is `peak - 6000` to
  `peak + 6000` ticks (12,000 ticks = 10 minutes: 6 minutes before, 6 after the exact peak); the
  sequence repeats every pair period. Computed from `Conjunctions.nextOf`, `Event.start/end/activeAt`
  and the `SkyObject` constants: pair periods and the first peak from day 0 are below.

| Pair | Drift difference | Period (days) | First peak from day 0 (ticks / day) | Source |
|---|---|---|---|---|
| Red Dwarf + Yellow Star | 12 | 30.000 | 432,000 / day 18.000 | `Conjunctions.java`, `nextOf`; computed from `SkyObject` |
| Yellow Star + Blue Giant | 21 | 17.143 | 144,000 / day 6.000 | same |
| Yellow Star + Neutron Star | 18 | 20.000 | 432,000 / day 18.000 | same |
| Blue Giant + Neutron Star | 39 | 9.231 | 48,000 / day 2.000 | same |
| Blue Giant + Singularity | 12 | 30.000 | 432,000 / day 18.000 | same |

- **Effect**: `Conjunctions.factor(object, time)` returns `2.0` while an active event involves the
  object, else `1.0`. It multiplies Sky Harvester matter progress (and `SkySensor` harvest factor and
  `Photons.skyFactor`). Visually, active conjunctions add a glowing link (section 3.4). It does not
  itself produce items. (`Conjunctions.java`, `factor`, `active`; `SkyHarvesterBlockEntity.java`, `tick`;
  `Photons.java`, `skyFactor`; `SkySensorBlockEntity.java`, `harvestFactor`.)
- **Notice**: `SkyEvents.onServerTick` runs every 20 server ticks; it announces an active event once
  (`scc.msg.conjunction.start`, “double yield for 10 minutes”) and warns 1,200 ticks (1 minute) before
  the next one starts (`scc.msg.conjunction.soon`, key exists in source call; text keys in
  `estrelas/textos-en.txt` line 966 and nearby). Messages are only sent to players whose level passes
  `SkyHarvesterBlockEntity.skyWorld` and use the icon of `matterFor(event.a())`
  (`SkyEvents.java`, `onServerTick`, `tell`). The `STARTED`/`SOON` sets are capped at 64 entries.
- **Commands**: `/scc sky` reports active and next conjunctions; `/scc sky conjunction` (permission 2)
  jumps all levels' `dayTime` to the next peak. (`SkyEvents.java`, `onRegister`, `report`, `jump`.)
- Conjunctions can be switched off by server config `conjunctions` (default true); then `enabled()` is
  false, `active()`/`next()` return empty/null, and the factor is 1 (`Conjunctions.java`, `enabled`;
  `SccServerConfig.java`, `conjunctions`).

### 1.10 Meteors, meteor showers, shooting stars and the Sky Sensor

**Schedule and world rule:**

- Meteors only run in levels passing `SkyHarvesterBlockEntity.skyWorld` (`Meteors.java`, `onServerTick`;
  `SkyHarvesterBlockEntity.skyWorld`).
- Normal night chance: server checks every 200 ticks; for each non-spectator player, if it is night
  (`dayTime % 24000` in `[13000, 23000)`), once per night (`LAST_NIGHT` keyed by player UUID) it rolls
  `meteorChance / 100 / 50` (default `meteorChance = 12`; 50 checks per night). This is per-check
  probability; the effective per-night chance is slightly below the nominal percentage.
  (`Meteors.java`, `onServerTick`, `night`; `SccServerConfig.java`, `meteors`, `meteorChance`.)
- **Meteor showers** are enabled by `MeteorShowers.enabled() = meteors && meteorShowers` (both
  default true), so turning off meteors also turns off showers and shooting stars. They happen on
  new-moon nights: `showerDay(dayNumber)` is true when `dayNumber % 8 == 4` and
  `floorDiv(dayNumber, 8) % meteorShowerEvery == 0` (default every 1, i.e. every 8 days). A shower is
  active from `dayTime % 24000` 13000 to 23000; “tonight” starts at 12000.
  During a shower, each player gets up to `meteorShowerMeteors` (default 4) real meteors over the night,
  with probability rising as the night advances; shooting stars are also drawn during active showers.
  (`MeteorShowers.java`, `showerDay`, `active`, `tonight`, `onServerTick`; `Meteors.java`, `showerTick`;
  `ShootingStars.java`, `visible`; `SccServerConfig.java`, `meteorShowers`, `meteorShowerEvery`,
  `meteorShowerMeteors`.)
- Announcements: every 20 server ticks at phase 7, once per shower night, players in sky worlds get
  `scc.msg.meteor_shower.tonight`; when the active night begins, players receive Star Log
  `meteor_shower` and StarStats `showers` +1 (`MeteorShowers.java`, `onServerTick`, `active`).
  Commands: `/scc sky shower` reports/next; `/scc sky shower jump` (permission 2) sets all levels'
  dayTime to the evening before the next shower (`MeteorShowers.java`, `report`, `jump`).

**Launch and resolution** (`Meteors.java`, `launch`, `arrive`, `deliver`; `MeteorEntity.java`):

- A target is chosen either by command `/scc meteor [x y z]` (permission 2) or for a player: up to 16
  tries at a random angle and 24–48 blocks horizontal distance; ground is found from the heightmap,
  then `Crater.fits`, `farFromPlayers` (no non-spectator player within 24 blocks) and `allowed`
  (claims/protection check) are required. If no good spot is found, the meteor is set to burn up (mode
  2). (`Meteors.java`, `launch`, `groundAt`, `farFromPlayers`, `allowed`; `Crater.java`, `fits`.)
- A ready Sky Harvester within `catchRange(lens.tier())` blocks of the target intercepts it:
  `catchRange = 64 + tier.ordinal() * 64 / 5` = 64, 76, 89, 102, 115, 128 blocks for
  Basic…Singularity. It must be formed, in a sky world, see sky at `skyCheck`, and (if power is on)
  have an online network able to pay `CATCH_FE = 10,000` FE from power group `"harvesters"`; that FE
  is then consumed. The nearest ready harvester wins. (`Meteors.java`, `catchRange`, `catcher`,
  `ready`, `pay`, `CATCH_FE`.)
- The meteor entity (`MeteorEntity`) flies for `FLIGHT_TICKS = 90` ticks (4.5 s) from a point up to 150
  blocks above the target plus a random 55–70 block horizontal offset; its position is synced with
  `START`/`END` vector3, `TIME` long, `DURATION` int and `MODE` byte; mode 1 (catch) eases out
  `1 - (1-p)^1.6`, modes 0/2 use `p^1.3`. `MeteorEntity` is not saved; it discards after arrival or
  after duration + 100 ticks. (`Meteors.java`, `launch`; `MeteorEntity.java`, `setFlight`, `at`,
  `progress`, `step`, `defineSynchedData`.)
- **Impact (mode 0)**: `Crater.dig` makes a crater of radius 2–3 (random `2 + nextInt(2)`), replaces
  natural blocks with air/rim, places a hot **Meteorite** block over a magma block, lines the bowl with
  magma/blackstone/basalt, adds blackstone slabs and scorched dirt near the rim; it avoids protected,
  fluid, block-entity and non-natural blocks (`Crater.java`, `fits`, `dig`, `soft`, `natural`,
  `lining`, `rim`, `scorched`). Living entities within radius + 1.5 are hurt 4 fire damage and pushed
  (`Meteors.java`, `impactEffects`). Nearby players get `scc.meteor.impact.where` with distance and
  compass direction and a sound (`Meteors.java`, `tellWhere`).
- **Caught (mode 1)**: `MeteorLoot.caught(level, lensTier, random)` returns:
  - the `scc:meteorite/ores` loot table: 2–3 rolls, weights raw iron 30 (1–3), raw copper 22 (2–4),
    raw gold 14 (1–2), redstone 12 (2–5), lapis 10 (2–4), quartz 8 (1–3), amethyst 8 (1–3), emerald 3,
    diamond 3;
  - a 35% extra roll (`BONUS_CHANCE = 0.35`) of one raw-material or ore-block item from
    `#c:raw_materials` / `#c:ores`, 1–2 count, excluding air, `scc:` items, non-COMMON rarity,
    fire-resistant items and the `scc:meteorite_excluded` tag (which excludes ancient debris /
    netherite scraps and specific endgame ores);
  - 1–3 of the tier's star matter (`STAR_MATTER.get(lensTier)`), or 2–4 Star Shards when that is null
    (Basic has no star matter).
  These drop into the network or are popped from the harvester's north face if the network is full;
  particles/sound; Star Log `meteor` and StarStats `meteors` for players within 96 blocks
  (`MeteorLoot.java`, `caught`, `roll`, `bonus`, `candidates`, `allowed`; `Meteors.java`, `deliver`;
  `x/data/scc/loot_table/meteorite/ores.json`; `x/data/scc/tags/item/meteorite_excluded.json`;
  `x/data/scc/tags/item/...`).
- **Burn-up (mode 2)**: fizzle particles/sound and `scc.meteor.burned` to nearby players
  (`Meteors.java`, `arrive`, `fizzle`, `tell`).

**Meteorite block** (`Cosmos.java`, `METEORITE`; `MeteoriteBlock.java`; `x/data/scc/loot_table/blocks/meteorite.json`):

- Hot meteorite: light 12, cools after 1,200 ticks (60 s) to cold light 3; stepping on a hot one hurts
  1 (hot floor) unless the entity is sneaking; hot emits smoke/lava/flame particles; cold emits
  occasional END_ROD (`MeteoriteBlock.java`, `onPlace`, `tick`, `stepOn`, `animateTick`).
- Loot: with Silk Touch the block drops itself; without it drops 1–3 Star Shards, rolls
  `scc:meteorite/ores`, and if the block itself did not drop, adds one `MeteorLoot.bonus` roll
  (`MeteoriteBlock.java`, `getDrops`; `x/data/scc/loot_table/blocks/meteorite.json`).
- `MeteorLoot.bonus` is the same 35% raw/ore-block roll described above (`MeteorLoot.java`, `bonus`).

**Shooting stars** are a client-only sky visual during active meteor-shower nights, not entities or
loot (`ShootingStars.java`, `visible`, `draw`, `streak`; details in 3.7).

**Sky Sensor** (`SkySensorBlockEntity.java`, `evaluate`, `update`, `harvestFactor`; `SkySensorBlock.java`;
`SkySensorMenu.java`):

- It updates every 10 ticks (staggered by position), needs no network, power or open sky, but returns
  all zeros outside a sky world. Digital signal is 0 or 15; comparator (analog) is 0..15 as described
  per mode. The selected star is one of the five `SkyObject`s; threshold 0..90° in steps of 5 in the
  menu; invert swaps digital on/off except for `HARVEST` (analog is never inverted).
  (`SkySensorBlockEntity.java`, `update`, `evaluate`, `setThreshold`; `SkySensorMenu.java`, constants.)
- Modes:
  - `CONJUNCTION`: digital 15 while any conjunction active; analog = max over active events of
    `1 + round(clamp(1 - |dayTime - peak| / 6000, 0, 1) * 14)`.
  - `STAR_ABOVE`: digital 15 while selected star altitude ≥ threshold; analog = `clamp(round(max(0,alt)/90*15),0,15)`.
  - `STAR_PEAK`: digital 15 while altitude ≥ `45 + polarDistance - 3`; analog = same altitude scale.
  - `METEOR`: digital 15 while any alive `MeteorEntity` is within 128 horizontal blocks (Y from
    minBuildHeight−64 to maxBuildHeight+256); analog `min(15, count * 5)`.
  - `SHOWER`: digital 15 while `MeteorShowers.active(dayTime)`; analog 15 active, 7 if `tonight`, else 0.
  - `NIGHT`: digital 15 and analog 15 for `dayTime % 24000` in `[13000, 23000)`.
  - `DAY`: the inverse of NIGHT (15/15 when not night).
  - `NEW_MOON`: digital 15 when `moonPhase == 4`; analog = `round(abs(4 - phase)/4 * 15)` (so 0 at
    new moon, 15 at full moon).
  - `HARVEST`: digital = analog = `clamp(round(harvestFactor * 5), 0, 15)`, where
    `harvestFactor = heightFactor * bonus * conjunctionFactor` for the selected star.
- Its block entity sends a `ClientboundBlockEntityDataPacket` with `saveWithoutMetadata`; the menu
  exposes mode/star/threshold/invert/signal/analog/altitude through `ContainerData` slots 0..6
  (`SkySensorBlockEntity.java`, `getUpdateTag`, `getUpdatePacket`; `SkySensorMenu.java`, `D_MODE`..`D_ALT`).

### 1.11 A minimal player path, in order

1. Craft a **Sky Harvester**, put two **Harvester Masts** on top, insert the crafted **Basic Lens** —
   it pulls only Red Dwarf Ember, at the rate given by the Red Dwarf's height and the 400-tick base.
   Connect a cable (or rely on internal output slots) and watch the beam (`x/data/scc/recipe/sky_harvester.json`;
   `SkyHarvesterBlockEntity.java`, `formed`, `tick`; `LensItem.java`, `reaches`).
2. Forge the **Red Dwarf Lens** (Basic lens + 2 Red Dwarf Ember, 20k FE) to reach the Yellow Star; the
   Yellow Star gives Sun Core and +50% by day. Repeat up the chain (Yellow Star lens + Solar Prism →
   Blue Giant; Blue Giant + Plasma Prism → Neutron Star; Neutron Star + Pulsar Prism → Singularity)
   (`x/data/scc/recipe/forging/lens_*.json`; `SkyObject.java`; `SccBalance.java`, `SkyValues`).
3. Craft/assemble a **Star Forge** (8 frames + 1–4 Focus Pylons) to forge seeds: Protostar Shell + 4
   Red Dwarf Ember → Red Dwarf Seed, then chain to Yellow/Blue seeds (`x/data/scc/recipe/star_forge.json`;
   `StarForgeBlockEntity.java`, `survey`; `forging/*seed*.json`).
4. Build a **Stellar Cradle** (8 frames + 4 coils), insert a seed; the network pays the ignition charge
   and the star produces FE/t until it dies or ends in a supernova. Add Neutronium (Blue Giant ages) or
   Sun Cores (Yellow Star extends) as needed; charge the 2,000,000 FE barrier to keep a Blue Giant
   supernova and get 2 Neutronium + a Pulsar; feed 4 Dark Matter to collapse the Pulsar into a black
   hole (`StellarCradleBlockEntity.java`, `tick*`; `scc_balance/star_class/*.json`).
5. Feed the black hole a diet filter (items/fluids) to get up to 40,000 FE/t (more with merges, ×1.25
   at new moon) and Chronon; or throw items into it from a terminal. Feed it or it evaporates after
   30 minutes (`StellarCradleBlockEntity.java`, `tickHole`, `feed`, `evaporate`; `HoleDumpPayload.java`).
6. Watch **conjunctions** for double yield, **meteor showers** for shooting stars and real meteors
   (Sky Harvesters catch meteors for ore + star matter; impact craters give Meteorite/Star Shards),
   use a **Star Chart** for forecasts and a **Sky Sensor** for redstone automation
   (`Conjunctions.java`; `Meteors.java`; `MeteorShowers.java`; `StarChartScreen.java`;
   `SkySensorBlockEntity.java`).

## 2. All star types

### 2.1 The five sky objects (`SkyObject.java`)

`SkyObject` has no separate “rarity” field; the condition is the lens tier needed and the yield
modifiers. “Size” is the half-extent used for sky sprites and target tolerance (section 3); for the
Singularity the sky renderer uses a separate 15 × 9.375 sprite (section 3.4). All colour values are
the exact decimal `color` constants from the enum, converted to hex.

| Name | Enum / id | Colour | Size | Polar distance | Phase | Drift | Altitude range | Height factor range | Orbit / peak | Yield condition | Base ticks/item | Output | Source |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Red Dwarf | `RED_DWARF` / `red_dwarf` | `#FF6A4E` | 5.0 | 13° | 0° | 0°/day | 32°–58° | 1.030–1.348 | 1.000 day | Basic lens (first object); no special bonus | 400 | `red_dwarf_ember` ×1 | `SkyObject.java`; `scc_balance/sky_object/red_dwarf.json` |
| Yellow Star | `YELLOW_STAR` / `yellow_star` | `#FFD24A` | 6.5 | 24° | 144° | +12°/day | 21°–69° | 0.858–1.434 | 0.968 day (360/372) | Needs Red Dwarf lens or better; day bonus ×1.5 when `dayTime%24000 < 12300` or `> 23850` | 600 | `sun_core` ×1 | `SkyObject.java`; `scc_balance/sky_object/yellow_star.json` |
| Blue Giant | `BLUE_GIANT` / `blue_giant` | `#6FA2FF` | 9.0 | 34° | 288° | −9°/day | 11°–79° | 0.691–1.482 | 1.026 days (360/351) | Needs Yellow Star lens or better; no special bonus | 900 | `blue_plasma` ×1 | `SkyObject.java`; `scc_balance/sky_object/blue_giant.json` |
| Neutron Star | `NEUTRON_STAR` / `neutron_star` | `#E6F4FF` | 3.5 | 27° | 196° | +30°/day | 18°–72° | 0.809–1.451 | 0.923 day (360/390) | Needs Blue Giant lens or better; full moon ×2; pulsing (double on alternate seconds, average unchanged) | 1,200 | `neutronium` ×1 | `SkyObject.java`; `scc_balance/sky_object/neutron_star.json` |
| Singularity | `SINGULARITY` / `singularity` | `#FFA850` | 11.0 | 43° | 70° | +3°/day | 2°–88° | 0.535–1.499 | 0.992 day (360/363) | Needs Neutron Star lens or better; new moon ×2; drawn as the 8-frame pixel black hole | 1,800 | `dark_matter` ×1 | `SkyObject.java`; `scc_balance/sky_object/singularity.json` |

Derived columns (altitude, height factor, orbit day length) are calculated from
`SkyObject.direction`, `heightFactor`, `orbitDegrees` and `turn`; the raw constants are in
`SkyObject.java`, enum constructor (`RED_DWARF(13.0, 0.0, 5.0F, 16738894, 0.0)` etc.). All hex colours
are `0xFF` + the six-digit conversion of those decimals. Conjunction ×2 applies on top of the row
conditions (`Conjunctions.java`, `factor`).

The Black Hole from the cradle is not a `SkyObject`; it is a `StellarCradleBlockEntity.Stage.BLACK_HOLE`
with colour `#FFAE58` (same decimal as `Stage.BLACK_HOLE`), produced from Pulsar + 4 Dark Matter, and
rendered with the `BlackHole` mesh (sections 1.6, 3.7). Its colour in the table below is the stage
colour (`StellarCradleBlockEntity.java`, `Stage`).

### 2.2 Lens tiers (`SccBalance.java`, `LensValues`; `x/data/scc/scc_balance/lens/*.json`; `LensItem.java`)

| Lens tier | Objects reached (in enum order) | Speed | FE/t (base) | Photons/t (base) | Item rarity | Forge cost / event / source |
|---|---|---|---|---|---|---|
| `basic` | 1: Red Dwarf | 1.0 | 40 | 50 | COMMON | Crafted from amethyst/glass/gold; `lens_basic.json` |
| `red_dwarf` | 2: + Yellow Star | 1.0 | 160 | 120 | COMMON | `lens_basic` + 2 `red_dwarf_ember`, 20,000 FE, normal; `forging/lens_red_dwarf.json` |
| `yellow_star` | 3: + Blue Giant | 1.0 | 500 | 300 | COMMON | `lens_red_dwarf` + 1 `solar_prism`, 80,000 FE, normal; `forging/lens_yellow_star.json` |
| `blue_giant` | 4: + Neutron Star | 1.0 | 1,500 | 600 | COMMON | `lens_yellow_star` + 1 `plasma_prism`, 320,000 FE, normal; `forging/lens_blue_giant.json` |
| `neutron_star` | 5: + Singularity | 1.0 | 4,000 | 1,000 | COMMON | `lens_blue_giant` + 2 `pulsar_prism`, 1,280,000 FE, supernova; `forging/lens_neutron_star.json` |
| `singularity` | 5: all five | 3.5 | 12,000 | 1,600 | EPIC | `lens_neutron_star` + 4 `horizon_prism`, 5,120,000 FE, collapse; `forging/lens_singularity.json` |

The energy per tick is multiplied by `harvestEnergy/100` (default 100) and by the harvester size factor
(1/3/9); the photon per tick is multiplied by the size factor (1/8/25) and by `photonOutput/100`
(default 100) (`LensItem.java`, `energyPerTickScaled`; `GreatHarvester.java`, `photonFactor`,
`energyFactor`; `Photons.java`, `rate`). Rarity is from `SccRegistry.java`, `LENSES` registration.

### 2.3 The stars grown in the Stellar Cradle (`StellarCradleBlockEntity.java`, `Stage`; `SccBalance.java`; `x/data/scc/scc_balance/star_class/*.json`)

| Class / stage | Colour | Seed | Ignite FE | Output | Lifetime | Special / fuel | End | Yield or next stage | Source |
|---|---|---|---|---|---|---|---|---|---|
| Red Dwarf (`RED_DWARF`) | `#D2483A` | `red_dwarf_seed` | 20,000 | 80 FE/t × `mult` | 1,440 min (24 h) | none (steady; ends quietly) | death → EMPTY | — | `scc_balance/star_class/red_dwarf.json`; `StarValues` |
| Yellow Star (`YELLOW_STAR`) | `#F0BE2C` | `yellow_star_seed` | 200,000 | 500 FE/t × `mult`; ×1.25 by day | 600 min (10 h) | Sun Core adds 30 min per `mult` items, up to base lifetime | death → EMPTY | — | `scc_balance/star_class/yellow_star.json`; `tickStar` |
| Blue Giant (`BLUE_GIANT`) | `#3F7DF2` | `blue_giant_seed` | 1,000,000 | 2,500 FE/t × `mult` | 180 min (3 h) | Neutronium ages it 30 min per `mult` items (earlier supernova) | SUPERNOVA (200 ticks) | Held: 2 Neutronium × `mult` + Pulsar; lost: empty, coils/obelisks broken, optional blast | `scc_balance/star_class/blue_giant.json`; `startSupernova`, `holdSupernova`, `loseSupernova` |
| Supernova (`SUPERNOVA`) | `#E6F4FF` | — | barrier 2,000,000 × `mult` | — | 200 ticks | barrier charge up to `max(1, barrierNeed/150)`/tick | held / lost | see above | `SUPERNOVA_TICKS`; `tickSupernova` |
| Pulsar (`PULSAR`) | `#D8EAF6` | from held Blue Giant supernova | — | `10,000 × spinFactor × moonBonus × 2 × mult` on 20 of every 40 ticks; full moon ×1.25; `spinFactor` 1.5→0.5 over 360 min | spin-down 360 min (6 h) | Neutronium subtracts 20 min spin per `mult` items; 4 Dark Matter × `mult` collapses | COLLAPSE (72 ticks) → BLACK_HOLE | 4 Dark Matter × `mult` consumed | `scc_balance/star_class/pulsar.json`; `tickPulsar` |
| Collapse (`COLLAPSE`) | `#FFAE58` | from Pulsar | — | — | 72 ticks | fixed animation/sound | BLACK_HOLE | — | `COLLAPSE_TICKS`; `tickCollapse` |
| Black Hole (`BLACK_HOLE`) | `#FFAE58` | from Collapse | — | `holeCap = (40,000 + merges × 10,000) × mult` FE/t; new moon ×1.25 | evaporates after 30 min without food (`clock()` ticks) | eats items/fluids from diet filter or terminal dump; max 1 merge by default; Chronon every 40 food items | evaporate → EMPTY | FE + Chronon | `scc_balance/star_class/black_hole.json`; `tickHole`, `feed`, `digestChronon` |

Other exact values from `SccBalance.java` defaults (all match the JSON files in `x/data/scc/scc_balance/star_class/`):
`yellowStarDayBonus = 1.25`; `yellowStarFuel = sun_core, 30 min`; `blueGiantBarrierFe = 2,000,000`;
`supernovaYield = neutronium, 2`; `blueGiantFuel = neutronium, 30 min`; `pulsarFePerTick = 10,000`;
`pulsarSpinDownMinutes = 360`; `pulsarFullMoonBonus = 1.25`; `pulsarFuel = neutronium, 20 min`;
`pulsarCollapse = dark_matter, 4`; `holeFePerItem = 20,000`; `holeFePerBucket = 20,000`;
`holeMaxFePerTick = 40,000`; `holeHawkingMinutes = 30`; `holeNewMoonBonus = 1.25`; `holeItemValues` empty.
`Stage` colours for non-star states: EMPTY `#63C8F0`, IGNITING `#FFFFFF` (`StellarCradleBlockEntity.java`,
`Stage`). The great cradles use `mult = 3` (5×5) and `mult = 6` (7×7) (`GreatCradleBlock.java`,
`multiplier`).

### 2.4 Network and machine tiers (`SccTier.java`; `x/data/scc/scc_balance/tier/*.json`)

These are the six SCC tiers used by storage, machines, stock, and the Star Forge recipe `tier` field.
Tier values can also be overridden by server config (`SccBalance.java`, `withConfig`).

| Tier | Id | Colour | Ticks/operation | Parallel jobs | Energy/t | Range bonus | Upgrade from previous | Source |
|---|---|---|---|---|---|---|---|---|
| Basic | `basic` | `#8A95A8` | 40 | 1 | 1,000 | 0 | crafted | `SccTier.java`; `tier/basic.json` |
| Red Dwarf | `red_dwarf` | `#D2483A` | 20 | 2 | 8,000 | 16 | `upgrade_basic_to_red_dwarf` (20k FE, normal) | `SccTier.java`; `tier/red_dwarf.json`; `forging/upgrade_basic_to_red_dwarf.json` |
| Yellow Star | `yellow_star` | `#F0BE2C` | 10 | 4 | 64,000 | 32 | `upgrade_red_dwarf_to_yellow_star` (80k, normal) | same |
| Blue Giant | `blue_giant` | `#3F7DF2` | 5 | 8 | 512,000 | 64 | `upgrade_yellow_star_to_blue_giant` (320k, normal) | same |
| Neutron Star | `neutron_star` | `#D8EAF6` | 2 | 16 | 0 (unlimited) | 128 | `upgrade_blue_giant_to_neutron_star` (1.28M, supernova) | same |
| Singularity | `singularity` | `#FFAE58` | 1 | 64 | 0 (unlimited) | 256 | `upgrade_neutron_star_to_singularity` (5.12M, collapse) | same |

`SccTier.color()` returns these exact ints; `TierValues.energyRate()` maps an energy rate of 0 to
`9007199254740991L` (2^53 - 1, treated as unlimited) (`SccBalance.java`, `TierValues.energyRate`).
Multiblock capacity: `GreatCrafterBlockEntity` computes
`units = size²`, `unitCapacity = parallelJobs`, and `fullCapacity = unitCapacity * units` when formed
(`GreatCrafterBlockEntity.java`, `units`, `unitCapacity`, `fullCapacity`); Big/Huge crafters are size 3
and 5 (`SccRegistry.java`, `BIG_CRAFTERS`, `HUGE_CRAFTERS`), using the `Multiblock` layout with a
`crafter_lattice` deck ring and `crafter_spire` corner pillars (`GreatCrafterBlock.java`, `isDeck`,
`isPillar`; `Multiblock.java`, `survey`, `pillarHeight`). Machine tier upgrades preserve block
state/settings and cost one upgrade stone per block, or `size²` stones for a multiblock core
(`TierUpgradeItem.java`, `useOn`).

### 2.5 Star Forge recipe events

| Event | Minimum duration (normal / quick) | Before end | Sounds | Particles / afterglow | Advancement | Source |
|---|---|---|---|---|---|---|
| `normal` | 40 / 24 ticks | — | `FORGE_COMPLETE` on finish; `FORGE_LASER` + `FORGE_CHARGE` on start | burst kind 2 (END_ROD 24); afterglow glow 10 ticks; no shockwave | `star_forge` | `StarForgeBlockEntity.java`, `minDuration`, `begin`, `finish`, `burst`; `StarForgeRenderer.java`, `renderAfterglow` |
| `supernova` | 72 / 44 ticks | 14 ticks: `FORGE_SUPERNOVA` | `FORGE_SUPERNOVA`; same start sounds | burst kind 3 (FLASH 1, END_ROD 80, EXPLOSION 1); 40-tick expanding shockwave (`SHOCKWAVE`), afterglow; charge glow intensifies white in last 14 ticks | `star_forge` + `supernova` | same; `StarForgeRenderer.java`, `renderCharge`, `renderAfterglow` |
| `collapse` | 72 / 44 ticks | 32 ticks: `FORGE_COLLAPSE` and black-hole collapse animation | `FORGE_COLLAPSE`; same start sounds | burst kind 4 (REVERSE_PORTAL 120, LARGE_SMOKE 40, SQUID_INK 20); 40-tick dark shockwave; `BlackHole` mesh/sprite in last 32 ticks | `star_forge` + `singularity` | same; `StarForgeBlockEntity.java`, `tickCharge`, `burst`; `StarForgeRenderer.java`, `renderCollapse` |

“Quick” applies when the previous finished reaction's `doneTick` is less than 200 ticks old
(`StarForgeBlockEntity.java`, `begin`). `StarBurstPayload` particle counts are those in
`StarBurstPayload.java`, `handle` (kinds 2, 3, 4); `StarForgeBlockEntity` sends kinds 2/3/4 in
`burst`, kind 1 when formed (`announceFormed`). `SccConfig.starAnimations` must be true on the client
for the particles/afterglow (`StarBurstPayload.java`, `handle`; `StarForgeRenderer.anim`).

### 2.6 Stellar Cradle stage colours

| Stage | Enum id | Colour | `live()`? | Source |
|---|---|---|---|---|
| Empty | `empty` | `#63C8F0` | false | `StellarCradleBlockEntity.java`, `Stage` |
| Igniting | `igniting` | `#FFFFFF` | true (`!= EMPTY`) | same |
| Red Dwarf | `red_dwarf` | `#D2483A` | true | same |
| Yellow Star | `yellow_star` | `#F0BE2C` | true | same |
| Blue Giant | `blue_giant` | `#3F7DF2` | true | same |
| Supernova | `supernova` | `#E6F4FF` | true | same |
| Pulsar | `pulsar` | `#D8EAF6` | true | same |
| Collapse | `collapse` | `#FFAE58` | true | same |
| Black Hole | `black_hole` | `#FFAE58` | true | same |

`Stage.live()` is `this != EMPTY`; `StellarCradleBlock.LIT` is set to `stage.live() && shownFormed`
(`StellarCradleBlockEntity.java`, `Stage.live`, `tick`).

### 2.7 Star Quarry tier stats

Values are the built-in `Stats` (config can override ticks/FE via `SccServerConfig.quarryTicks*` and
`quarryFe*`; `StarQuarryBlockEntity.java`, `builtInStats`, `stats`). `blocksPerSecond = 20 / ticks *
layers * columns`; `FE/t ≈ blocksPerSecond * fePerBlock / 20` before hardness/cards; the virtual tool is
iron (harvest 0), diamond (1) or netherite (2), with Fortune level `fortune` (`tool` method); `energyCap`
is the internal buffer (`capacity`, `energyIn`); `orbitalTicks` is the interval per orbital haul and
`orbital` FE is 250,000 (`OrbitalValues`; `orbitalFe`).

| Tier | maxSide | maxDepth | ticks | layers | columns | fortune | harvest | FE/block | energyCap | blocks/s | orbital ticks | Source |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Basic | 32 | 64 | 10 | 1 | 1 | 1 | 0 | 800 | 50,000 | 2 | 120 | `StarQuarryBlockEntity.java`, `builtInStats`; `scc_balance/orbital/ores.json` |
| Red Dwarf | 64 | 128 | 5 | 1 | 1 | 2 | 1 | 1,000 | 100,000 | 4 | 90 | same |
| Yellow Star | 128 | 192 | 2 | 1 | 1 | 3 | 1 | 1,200 | 250,000 | 10 | 60 | same |
| Blue Giant | 256 | 256 | 1 | 1 | 1 | 3 | 2 | 1,500 | 500,000 | 20 | 36 | same |
| Neutron Star | 512 | 384 | 1 | 2 | 1 | 4 | 2 | 2,000 | 1,000,000 | 40 | 24 | same |
| Singularity | 1,000 | 384 | 1 | 3 | 2 | 5 | 2 | 2,500 | 4,000,000 | 120 | 12 | same |

`StarQuarryRenderer.colour(tier)` uses a separate display colour set: Basic `#FFD27A`, Red Dwarf
`#FF6A4A`, Yellow Star `#F0BE2C`, Blue Giant `#5F9BFF`, Neutron Star `#D8EAF6`, Singularity `#B06CFF`
(`StarQuarryRenderer.java`, `colour`). The quarry's orbital loot tables and weighted worldgen rules are
in `x/data/scc/loot_table/quarry/orbital/*.json` and `x/data/scc/scc_balance/orbital/ores.json`
(`use_worldgen: true`, `fe_per_haul: 250000`, ticks 120/90/60/36/24/12, rarity exponents
1.0/0.95/0.9/0.85/0.8/0.75).

## 3. How the sky is drawn

### 3.1 Hook and render pass

The celestial sky is drawn by `StarSkyRenderer` (client only, `@EventBusSubscriber(modid = "scc",
value = Dist.CLIENT)`) on Forge/NeoForge's `RenderLevelStageEvent` when `event.getStage() ==
Stage.AFTER_SKY` (`StarSkyRenderer.java`, `onRenderLevel`). It draws only when all of these hold:

- the renderer has not failed before (`failed` is a sticky flag set by a caught `Throwable`);
- `SccConfig.get().skyObjects` is true (client config, default true);
- `Shaders.skyEffectsAllowed()` is true (`!Shaders.active() || SccConfig.skyWithShaders`, where
  `Shaders.active()` means an Iris/Oculus shader pack is in use; `Shaders.java`, `active`,
  `skyEffectsAllowed`);
- the client level is not null and `SkyHarvesterBlockEntity.skyWorld(level)` is true (`SkyObject` is
  only drawn in sky worlds, see 1.2);
- the camera is not inside a fluid (`FogType.NONE`).

`draw` is wrapped in `try { ... } catch (Throwable) { failed = true; ... } finally { depthMask(true);
enableCull(); defaultBlendFunc(); disableBlend(); setShaderColor(1,1,1,1); SccHitch.sky(...) }`; after a
failure the sky renderer stays off for the session (`StarSkyRenderer.java`, `onRenderLevel`). The rest of
the class changes GL state itself; there is no custom `RenderType` for the celestial sky. Because the
hook is `Stage.AFTER_SKY`, the vanilla sky (sun, moon, clouds, vanilla stars, horizon) has already been
drawn and this pass only layers the five objects and conjunction links on top; it does not replace the
vanilla sky (`StarSkyRenderer.java`, `onRenderLevel`; the stage constants come from the modern Forge/NeoForge
render-stage API).

**Draw calls:** `Sky.quad` and `beam` each create a `Tesselator` `BufferBuilder` in `Mode.QUADS` with
`DefaultVertexFormat.POSITION_TEX_COLOR`, add four vertices, call `build()` and
`BufferUploader.drawWithShader(...)`. Every flat/core/stretched/frame/beam layer is therefore a
separate small draw call, not one batched buffer (`StarSkyRenderer.java`, `Sky.quad`, `beam`, `upload`).
That is a known performance point to improve in a port.

### 3.2 View setup, distance, projection and visibility

`draw(RenderLevelStageEvent, ClientLevel)` (`StarSkyRenderer.java`, `draw`):

- `partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false)`.
- `turn = SkyObject.turn(level.getDayTime(), partialTick)` = `(dayTime + partialTick) / 24000`.
- `visibility = SkyObject.visibility(level, partialTick) * SccConfig.get().skyBrightnessFactor()`.
  If `visibility <= 0.01`, nothing is drawn. `skyBrightnessFactor` clamps the string config
  (`skyBrightness` in 100, 80, 60, 40, 20) to `0.2..1.0` (`SccConfig.java`, `skyBrightnessFactor`).
- `starAnimations = SccConfig.get().starAnimations` (default true).
- `night = min(1, level.getStarBrightness(partialTick) * 2) * (1 - level.getRainLevel(partialTick))`.
- `animationTime = starAnimations ? (level.getGameTime() % 240000L) + partialTick : 0.0`. This is
  the `time` used in all twinkle/frame/pulse formulas. If animations are off it is 0.
- `look = event.getCamera().getLookVector()` saved in a static field.
- `halfDiag = atan(sqrt(1 / proj.m00^2 + 1 / proj.m11^2))`: half the diagonal field of view; used by
  `Sky.inView`.
- A new `PoseStack` is multiplied by `event.getModelViewMatrix()`; its `.last().pose()` is
  `Matrix4f m` used for every vertex (the camera rotation, no camera translation). Geometry is placed
  at a fixed distance `DISTANCE = 100` from the camera in world-aligned directions, so it is parallel
  and moves with the camera correctly without a world translation (`StarSkyRenderer.java`, `draw`,
  `Sky` constructor; `DISTANCE` constant).
- The five entity directions use `SkyObject.direction(turn)`; the centre is `direction * 100`
  (`Sky` constructor). `basis(direction)` returns `right` and `top`: if `|dir.y| > 0.98`, the helper
  up vector is `(0,0,-1)`, else `(0,1,0)`; `right = up × dir` normalized, `top = dir × right`
  normalized (`StarSkyRenderer.java`, `basis`).
- `SkyObject.visibility(Level, float)` is:
  `t = level.getTimeOfDay(partialTick)`;
  `b = clamp(1 - (cos(t * 2π) * 2 + 0.25), 0, 1)`;
  `c = b * b * 0.5`;
  `result = (0.42 + min(1, c * 2) * 0.58) * (1 - level.getRainLevel(partialTick) * 0.6)`.
  Mathematically the first factor is in `[0.42, 1.0]`; after rain it is in `[0.168, 1.0]`
  (`SkyObject.java`, `visibility`). Note this is a star-visibility factor, not a daylight brightness;
  it is multiplied by the client config `skyBrightnessFactor` in `draw`.

Camera culling for the Singularity: `Sky.inView(radius)` compares the angle between
`center.normalize()` and `look` with `halfDiag + atan(radius * 1.3 / 100)`; for radius 15 this adds
about 11.0° (`StarSkyRenderer.java`, `inView`; used only by `drawSingularity`).

### 3.3 Per-object colour, alpha and animation formulas

These are the values passed into the quads (`StarSkyRenderer.java`, `draw`, `Sky` methods):

- `dirY = max(0, direction.y)`.
- `air = (1 - min(1, dirY * 2.2))^2` (stored as `Sky.air`). It is 0 at the zenith and 1 at/below the
  horizon.
- `twinkle = 1 + (0.04 + 0.16 * air) * sin(time * 0.31 + ordinal * 4.1) * sin(time * 0.173 + ordinal)`.
- `alpha = visibility * min(1, 0.55 + dirY * 1.6)` (0.55 at the horizon, 1 at the zenith) multiplied
  by `visibility` and later passed through `argb` which clamps `[0,1]` to 0..255.
- `faint(f) = alpha * f * (0.15 + 0.85 * night)`; this makes low-alpha layers fade more with
  star brightness/rain.
- `tint(color)` (used on every colour before `argb`): with `k = air * 0.55`,
  `r' = round(r + (255 - r) * k * 0.2)`, `g' = round(g * (1 - k * 0.35))`,
  `b' = round(b * (1 - k * 0.6))`. Near the horizon it warms red and removes green/blue.
- `StarFx.argb(color, a)` clamps `a` to `[0,1]`, rounds to 0..255 and replaces the alpha byte;
  `StarFx.mix(a,b,t)` linearly mixes RGB bytes (`StarFx.java`, `argb`, `mix`).

Blending: the pass starts with `enableBlend()`, `depthMask(false)`, `disableCull()`. `additive()` sets
`blendFunc(SRC_ALPHA, ONE)` and `normal()` sets `blendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA)`
(`StarSkyRenderer.java`, `additive`, `normal`, `draw`). All objects call `additive()` before their
layers; only the Singularity switches to `normal()` (`drawSingularity`). Conjunctions call `additive()`.
Depth test is left enabled, depth writes are off for the whole sky pass and restored in the `finally`
block.

Optional “harvester lit” overlay: before drawing each object, if `HarvesterClient.lit(object,
gameTime)` is true, an extra additive `GLOW` quad is drawn at `size * 2.8 * pulse` (or `size * 2.3 *
(0.9 + 0.1*pulse)` for the Singularity), colour `object.color`, alpha `alpha * 0.45` (0.3 for the
Singularity). `HarvesterClient.lit` returns true for 30 ticks after the client sees a beam bit for that
object; the pulse for the Singularity is `0.7 + 0.3 * sin(time * 0.15 + ordinal)`; the Singularity
overlay is skipped when a shader pack is active (`StarSkyRenderer.java`, `draw`;
`HarvesterClient.java`, `lit`, `tick`).

### 3.4 Geometry, frames and vertex counts

All geometry is `Mode.QUADS` with four vertices per quad; `flat`/`stretched`/`frame`/`core` each emit
exactly one quad (4 vertices). `Sky.quad(texture, center, right, top, halfW, halfH, rotation, u0, u1,
v0, v1, alpha, colour)` rotates the `right`/`top` basis by `rotation`:
`vx = right*cos(rot) + top*sin(rot)`, `vy = top*cos(rot) - right*sin(rot)`, and places the corners at
`center ± vx*halfW ± vy*halfH` (`StarSkyRenderer.java`, `Sky.quad`). The current texture is bound with
`RenderSystem.setShaderTexture(0, texture)`.

**Per-object layer schedule** (`StarSkyRenderer.java`, `draw`, `drawRedDwarf`, `drawYellowStar`,
`drawBlueGiant`, `drawPulsar`, `drawSingularity`, `drawConjunctions`, `spikes`, `beam`). “Quads” counts
one object without the optional lit overlay; each quad is 4 vertices. Textures are in
`x/assets/scc/textures/environment/` / `estrelas/texturas/`.

| Object | Layers and sizes (at distance 100) | Quads (vertices) | Animation / texture notes | Source |
|---|---|---|---|---|
| Red Dwarf | `GLOW` half-size `size*2.2`, colour `#FF4A28`, alpha `a*0.3`; core `sky_red_dwarf` half-size `size*twinkle`; optional flare | 2 (8) normally; 3 (12) during flare; +1 (4) if lit | `additive()`. Flare: 600-tick cycle (`time % 600 / 600 < 0.1`), pulse `sin(progress/0.1*π)`, angle `floor(time/600)*2.39996`, offset `size*0.62` in the right/top plane, `FLARE` half-size `size*0.34*(0.6+0.4*pulse)`, rotation `angle - π/2`, white, alpha `a*pulse` | `drawRedDwarf` |
| Yellow Star | `GLOW` half-size `size*2.6`, `#FFD24A`, `a*0.28`; `CORONA` half-size `size*1.55`, rotation `time*0.0012`, white, `faint(0.55)`; 2 `SPIKE` stretched quads half-size `size*2.6 × size*0.09`, colours `#FFF0C0`, `faint(0.45)`; core | 5 (20); +1 (4) if lit | Spike angles `0.785 + π*k/2` for k=0,1; spike length `size*2.6*(0.85 + 0.3*(twinkle-1)*3)`; `spikes()` | `drawYellowStar`, `spikes` |
| Blue Giant | `NEBULA` half-size `size*2.8`, rotation `time*3e-4`, white, `faint(0.3)`; `GLOW` half-size `size*2.3*pulse`, `#6FA2FF`, `a*0.32`; 3 `SPIKE` half-size `size*3.0 × size*0.09`, `#DDE8FF`, `faint(0.55)`; core | 6 (24); +1 (4) if lit | `pulse = 1 + 0.045*sin(time*2π/200)`; spikes at `0.26 + π*k/3`; core `size*pulse*twinkle` | `drawBlueGiant`, `spikes` |
| Neutron Star | `REMNANT` half-size `size*5.0`, rotation `-time*5e-4`, white, `faint(0.3)`; `GLOW` half-size `size*(2.0+0.25*p)`, `#CFE4FF`, `a*(0.4+0.12*p)`; 2 `SPIKE` half-size `size*2.2 × size*0.09`, white, `faint(0.26+0.08*p)`; core `size*(1+0.05*p)`; 2 `PULSAR` beam quads | 7 (28); +1 (4) if lit | `period = 40` ticks on full moon (`level.getMoonPhase()==0`) else 50; `p = smoothstep(0.5+0.5*sin(time/period*2π))`; beams at angle `time/(600 if full moon else 900)*2π + 0.6` and `+π`, length 18, end half-width 2, start 15% of that, colour `#E6F4FF`, `faint(0.45+0.12*p)`; beam quad from `center - side*0.15w` to `center + dir*18 ± side*w` | `drawPulsar`, `beam` |
| Singularity | `sky_black_hole_pixel` frame quad, half-size 15 × 9.375, **normal** blend | 1 (4); +1 (4) if lit and no shader pack | `inView(15)` check; `frame = (int)((long)(time/5.0) % 8)`; texture UV `u0=1,u1=0`, `v0=frame/8,v1=(frame+1)/8`; texture filter nearest, no mipmap; 48×240 texture = 48×30 × 8 vertical frames; colour white, alpha `a` | `drawSingularity` |
| Conjunction overlay (per active event) | `GLOW` flat half-size `R*2*pulse`, alpha `min(1, faint(0.75)*env)`, colour `mix(a.color,b.color,0.5)`; `GLOW` stretched `R*1.45 × R*0.55`, colour `#FFF3C8`, alpha `min(1, faint(1.0)*env*pulse)`; `GLOW` stretched `R*1.1 × R*0.22`, white, alpha `min(1, faint(0.9)*env)` | 3 (12) per event | `R = tan(separation/2)*100 + (a.size+b.size)*0.5`; `env` is `1 - |dayTime-peak|/6000` clamped, smooth-stepped `0.35 + 0.65*t²(3-2t)`; `pulse = 0.85 + 0.15*sin(time*0.08)`; stretched angle from the vector between the two directions (`atan2`) | `drawConjunctions` |

The core quad uses `sky_<id>` (32×128 = four 32×32 vertical frames), with frame index
`(int)((time / 7.0 + object.ordinal() * 3) % 4)`, `u 0..1`, `v frame/4..(frame+1)/4`
(`StarSkyRenderer.java`, `Sky.core`, static `TEXTURES`). The missing `sky_singularity.png` is never
requested because `drawSingularity` does not call `core` (`TEXTURES` still maps all five IDs in the
static initializer, `StarSkyRenderer.java`, static block). The three large glow textures `GLOW`,
`NEBULA`, `REMNANT` are set to blurred/no-mipmap (`setFilter(true, false)`) before the loop;
`sky_black_hole_pixel` is set nearest/no-mipmap (`setFilter(false, false)`) in `drawSingularity`.

Totals per frame with no overlays: Red 2 + Yellow 5 + Blue 6 + Neutron 7 + Singularity 1 = **21 quads
= 84 vertices**; with a flare +1 quad (in the first 10% of each 600-tick cycle) = 88 vertices; with
the lit overlay on every object +5 quads (4 normal + 1 Singularity if no shader pack) = 104 vertices;
each active conjunction adds 12 vertices. `HarvesterClient.lit` also causes 30-tick fading, not part
of the sky geometry itself.

The texture asset set used by the celestial sky (`x/assets/scc/textures/environment/` and
`estrelas/texturas/`):

| Texture | Size | Use | `*.mcmeta` |
|---|---|---|---|
| `sky_red_dwarf.png`, `sky_yellow_star.png`, `sky_blue_giant.png`, `sky_neutron_star.png` | 32×128 each | 4-frame core strips | none |
| `sky_black_hole_pixel.png` | 48×240 | 8-frame Singularity sprite (48×30 per frame) | blur false, clamp true |
| `sky_glow.png`, `sky_nebula.png`, `sky_remnant.png` | 128×128 | additive glow layers | none |
| `sky_corona.png` | 64×64 | Yellow Star corona | none |
| `sky_flare.png` | 16×16 | Red Dwarf flare | none |
| `sky_spike.png` | 64×4 | Yellow/Blue/Neutron spikes | none |
| `sky_pulsar_beam.png` | 16×64 | Neutron beams | none |
| `sky_black_hole.png` | 256×4096 | 32-frame world black-hole fallback (256×128 per frame) | blur true, clamp true |
| `sky_black_hole_disk.png` | 2048×320 | `BlackHole` lensed disk/ring texture | none |
| `black_hole_mesh.bin` | 153,432 bytes | `BlackHole` mesh data | — |
| `sky_black_hole_icon.png` | 16×10 | UI icon in `SkyMap` | none |

(`file`/dimensions and `sky_*.png.mcmeta` in `estrelas/texturas/`; uses in `StarSkyRenderer.java`,
`BlackHole.java`, `SkyMap.java`.)

What is **texture** vs **calculated**: every layer listed above is a textured quad; there is no
procedural star dome or full-screen starfield. The positions (`SkyObject.direction`), sizes, rotations,
colour tints, alpha, frames, twinkle, flare timing, pulsar pulse and conjunction pulses are all
calculated from `dayTime`, `gameTime`, partial tick and the enum constants. The only generated
background is whatever vanilla sky the renderer does not draw (it draws only the five objects and
conjunctions; the rest of the sky is vanilla/other mods — see 5). In particular, the ~100 vertices are
the *objects*, not a background starfield; the “stars” are the four textured objects plus the
Singularity sprite (`StarSkyRenderer.java`, `draw`, all `draw*` methods).

### 3.5 Seeds and deterministic animation in the sky

- There is **no random seed** in `StarSkyRenderer`, `SkyObject`, `Conjunctions`, `BlackHole` or
  `VoxelHole` for the celestial sky: all positions and animations are closed-form functions of
  `gameTime`/`dayTime` and partial tick (`StarSkyRenderer.java`, `draw`; `SkyObject.java`, `turn`,
  `direction`; `BlackHole.java`, `emit`, `disk`).
- `animationTime` is `gameTime % 240000` (a 240,000-tick cycle = 200 minutes at 20 tps) plus partial
  tick; with animations disabled it is 0 (`StarSkyRenderer.java`, `draw`). `StarFx.wrap(double)` is
  `time % 720000` for the world-space effects (`StarFx.java`, `wrap`).
- `VoxelHole.build()` uses a fixed `new Random(1337L)` and builds its rings once client-side; it does
  not depend on `gameTime` for layout (`VoxelHole.java`, `build`).
- Shooting stars use a deterministic hash per 6-tick slot (`ShootingStars.java`, `streak`; section
  3.7), not a synced random seed.
- There is no per-frame randomness in the celestial pass; `RenderSystem` state and texture filtering
  are the mutable global inputs (`StarSkyRenderer.java`, `draw`).

### 3.6 The black hole in the world: ring, bending, Doppler and LOD

There are two different black-hole renderers:

1. `BlackHole` — used by the Star Forge collapse and the Stellar Cradle black hole stage; this is the
   one with a lensed ring and “bending”.
2. `VoxelHole` — a voxel/block-sprite black hole hovering over a Singularity **Star Quarry**; it has
   no gravitational bending. (A third, the sky **Singularity**, is the 8-frame pixel sprite in 3.4.)

#### 3.6.1 `BlackHole` assets and mesh

- Texture `TEXTURE = scc:textures/environment/sky_black_hole_disk.png` (2048×320), mesh
  `MESH = scc:textures/environment/black_hole_mesh.bin` (153,432 bytes) (`BlackHole.java`, constants).
- `BlackHole.ready()` lazily loads the mesh and registers a `MipTexture` for the texture; on any
  exception it sets `failed = true` and `drawWorld` then returns false so callers fall back to the
  sprite (`BlackHole.java`, `ready`, `drawWorld`).
- `MipTexture` reads the PNG (via `NativeImage.read`), builds four manual mip levels by halving with
  2×2 alpha-weighted averaging (`half()`), calls `TextureUtil.prepareImage(id, 4, width, height)` and
  uploads levels 0..4; it sets `GL_TEXTURE_WRAP_S = GL_REPEAT` and `GL_TEXTURE_WRAP_T =
  GL_CLAMP_TO_EDGE` (`BlackHole.java`, `MipTexture.load`, `half`). The texture is sampled as
  `sky_black_hole_disk.png`; `StarFx.Types.hole` uses blur and mipmap (`TextureStateShard(var0, true,
  true)`) (`StarFx.java`, `Types.hole`).
- `Mesh.load` header (verified by reading the binary with the same fields as the loader): magic
  `1212302163` (`0x48424353`), version `2`, `xHalf = 24`, `bCrit = 5.19615`, 37 radii from `3` to `20`,
  `ringSub = 3` (12 ring bands), header integers `256` and `320` (256 disk-gradient rows out of
  320 texture rows), `lensB = 10`,
  `uMargin = 0.02`, Doppler `white = 1.25`, Doppler exponents `1.1, 1.6, 2.2`, and two images of 252
  spokes each (`BlackHole.java`, `Mesh.load`; `black_hole_mesh.bin`). `v[i]` is a logarithmic map of
  radius across 256 rows: `v = (log(radius/3) / log(20/3) * 255 + 0.5) / 320`; the remaining 64 rows
  (2 strips of 32) are used by the lens: `vShadow = (256 + 16)/320 = 0.85` and
  `vRing = (256 + 48)/320 = 0.95`. `ringSub = 3` gives 12 bands; each band has angular speed
  `(sqrt(r_inner*r_outer) / sqrt(r[33]*r[36]))^-1.2`, from 8.06 (inner band) down to 1.0 (outer band)
  in the mesh's time units (`BlackHole.java`, `Mesh.load`, `Mesh.speed`; values computed from the
  binary).
- In the shipped binary both images have 252 fully valid spokes (no `NaN` in the file; the loader
  still checks for NaN to skip bad quads). Image 0 (`images[0]`) has `b` from 0.418 to 21.079 and raw
  Doppler values 0.418..1.317; image 1 (`images[1]`) has `b` from 5.102 to 9.542 and raw values
  0.411..1.393 (`black_hole_mesh.bin`, parsed with the `Mesh.load` layout). `bCrit = 5.19615` lies
  between radii 5.08 and 5.36; `bCrit = 3√3` is a likely physical origin (GUESS; no generator or
  comment is in the material).
- `Mesh.load` converts each raw Doppler value to an RGB tint: `v = clamp(raw / white, 0.05, 1.0)` and
  each channel is `round(255 * v^exponent)` with exponents `(1.1, 1.6, 2.2)` (`BlackHole.java`,
  `Mesh.doppler`). `tint(...)` multiplies those RGB bytes by the per-band pulse and the global alpha
  byte (`BlackHole.java`, `tint`).

#### 3.6.2 `emit`, lens and disk

`drawWorld(PoseStack, MultiBufferSource, Vec3 pos, float half, double time, double gameTime, float
alpha)` first checks `!Shaders.active() && ready()`; it computes `lod(pxPerHalf(half, distance))`,
pushes a pose, translates to `pos`, multiplies by the camera rotation (`StarFx.camera().rotation()`)
and a fixed `Axis.ZP.rotation(0.14F)`, calls `WORLD.begin(buffer(StarFx.hole()), pose, half)`, then
`emit(WORLD, time, gameTime, alpha, lod)` and pops (`BlackHole.java`, `drawWorld`). `pxPerHalf` is
`half / max(0.05, distance) * projection.m11 * windowHeight / 2`; `lod` thresholds: `>14 → 0`,
`>5 → 1`, else `2` (`pxPerHalf`, `lod`). `WorldSink.vertex(x,y,u,v,color)` transforms
`(x*half, y*half, 0)` by the pose and emits a `NEW_ENTITY` vertex with normal `(0,1,0)` transformed
by the pose, `OverlayTexture.NO_OVERLAY`, light `15728880`, and the supplied UV/color (`BlackHole.java`,
`WorldSink`). The mesh coordinates are normalized by `1/xHalf` before the sink (`disk`, `lens`), so
`half` is the world-space half-size multiplier of the 24-unit mesh.

`emit` (`BlackHole.java`, `emit`):

- Alpha byte is `round(clamp(alpha, 0, 1) * 255)`; if 0, nothing is emitted.
- Ring pulse `p = 0.9 + 0.1 * sin(gameTime * 2π / 160)`.
- `lens` segment count = `128 >> lod` (128/64/32); disk spoke step = `1 << lod` (every 1/2/4 spokes).
- Order: `lens(vShadow, alpha, white)` (inner shadow disc), `disk(images[1])` (behind the ring),
  `lens(vRing, alpha*p` grey), `disk(images[0])` (in front of the ring). So the ring lens disc is
  layered between the two disk images.

`lens(sink, mesh, vStrip, segments, color)` (`BlackHole.java`, `lens`):

- Radius normalized `lensB / xHalf = 10/24 = 0.41667`.
- For each segment i, angle `a = 2π*i/segments`, next angle `b`; emits four vertices (a QUAD with
  one degenerate triangle): `(0,0, uMargin, vStrip, color)`, `(cos a*r, sin a*r, 1-uMargin, vStrip,
  color)`, `(cos b*r, sin b*r, 1-uMargin, vStrip, color)`, `(0,0, uMargin, vStrip, color)`.
- The fan is a flat disc at z=0; its texture u spans `uMargin .. 1-uMargin` (0.02..0.98), so the
  bottom texture strip (`vShadow` or `vRing`) provides the radial shadow/ring gradient. Because
  `vShadow` and `vRing` use the same geometry radius `lensB`, the ring is the same apparent disc
  sampling a different texture row; `b` (bending) is not used for these two discs, it is used for the
  two upper images (`BlackHole.java`, `lens`, `disk`).

`disk(sink, mesh, image, time, gameTime, alpha, lod)` (`BlackHole.java`, `disk`):

- Loops over the 12 bands `band = 0..11` (inner/outer radius index `band*3` and `(band+1)*3`).
- Angular rotation offset `frac = time * speed[band] - floor(time * speed[band])`; each band's texture
  u is shifted by `frac`, wrapping across the seam using `image.wrap`
  (`u[0] + wrap` when the next spoke wraps to 0). Thus inner bands turn faster (Keplerian-like
  differential rotation), and the disk image scrolls tangentially.
- Per-band brightness pulse `0.92 + 0.08 * sin(gameTime * 2π / (80 + band*7) + band*2.1)`.
- For each spoke `spoke = 0, step, 2*step, ...` (step `1 << lod`), with
  `next = (spoke + step) mod 252`; reads the four `b` values `b[spoke,inner], b[spoke,outer],
  b[next,inner], b[next,outer]` from the mesh (normalized by `1/xHalf`), skips the quad if any is
  `NaN`, and emits a quad whose vertices are at radius `b` in the direction `cos/sin[spoke]`, UV
  `u = image.u[spoke] - frac`, `v = mesh.v[ring]`, tinted by `tint(image, spoke, ring, pulse,
  alpha)`.
- This `b[spoke, ring]` table is the “bending”: the mesh stores a precomputed radial displacement
  per spoke and ring, so the disk is not a flat annulus. Image 1's `b` range 5.10..9.54 makes a
  squeezed secondary image near `bCrit`; image 0 spans 0.42..21.08. **GUESS:** image 1 is the
  lensed far-side/secondary image and image 0 is the primary disk, but the code only calls them
  `images[1]` (drawn before the ring) and `images[0]` (after the ring); no documentation is in the
  material.
- Per-spoke/per-band `tint` multiplies the precomputed Doppler RGB by the pulse and puts the global
  alpha byte on top; the two sides of the disk therefore get different red/blue Doppler brightness
  (`BlackHole.java`, `tint`, `Mesh.doppler`).

**Vertex counts for one `emit`** (from the formulas; 4 vertices per quad/segment):

| LOD | Lens segments per lens (`128 >> lod`) | Vertices, two lenses | Disk spoke step (`1 << lod`) | Quads per image (`(252/step)*12`, 252 wraps) | Vertices, two images | Total vertices |
|---|---|---|---|---|---|---|
| 0 (far) | 128 | 2 × 128 × 4 = 1,024 | 1 | 252 × 12 = 3,024 | 2 × 3,024 × 4 = 24,192 | 25,216 |
| 1 | 64 | 2 × 64 × 4 = 512 | 2 | 126 × 12 = 1,512 | 2 × 1,512 × 4 = 12,096 | 12,608 |
| 2 (near) | 32 | 2 × 32 × 4 = 256 | 4 | 63 × 12 = 756 | 2 × 756 × 4 = 6,048 | 6,304 |

(`BlackHole.java`, `emit`, `lens`, `disk`; step arithmetic for 252 spokes wraps the last partial
group to spoke 0.)

#### 3.6.3 Fallback sprite and callers

- `StarFx.hole()` creates RenderType `scc_black_hole` (`NEW_ENTITY`, QUADS, `RENDERTYPE_EYES_SHADER`,
  texture `BlackHole.TEXTURE` with blur/mipmap, `TRANSLUCENT_TRANSPARENCY`, `NO_CULL`,
  `COLOR_WRITE`; no depth write) (`StarFx.java`, `Types.hole`).
- Fallback `StarForgeRenderer.hole` draws `sky_black_hole.png` as a billboard with the dark
  RenderType (`StarFx.BLACK_HOLE` = `textures/environment/sky_black_hole.png`, 256×4096 = 32 frames
  of 256×128), half-size `var3` × `var3/2`, rotation `0.14`, UV `v` from `frame/32` to
  `(frame+1)/32`; in `renderCollapse` it cross-fades frame `f` and `f+1` when animations are on
  (`StarForgeRenderer.java`, `hole`, `renderCollapse`; `StarFx.java`, `BLACK_HOLE`, `dark`).
- Star Forge collapse: `StarForgeRenderer.renderCollapse` receives `progress` (remaining/32 in
  `renderCharge` or `1 - remaining/32` in the dev path), computes `var8 = 1 - progress`, radius
  `var12 = var8 < 0.85 ? 0.35 + 0.75*var8 : 0.99*(1 - (var8 - 0.85)/0.15)` (grows to 0.99 then shrinks
  to 0), animation time `var16 = anim ? var14*0.1 + var14*var14/32 : 0` with `var14 = var8*32`;
  calls `BlackHole.drawWorld` and otherwise draws the fallback sprite (`StarForgeRenderer.java`,
  `renderCollapse`; called from `renderCharge` when `duration - elapsed < 32`). It is also reused for
  the Cradle `COLLAPSE` stage (`StellarCradleRenderer.java`, `render`).
- Stellar Cradle black hole: `StellarCradleRenderer.renderHole` computes
  `half = (1.55 + 0.45*lifePermille) * (merged ? 1.2 : 1) * (1 + (scale-1)*0.75)` (where `scale` is
  1.0/1.7/2.3 for size 3/5/7), `time = anim ? gameTime*0.35 : 0` (for the fallback frame) and passes
  `BlackHole.drawWorld(pose, buffer, focus, half, anim ? gameTime/600.0 : 0, anim ? gameTime : 0,
  alpha)`; on failure it draws `StarForgeRenderer.hole` with frame `floor(time) % 32` and a cross-fade
  (`StellarCradleRenderer.java`, `renderHole`, `scaleOf`, `focusY`). While `dying`, the glow alpha
  flickers (`0.7 + 0.3*|sin(gameTime*0.6)|`); a glow billboard behind the hole uses colour
  `#FFAE58` and alpha `0.45` while eating or `0.2` otherwise.

#### 3.6.4 `VoxelHole` (Singularity Star Quarry)

`VoxelHole.draw` is called by `StarQuarryRenderer.drawHole` for a Singularity quarry (`StarQuarryRenderer.java`,
`render`, `drawHole`). It is built once by `VoxelHole.build()` with `new Random(1337L)`:

- Core: an 11×11×11 grid of voxels with `x²+y²+z² <= 29.7025` (a sphere of radius ≈5.45 in voxel units);
  each exposed voxel picks one of four dark core colours (`#0B0812`, `#100B1A`, `#07050C`, `#140D22`,
  `CORE` constants) and all its exposed faces use that colour. Following `build()`: 691 solid voxels
  and 582 exposed faces (2,328 vertices). Voxel size is `0.13` world units; the core rotates around Y
  by `time * 0.004` (`VoxelHole.java`, `build`, `core`, `draw`).
- Disk: 7 rings `k = 0..6`, radius `1.05 + 0.2k`, voxel size `0.13 + 0.008k`, angular speed
  `0.06981317007977318 * (radius/1.05)^-1.5` rad/tick, slot count `round(2πr / (size*1.45))`; 18% of
  slots are omitted; each kept slot gets angle jitter ±0.3 slot, lift `(randInt(5)-2)*0.25*size`,
  colour from `DISK` palette index `clamp(k + randInt(3) - 1, 0, 6)` (6% white), and rings k<5 have a
  14% chance of an extra voxel one size above/below in the next palette colour. `DISK` colours are
  `#FFF6E0`, `#FFE08A`, `#FFB347`, `#FF8A2A`, `#F0621E`, `#D8461C`, `#A83018`. Following `build()`:
  319 disk blocks (1,914 faces, 7,656 vertices). The disk is tilted by `Axis.ZP(0.16)` then
  `Axis.XP(0.44)` (`VoxelHole.java`, `build`, `ring`, `draw`).
- Two photon rings: A radius 0.86, size 0.055, speed 0.11, colour `#FFF3D0`; B radius 0.93, size
  0.05, speed -0.05, colour `#EAD8FF`; 10% gaps, 20% white; 61 and 73 blocks respectively (3,216
  vertices); B is rotated by X 90° relative to A (`VoxelHole.java`, `photon`, `draw`).
- Drawing: scale by `scale` argument (Star Quarry passes 1.0), visibility factor
  `0.35 + 0.65*clamp(alpha)`, face shading `SHADE = {0.8, 0.8, 1.0, 0.55, 0.68, 0.68}` for the six
  directions, disk rings pulse `0.88 + 0.12*sin(time*2π/(60 + 9k) + 1.7k)`, ring face brightness
  factors 1.0/0.55/0.8/0.68, plus two additive glow billboards at 2.9 (`#FF9A40`, alpha 0.3×) and 3.9
  (`#B06CFF`, alpha 0.22×). Total geometry following `build()` is about 13,200 vertices (582 core
  faces + 1,914 disk faces + 134 photon faces, all quads = 4 vertices), plus two billboards
  (`VoxelHole.java`, `draw`, `core`, `ring`, `face`, `shade`; counts are derived by following
  `build()` and are not constants in the code). `StarFx.voxel()` uses RenderType `scc_voxel`
  (`NEW_ENTITY`, QUADS, `RENDERTYPE_EYES_SHADER`, texture `StarFx.VOXEL` =
  `textures/effect/voxel.png`, `NO_TRANSPARENCY`, `NO_CULL`, `COLOR_DEPTH_WRITE`) so voxels write depth
  (`StarFx.java`, `voxel`, `Types.voxel`).

### 3.7 Other sky and world-space star visuals

- **Harvester beams** (`SkyHarvesterRenderer.java`, `render`, `renderBeams`, `far`): drawn only if the
  harvester is formed, has a lens, `beams != 0`, `!beamsHidden()`, and client `starAnimations` is on.
  For each bit in `beams`, direction = `SkyObject.direction(turn)`; base width
  `(0.07 + 0.09*heightFactor) * sizeFactor` (sizeFactor 1 single, 1.5 Big, 2.2 Huge); alpha base
  `min(1, 0.45 + 0.4*heightFactor) * (0.55 + 0.45*visibility)`. A Neutron Star beam is multiplied by
  `0.6 + 0.4*|sin(time*π/20)|^6` (pulsing). The beam runs from the lens (`lensHeight` 3.15/6.1/10.2)
  toward the object up to 256 blocks; a near ribbon covers lens→24 blocks and `far()` covers 24→256
  (only if `Shaders.skyEffectsAllowed()`). The Singularity uses a dark core ribbon (`#140A1E`) plus a
  thin coloured ribbon and a bent `far` path of 10 segments with lateral amplitude
  `7*(0.75 + 0.25*sin(time*0.05))`; other objects use a colour mixed 15% toward white plus a wide
  low-alpha ribbon. The lens has three gimbal rings and a rotating lens model; the tower has four
  arms that unfold in 30 ticks and orbiting glows (`SkyHarvesterRenderer.java`, `renderLens`,
  `renderTower`, `renderGimbal`). The render bounding box is expanded to include all beam endpoints
  and 10 (single) or 34 (large) block margin; `shouldRenderOffScreen` true and view distance 256
  (`SkyHarvesterRenderer.java`, `getRenderBoundingBox`, `getViewDistance`,
  `shouldRenderOffScreen`).
- **Great Harvester dish** (`GreatHarvesterRenderer.java`, `render`, `aim`, `dishTurn`, `mainBeam`):
  the dish aims at the weighted sum of directions of all objects with an active beam, weighted by
  `heightFactor`, smoothed 5% per tick; tilt is `min(30°, 0.55 * angleFromZenith)`; the dish is built
  from petal/strut/spire/crown/rim/corner models (LOD by camera distance ≤64/≤128/>128); `mainBeam`
  draws the lens-to-sky beam (14 or 24 block segment, plus 200-block extension with shader packs) and
  orbit rings/sparks/light shockwave on formation. Its bounding box covers the structure plus 222
  blocks vertically (`GreatHarvesterRenderer.java`, `structureBox`, `render`, `mainBeam`).
- **Star Forge and Cradle world effects** (`StarForgeRenderer.java`, `StellarCradleRenderer.java`,
  `CradleShow.java`, `StarFx.java`): these use `RenderType`s from `StarFx`: `glow` (additive
  `LIGHTNING_TRANSPARENCY` when no shader pack, otherwise vanilla `entityTranslucentEmissive`),
  `dark` (translucent), `voxel` (opaque depth-writing), `hole`, `depthMask`; all use the
  `RENDERTYPE_EYES_SHADER` with no cull and color-only write for additive types (`StarFx.java`,
  `glow`, `dark`, `Types`). Star Forge draws pylon arms, focus rings, arcs (random per 2-tick window
  seeded `(long)(time/2)*7919 + corner*104729 + k*31`), an item hovering above the core, upgrade
  orbs (overclock int `16752680` = `#FFA028`; regulator int `5298416` = `#50D8F0`),
  and the collapse/supernova afterglows (`StarForgeRenderer.java`, `renderCharge`, `arcs`,
  `renderUpgradeOrbs`, `renderAfterglow`). Stellar Cradle draws a star at
  `focusY = 2.55 + (buildSize-3)*0.35` with `GLOW`/`PLASMA` billboards, radii 0.36/0.55/0.85/0.22/0.7
  times 1.0/1.7/2.3 scale for size 3/5/7 (`StellarCradleRenderer.java`, `classRadius`, `scaleOf`,
  `renderStar`, `renderPulsar`, `renderHole`); the great cradle adds `CradleShow` field rings,
  plasma rings, crystals on the obelisks and 3–5 concentric shockwave discs (`CradleShow.java`,
  `render`). Its beams connect coils to the star when formed (`StellarCradleRenderer.java`,
  `renderBeams`). `StarFx.billboard`/`flat`/`ribbon` emit `NEW_ENTITY` quads with camera rotation;
  `ShaderDepth` collects bright (`alpha >= 140`) glow quads into a separate depth prepass when a
  shader pack is active (`StarFx.java`, `billboard`, `ribbon`; `ShaderDepth.java`, `active`, `strip`,
  `disc`, `onRenderLevel` — the details of that helper were not needed for the sky itself).
- **Shooting stars** (`ShootingStars.java`, `visible`, `onRenderLevel`, `draw`, `streak`): a
  client-only `AFTER_SKY` pass. Visible when `SccConfig.shootingStars`, `skyWorld(level)` and
  `MeteorShowers.active(level.getDayTime())`; brightness = `min(1, starBrightness*2)*(1-rain)` must
  be > 0.05. `time = gameTime + partial`; `slot = floor(time/6)`; it looks back 6 slots
  `slot-6..slot`; per slot it seeds Java `Random` with
  `slot * -7046029254386353131L ^ 25214903917L`; 55% of slots are emitted. A streak lives
  `14 + nextInt(14)` ticks starting at `slot*6 + nextInt(6)`; spawn direction elevation
  `25° + rand*55°`, azimuth random; a random rotation axis and 14°–36° rotation over the streak
  bend the path; start/end vectors are 10 blocks from the eye; alpha envelope
  `sin(π*progress) * brightness`; colour one of `#FFFFFF`, `#FFF0C8`, `#CFE4FF`, `#FFD0A0`; one
  `GLOW` ribbon (width 0.008 head, 0.14 tail) and one white 0.2 billboard head (`StarFx.ribbon`,
  `StarFx.billboard`, `StarFx.glow`).
- **Meteor renderer** (`MeteorRenderer.java`, `render`, `ribbon`, `halo`; `MeteorClient.java`, `tick`):
  uses vanilla `RenderType.lightning()` (colour-only, no texture) with two tail ribbons (length
  28 and 16.8 scaled by `max(1, distance/25)`, widths 2.6 and 1.1 scaled) in orange/cream, two
  camera-facing 10-segment halo fans (radii 4 and 2), a cyan catch-line ribbon when mode 1 and
  progress > 0.5, and the hot `meteorite` block model spinning/scaled 1.8 at the head. Client particles
  are spawned in `MeteorClient.tick`: 3 flame, 2 large smoke, 1/3 lava, plus an END_ROD trail along
  end-start when mode 1 and progress > 0.55. The entity itself is a `MeteorEntity` with synced
  `START`/`END`/`TIME`/`DURATION`/`MODE` (`MeteorEntity.java`, `defineSynchedData`, `setFlight`;
  section 4).

### 3.8 Shaders, line by line

There are two fragment shaders in `estrelas/assets/shaders/core/` (copies under
`x/assets/scc/shaders/core/`); both declare `#version 150`, which is OpenGL 3.2-style GLSL and must be
ported for 1.7.10 (section 5).

#### `sky_soft.fsh` and `sky_soft.json`

`sky_soft.fsh`:

```glsl
#version 150

// Wie Vanillas position_tex_color.fsh, aber ohne "if (color.a < 0.1) discard": am Himmel sind die
// meisten Schichten schwaecher als 0,1 und wurden sonst mit hartem, treppigem Rand abgeschnitten
// (siehe SkyShader.java). Verworfen wird nur, was wirklich nichts beitraegt.

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;
    if (color.a <= 0.0) {
        discard;
    }
    fragColor = color * ColorModulator;
}
```

Line by line:

- `#version 150` — GLSL 1.50 (OpenGL 3.2); the 1.7.10 port must use `#version 120` and `varying` /
  `gl_FragColor` / `texture2D` (or stay with fixed-function, which has no alpha cutoff at all).
- The comment says: like vanilla's `position_tex_color.fsh`, but without `if (color.a < 0.1) discard`;
  in the sky most layers are weaker than 0.1 and would otherwise be cut off with a hard, stair-stepped
  edge (see `SkyShader.java`); only what truly contributes nothing is discarded.
- `uniform sampler2D Sampler0;` — the bound layer texture.
- `uniform vec4 ColorModulator;` — vanilla's global colour/alpha multiplier uniform.
- `in vec2 texCoord0;` / `in vec4 vertexColor;` — interpolated UV and vertex colour (tint + alpha)
  from the `position_tex_color` vertex shader.
- `out vec4 fragColor;` — fragment output (in GLSL 1.20: `gl_FragColor`).
- `vec4 color = texture(Sampler0, texCoord0) * vertexColor;` — sample the texture and multiply by
  the vertex colour (this is where all sky alpha/tint comes from).
- `if (color.a <= 0.0) discard;` — only fully transparent fragments are discarded; alpha values below
  0.1 are kept (unlike vanilla's `position_tex_color`, which cuts at 0.1).
- `fragColor = color * ColorModulator;` — multiply by the global modulator.

`sky_soft.json`:

- `"vertex": "position_tex_color"` — reuses vanilla's vertex shader (format `POSITION_TEX_COLOR`).
- `"fragment": "scc:sky_soft"` — this fragment shader.
- `samplers`: `Sampler0`.
- `uniforms`: `ModelViewMat` (matrix4x4 identity default), `ProjMat` (matrix4x4 identity default),
  `ColorModulator` (float[4] `1,1,1,1`).
- Java side: `SkyShader.onRegister` (mod bus, `@EventBusSubscriber` with `Bus.MOD`) registers a
  `ShaderInstance` for `scc:sky_soft` with `DefaultVertexFormat.POSITION_TEX_COLOR`; if loading throws,
  `soft = null`; `SkyShader.get()` returns `soft` or falls back to
  `GameRenderer.getPositionTexColorShader()` (`SkyShader.java`, `onRegister`, `get`).
- `StarSkyRenderer.draw` chooses `GameRenderer.getPositionTexColorShader()` when `Shaders.active()`
  (an Iris/Oculus shader pack is running) and `SkyShader.get()` otherwise (`StarSkyRenderer.java`,
  `draw`). So the soft shader is used only when no external shader pack is active; with a shader pack
  the vanilla shader (with its alpha cutoff) is used and low-alpha sky layers may be clipped
  (observation from the code path; not tested here).

#### `wormhole_view.fsh` and `wormhole_view.json`

This shader is **not used by the star sky**. It belongs to the wormhole portal preview:
`WormholeViewClient.java` registers `scc:wormhole_view` (line 386) and creates render types named
`scc_wormhole_view_*` (line 419). It is documented here because it is one of the two supplied shaders.

```glsl
#version 150

// Wurmloch-Vorschau (1.4.1, siehe WormholeViewClient.java): die Flaeche im Portal zeigt das Bild der
// Zielseite, das vorher in ein eigenes, kleines Bild gezeichnet wurde - aus derselben Blickrichtung wie
// die Kamera. Darum wird hier nicht nach den Eck-Koordinaten der Flaeche gelesen, sondern nach der Stelle
// auf dem Bildschirm (gl_FragCoord): so passt das Bild an jeder Stelle genau hinter das Portal, auch
// schraeg von der Seite (Parallaxe wie bei einem echten Fenster).
//
// MaskMode 0 = runde Scheibe im Tunnel (weicher Rand, der Strudel bleibt aussen sichtbar),
// MaskMode 1 = Riss der Remote (Form aus der Deckung des Riss-Bildes in Sampler1).

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

uniform vec4 ColorModulator;
uniform vec2 ScreenSize;
uniform float MaskMode;
uniform float Ripple;

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    float mask;
    vec2 wobble = vec2(0.0);
    if (MaskMode < 0.5) {
        vec2 d = texCoord0 * 2.0 - 1.0;
        float r = length(d);
        mask = 1.0 - smoothstep(0.5, 0.97, r);
        // Zum Rand hin kraeuselt sich das Bild ein wenig - der Strudel zieht daran.
        float edge = smoothstep(0.35, 1.0, r);
        // Ripple ist die Zeit in Sekunden, 0 = still (Sternenanimationen aus).
        wobble = d * edge * 0.010 * sin(r * 22.0 - Ripple * 3.0) * step(0.0001, Ripple);
    } else {
        mask = texture(Sampler1, texCoord0).a;
    }
    vec2 uv = gl_FragCoord.xy / ScreenSize + wobble;
    vec3 view = texture(Sampler0, uv).rgb;
    vec4 color = vec4(view, 1.0) * vertexColor * ColorModulator;
    color.a *= mask;
    if (color.a <= 0.002) {
        discard;
    }
    fragColor = color;
}
```

Line by line:

- `#version 150` — same GLSL 1.50 caveat.
- Comment: wormhole preview (1.4.1, see `WormholeViewClient.java`): the portal surface shows the
  destination image previously drawn into its own small image from the same camera view; therefore
  it samples by screen position `gl_FragCoord` rather than surface corner coordinates, so the image
  sits behind the portal at any angle (parallax like a real window).
- `MaskMode 0` = round disc in the tunnel (soft edge, vortex remains visible outside); `MaskMode 1` =
  remote rift shape taken from the alpha of the rift image in `Sampler1`.
- `Sampler0` destination image; `Sampler1` rift mask; `ColorModulator`, `ScreenSize`, `MaskMode`,
  `Ripple` uniforms; `texCoord0`/`vertexColor` inputs.
- `float mask; vec2 wobble = vec2(0.0);` — initialise mask and distortion offset.
- `if (MaskMode < 0.5)`:
  - `d = texCoord0*2 - 1`: local centred coordinates; `r = length(d)`.
  - `mask = 1 - smoothstep(0.5, 0.97, r)`: opaque disc inside radius 0.5 fading to 0 at 0.97.
  - `edge = smoothstep(0.35, 1.0, r)`: distortion starts around r=0.35, full near rim.
  - `wobble = d * edge * 0.010 * sin(r*22 - Ripple*3) * step(0.0001, Ripple)`: radial ripple
    (amplitude 0.01 UV) only when Ripple > 0; `Ripple` is time in seconds and 0 means still
    (“star animations off” per comment).
- `else mask = texture(Sampler1, texCoord0).a;` — sample rift alpha.
- `uv = gl_FragCoord.xy / ScreenSize + wobble;` — screen-space UV plus ripple.
- `vec3 view = texture(Sampler0, uv).rgb;` — destination colour.
- `vec4 color = vec4(view, 1.0) * vertexColor * ColorModulator;` — apply vertex/modulator colour.
- `color.a *= mask; if (color.a <= 0.002) discard;` — apply mask and discard nearly invisible pixels.
- `fragColor = color;` — output.

`wormhole_view.json` uses the same `position_tex_color` vertex shader, fragment `scc:wormhole_view`,
samplers `Sampler0`/`Sampler1`, and uniforms `ModelViewMat`, `ProjMat`, `ColorModulator`,
`ScreenSize` (default `1,1`), `MaskMode` (default `0`), `Ripple` (default `0`)
(`estrelas/assets/shaders/core/wormhole_view.json`; registration and use in `WormholeViewClient.java`,
lines 386 and 419).

## 4. How server and client agree

There is **no custom sky seed, sky time packet, or per-object state sent from the server**. The sky is
a pure function of shared world state and constants. The important agreements are:

### 4.1 Time, angle and formulas

- Both sides call `SkyObject.turn(level.getDayTime(), partialTick)` and `SkyObject.direction(turn)` from
  the same enum constants and formulas (`SkyObject.java`, `turn`, `direction`; `StarSkyRenderer.java`,
  `draw`; `SkyHarvesterBlockEntity.java`, `tick`; `Photons.java`, `skyFactor`). The server also uses
  `level.getDayTime()` directly in `bonus(level)`, `Conjunctions.factor`, `SkySensorBlockEntity`, and
  `Photons` (`SkyObject.java`, `bonus(Level)`; `Conjunctions.java`, `factor`;
  `SkySensorBlockEntity.java`, `evaluate`; `Photons.java`, `skyFactor`).
- The material contains no packet that sets a sky clock: `getDayTime()` is read from the level on each
  side (vanilla world time). `SkyEvents` reads `server.overworld().getDayTime()` for conjunction
  announcements and `/scc sky conjunction` sets `dayTime` on **all** levels to the event peak
  (`SkyEvents.java`, `onServerTick`, `jump`). `MeteorShowers` does the same for `/scc sky shower jump`
  (`MeteorShowers.java`, `jump`). The client's world time is therefore the usual vanilla-synced level
  time; no SCC-specific time packet exists (not in the material: any custom time sync).
- Moon phase is computed from the same `dayTime`: `SkyObject.moonPhase(dayTime) = ((dayTime / 24000) %
  8 + 8) % 8` (`SkyObject.java`, `moonPhase`). The server uses the same formula in
  `SkyObject.bonus(Level)` via `level.getMoonPhase()` (and in `SkyObject.bonus(long)` directly);
  `StellarCradleBlockEntity` uses `level.getMoonPhase() == 0/4` for Pulsar/black-hole
  (`tickPulsar`, `tickHole`), and `MeteorShowers`/`SkySensor` use the same day-number math.
- `Conjunctions` (`pairs`, `nextOf`, `active`, `next`, `factor`) is shared server/client code and uses
  only `dayTime` plus `SccServerConfig.conjunctions`; the client receives the same `conjunctions` flag
  in `ServerConfigPayload` (section 4.2). The client draws active conjunctions from its local dayTime;
  the server adds their x2 factor to harvesting from its dayTime.
- Rain: the server pauses matter harvest when `level.isRainingAt(skyCheck)` (`SkyHarvesterBlockEntity`,
  `tick`); client visuals fade with `level.getRainLevel(partialTick)` in `visibility` and `night`
  (`SkyObject.java`, `visibility`; `StarSkyRenderer.java`, `draw`). Both are vanilla level weather
  state; the material has no SCC weather packet. Rain level is continuous (partial tick) on the client
  and a boolean check on the server, so visual alpha and server gating can differ by a tick/level
  detail, but not by data sent by SCC.
- Visibility/dimension: `SkyHarvesterBlockEntity.skyWorld(level)` uses the dimension type's
  `hasSkyLight`, `hasCeiling`, effects location and the `scc:sky_objects` dimension-type tag; the same
  code runs on client and server (`SkyHarvesterBlockEntity.java`, `skyWorld`; dimension type tag
  `x/data/scc/tags/dimension_type/sky_objects.json`). So the same dimension types show sky objects and
  are eligible for server announcements/harvesting.
- Partial tick: the client uses `partialTick` for smooth positions and animation; server tick logic
  uses whole ticks (`level.getDayTime()` and `gameTime`). `SkyObject.turn(long, float)` is used on both
  sides with 0 partial tick on the server.

### 4.2 Config sync

- Client-only config `SccConfig` is **not** sent by the server; it controls visual switches:
  `skyObjects` (default true), `skyBrightness` (default `"100"`, allowed 100/80/60/40/20),
  `skyWithShaders` (true), `starAnimations` (true), `starSounds` (true), `shootingStars` (true)
  (`SccConfig.java`, fields and `skyBrightnessFactor`). These only change what the local client draws
  or plays.
- Server config `SccServerConfig` is synced with `ServerConfigPayload`:
  `record ServerConfigPayload(boolean power, boolean requireController, int photonOutput, boolean
  conjunctions, Map<String, Long> values)`. `current()` puts `power`, `requireController`,
  `photonOutput`, `conjunctions` and every registered setting's value (long) into `values`.
  `handle` copies them into the client's `SccServerConfig` instance, calls `SccServerConfig.changed()`,
  invalidates guide data, and sends the client's order timeout / orbit-hide / enchanted-use state
  (`ServerConfigPayload.java`, `current`, `handle`; `SccServerConfig.java`, `settings`).
- Sending: `SccEvents.onPlayerJoin` sends `ServerConfigPayload.sendTo(player)` on `PlayerLoggedInEvent`;
  config reload commands send `ServerConfigPayload.sendToAll(server)` (`SccEvents.java`, `onPlayerJoin`;
  `SccCommands.java`, lines 395, 420, 432). Thus the client UI (`SkyHarvesterScreen`,
  `StarChartScreen`, `StarForgeScreen`, `StellarCradleScreen`, `SkySensor` etc.) reads the server's
  values when it computes forecasts/rates, while the server is authoritative for actual yields.
- The `SccServerConfig` defaults relevant to the sky are: `power=true`, `requireController=true`,
  `harvestSpeed=100`, `harvestEnergy=100`, `photonOutput=100`, `photonRange=16`, `conjunctions=true`,
  `skyHarvesterNoSky=false`, `skyHarvesterNoSkyCost=200`, `bigHarvesterPhotons=800`,
  `hugeHarvesterPhotons=2500`, `bigHarvesterMatter=400`, `hugeHarvesterMatter=1200`,
  `forgeEnergy=100`, `cradleSpeed=100`, `cradleRange=64`, `cradleHoleMerges=1`,
  `cradleHoleMergeBonus=10000`, `cradleFoodPerChronon=40`, `cradleBlast=false`, `meteors=true`,
  `meteorChance=12`, `meteorsAvoidClaims=true`, `meteorShowers=true`, `meteorShowerEvery=1`,
  `meteorShowerMeteors=4` (`SccServerConfig.java`, field declarations).

### 4.3 Block-entity state sync

`NetworkBlockEntity.sync()` (used by Sky Harvester, Star Forge, Stellar Cradle and Star Quarry; the
Sky Sensor is a plain `BlockEntity` with its own update packet, listed below) marks the block changed and calls
`level.sendBlockUpdated(pos, state, state, 2)` on the server; the client receives
`ClientboundBlockEntityDataPacket` from the inherited `getUpdatePacket()`. `getUpdateTag()` writes
`saveAdditional(...)` into the sync tag (`NetworkBlockEntity.java`, `sync`, `getUpdateTag`,
`getUpdatePacket`). The important sky payloads are:

| Block entity | What the update tag contains (beyond base `NetworkBlockEntity`) | Code |
|---|---|---|
| Sky Harvester | `Inventory`, per-object progress `P0..P4`, `Beams` bitmask, `Status`, `Drawing` (FE/t), `Photon` flag, `HideBeams`, `LensWait` (lens upgrade wait string), `Producing` (FE/t), `Share`, `Announced`, `Formed`, `FormedAt`, `MissMirrors`, `MissMasts`, `Overlap`, `MissAt` (first missing pos) | `SkyHarvesterBlockEntity.java`, `saveAdditional`, `loadAdditional`; inherited `getUpdateTag` |
| Star Forge | `Inventory`, `Upgrades`, `Phase`, `Start`, `Duration`, `Need`, `Have`, `Sets`, `Recipe` id, `Event`, `Tier`, `Done`, `DoneEvent`, `DoneTier`, `Pylons`, `Formed`, `FormedAt`, `Status`, `Permille`; `getUpdateTag()` removes `NetProc` | `StarForgeBlockEntity.java`, `saveAdditional`, `getUpdateTag` |
| Stellar Cradle | `Inventory`, `Stage`, `Target`, `IgniteNeed/Have`, `Age`, `Life`, `Spin`, `Hunger`, `Pool`, `Merges`, `HoleBorn`, `BarrierHave/Need`, `StageTicks`, `StageStart`, `EventTick`, `EventKind`, `SpeedRest`, `Buffer`, `Filter` (9 item ids), `Feeding`, `OrderFood`, `FoodNote`, `KeepSeed`, `KeepNote`, `Rate`, `Interference`, `Remain`, `LifePermille`, `SpinPercent`, `FeedRate`, `ChrononFood`, `ChrononReady`, `ChrononMin`, `Dying`, `Status`, `Formed`, `GcDecks`, `GcPillars`, `GcBlocked`, `FormedAt`; **plus a `Cfg` compound** with `SunCore`, `Neutronium`, `DarkMatter`, `Barrier`, `PerItem`, `PerBucket`, `HoleMax`, `Nova` so the client UI knows current balance numbers | `StellarCradleBlockEntity.java`, `saveAdditional`, `loadAdditional`, `getUpdateTag` |
| Sky Sensor | `SensorMode`, `SensorStar`, `SensorThreshold`, `SensorInvert`, `SensorAnalog`, `SensorAlt`; `getUpdateTag` = `saveWithoutMetadata`, explicit `getUpdatePacket` | `SkySensorBlockEntity.java`, `saveAdditional`, `loadAdditional`, `getUpdateTag`, `getUpdatePacket` |
| Meteor entity | Synced entity data: `START` Vector3, `END` Vector3, `TIME` long, `DURATION` int, `MODE` byte | `MeteorEntity.java`, `defineSynchedData`, `setFlight` |

Sky Harvester progress is updated and synced only when the status/beams change or when watched
(`SkyHarvesterBlockEntity.java`, `tick`: `if (var25 != this.beams || !var24.equals(this.status)) sync();
else if (var7 && this.watched()) sync();`). The client UI computes displayed percentages from the
synced progress + local time + synced server config; the server remains authoritative for delivery.

### 4.4 Packets (modern version)

The material uses NeoForge `CustomPacketPayload` records. The sky-relevant ones are:

- `StarBurstPayload(double x, double y, double z, int kind)` — server → players within 64 blocks
  (`PacketDistributor.sendToPlayersNear(..., 64.0, ...)`). Kinds: `HARVESTER_FORMED=0`,
  `FORGE_FORMED=1`, `FORGE_DONE=2`, `SUPERNOVA=3`, `COLLAPSE=4`. On the client, `handle` checks
  `SccConfig.starAnimations` and spawns particle groups around `(x,y,z)`: kind 0 24 END_ROD; kind 1
  60 ELECTRIC_SPARK + 30 END_ROD; kind 2 24 END_ROD; kind 3 FLASH 1 + END_ROD 80 + EXPLOSION 1; kind 4
  REVERSE_PORTAL 120 + LARGE_SMOKE 40 + SQUID_INK 20 (`StarBurstPayload.java`, `send`, `handle`,
  `emit`).
- `StarLogPayload(String log, String fresh)` — server → player when a milestone is recorded or on
  login. `log` is a comma-separated `milestoneId:day` map; `fresh` is the newly earned milestone id (or
  empty), and the client shows a toast if a fresh milestone is present (`StarLog.java`, `sync`,
  `record`; `StarLogPayload.java`, `handle`; `StarLogClient.java`, `receive`). `StarLogbookItem.use`
  opens `StarLogClient` / `StarLogScreen` on the client.
- `StarStatsPayload(String data)` — client requests stats with an empty payload; server answers with
  comma-separated `statId:value` strings (`StarStats.java`, `send`; `StarStatsPayload.java`, `request`,
  `answer`, `handle`; `StarLogClient.java`, `requestStats`, `receiveStats`). StarStats is stored in
  overworld SavedData `scc_star_stats` and includes `meteors`, `showers`, `forged` stats per player
  (`StarStats.java`, `ALL`, `add`, `data`).
- `SkySensorMenu` is a menu, not a packet: the server builds a `ContainerData` view over the block
  entity (mode/star/threshold/invert/signal/analog/altitude tenths), the client gets a
  `SimpleContainerData(7)` and the standard menu data-slot sync; button clicks call
  `SkySensorBlockEntity.setMode/setStar/setThreshold/setInvert`, which update and send a block update
  (`SkySensorMenu.java`, constructor, `clickMenuButton`; `SkySensorBlockEntity.java`, `changed`).
- `HoleDumpPayload(BlockPos pos, String key, long amount, int source)` — client → server for throwing
  items into the black hole from a terminal (source 0 network, 1 carried); it validates the open
  terminal, extracts items, calls `StellarCradleBlockEntity.devour`, sends `SccNotices`/`HoleInfoPayload`
  back (`HoleDumpPayload.java`, `handle`, `serve`; `HoleInfoPayload.java` not separately inspected).
- `LensUpgrade` uses `FuelOrders` / network inventory, not a dedicated sky packet; waiting state is
  saved in the harvester's `LensWait` tag and restored on load; the server tick polls every 20 ticks
  at phase 11 and expires after `WAIT_MS = 1,800,000` ms (`LensUpgrade.java`, `waitState`,
  `restoreWait`, `onServerTick`; `SkyHarvesterBlockEntity.java`, `saveAdditional`, `loadAdditional`).
- Commands (`/scc sky`, `/scc sky conjunction`, `/scc sky shower`, `/scc sky shower jump`,
  `/scc meteor [target]`) are server commands; notices use `SccNotices.say` and ordinary chat/overlay
  (`SkyEvents.java`, `onRegister`; `MeteorShowers.java`, `onRegister`; `Meteors.java`, `onCommands`).

### 4.5 Client-side-only data and determinism

- The celestial sky assets (textures, `black_hole_mesh.bin`, shaders) are loaded from the client
  resource manager; the server never sends them (`BlackHole.java`, `ready`, `Mesh.load`; `SkyShader.java`,
  `onRegister`).
- `BlackHole` and `VoxelHole` layouts/meshes are deterministic client-side data (`black_hole_mesh.bin`;
  `VoxelHole.java`, `build` with `Random(1337L)`); both sides only share the block entity state that
  selects stage/time/alpha (`StellarCradleBlockEntity`, `StarQuarryBlockEntity`, `StarForgeBlockEntity`).
- `StarSkyRenderer` reads only `ClientLevel` state (`getDayTime`, `getGameTime`, `getStarBrightness`,
  `getRainLevel`, `getTimeOfDay`, `getMoonPhase`) plus client config and `HarvesterClient.lit` timestamps
  derived from the synced `Beams` bitmask (`StarSkyRenderer.java`, `draw`, `drawPulsar`;
  `HarvesterClient.java`, `tick`, `lit`).
- `SpyglassSky` and `StarChartScreen` are client-only views of the same shared formulas plus synced
  config; `SpyglassSky` additionally checks local scoping/camera/fog and reads `SccConfig.skyObjects`
  and `Shaders.skyEffectsAllowed` (`SpyglassSky.java`, `target`, `render`; `StarChartScreen.java`,
  `sccRender`).
- `SkySensorBlockEntity` updates its redstone state on the server every 10 ticks but the formula uses
  `level.getDayTime()`; its block state `POWER` and `analog` are synchronized through the block update
  packet (`SkySensorBlockEntity.java`, `serverTick`, `update`, `changed`).
- Meteors are server-spawned entities and their flight is synchronized with `MeteorEntity` entity data;
  the target/path/callback is server-only and not saved (`MeteorEntity.java`, `setFlight`, `step`;
  `Meteors.java`, `launch`).

## 5. How to do it in Minecraft 1.7.10

This section is a porting plan, not a description of existing code in 1.7.10 (none is in the material).
Forge 1.7.10 is Java 8, OpenGL 2.1-class fixed-function rendering with optional GLSL 1.20, and has no
NeoForge APIs from the supplied source.

### 5.1 What changes at the API and renderer level

| Modern 1.7.3 source | Forge 1.7.10 counterpart / approach |
|---|---|
| `RenderLevelStageEvent` `Stage.AFTER_SKY` | `IRenderHandler` installed with `WorldProvider.setSkyRenderer(...)`; `IRenderHandler.render(float partialTicks, WorldClient world, Minecraft mc)`. `RenderGlobal.renderSky` calls the provider's sky renderer instead of vanilla sky when it is non-null. |
| `RenderWorldLastEvent` (already used conceptually for world effects) | Forge 1.7.10 has `RenderWorldLastEvent` on `MinecraftForge.EVENT_BUS`; it runs after world rendering. Use it for beams/meteors/VoxelHole, translating by the render manager camera position; use `IRenderHandler` for the celestial sky. |
| `PoseStack`, `Matrix4f`, JOML | `GL11` matrix stack and your own small vector/matrix helpers (`glPushMatrix`, `glTranslatef`, `glRotatef`, `glScalef`, `glPopMatrix`). `net.minecraft.util.Vec3` exists, but prefer primitive/cached math per frame. |
| `RenderSystem`, `BufferBuilder`, `BufferUploader`, `BufferSource`, `RenderType` | Direct `GL11` state (`glEnable(GL_BLEND)`, `glBlendFunc`, `glDepthMask`, `glDisable(GL_CULL_FACE)`, `glDisable(GL_FOG)`), `Minecraft.getMinecraft().getTextureManager().bindTexture(...)`, and `Tessellator.instance` (or display lists/VBOs). 1.7.10 `Tessellator` uses `startDrawingQuads`, `setColorRGBA_F`, `addVertexWithUV`, `draw`. |
| `ShaderInstance`, `RegisterShadersEvent`, `DefaultVertexFormat.POSITION_TEX_COLOR`, `#version 150` | `#version 120` GLSL with `varying`, `texture2D`, `gl_FragColor`, `gl_Vertex`, `gl_MultiTexCoord0`, `gl_Color`, `gl_ModelViewProjectionMatrix`; compile/link with LWJGL `GL20` (or vanilla `ShaderGroup`/Forge shader helper if preferred). Fixed-function first; it has no `color.a < 0.1` discard, so the `sky_soft` problem does not exist there. |
| `NativeImage`, `AbstractTexture`, `TextureManager.register`, `TextureUtil.prepareImage` | Load with Java `BufferedImage`/`ImageIO` or `TextureUtil.readBufferedImage`; upload with `GL11.glTexImage2D`; for mipmap, generate manually or `gluBuild2DMipmaps`. Use `TextureManager.bindTexture(ResourceLocation)` with `assets/scc/textures/environment/...`. |
| `BlockPos`, `Level`, `ServerLevel`, `ClientLevel` | `int x, y, z` (or a small immutable pos), `World`, `WorldServer`, `WorldClient`; `world.isRemote` decides side. |
| `BlockState`, `Block`, `Item`, `BlockEntity`, `BlockEntityRenderer`, `Entity` | 1.7.10 block/item IDs + metadata, `TileEntity`, `TileEntitySpecialRenderer` (or `ISimpleBlockRenderingHandler`), `Entity` with `DataWatcher` for synchronized fields. |
| `SccRegistry` `DeferredRegister` | `GameRegistry.registerBlock/registerItem`, block/item IDs, `TileEntity` registration, `SimpleNetworkWrapper`/`FMLEventChannel`. |
| JSON recipes and loot tables (`data/scc/...`) | 1.7.10 `IRecipe` (custom `star_forging` recipe), `ShapedOreRecipe`/`ShapelessOreRecipe`, `OreDictionary`, `WeightedRandom` loot / `Block.getDrops`, hard-coded or config-backed balance defaults instead of data packs. |
| NeoForge payload records (`StarBurstPayload`, `StarLogPayload`, `StarStatsPayload`, `HoleDumpPayload`, `ServerConfigPayload`) | `SimpleNetworkWrapper` or `FMLEventChannel` `IMessage`/`IMessageHandler`; keep the same fields and side handling. `ClientboundBlockEntityDataPacket` already exists in 1.7.10 for block-entity sync. |
| `Level.getDayTime()`, `getGameTime()`, `getTimeOfDay(partial)`, `getMoonPhase()` | 1.7.10 equivalents need verification per mapping: typically `World.getWorldTime()` (day time), `World.getTotalWorldTime()` (game time), `WorldProvider.calculateCelestialAngle(worldTime, partial)` for time-of-day, and `WorldProvider.getMoonPhase(worldTime)`/the same `dayTime/24000 % 8` formula. Use the formulas in 1.1/3.2/4.1 directly so both sides agree even if the helper names differ. |
| `WorldProvider` dimension-type tag (`scc:sky_objects`), `hasSkyLight/hasCeiling` | 1.7.10 `WorldProvider` fields/methods (`hasNoSky`, dimension id, `WorldProvider` subclass checks) plus a config whitelist of dimension IDs; there is no dimension-type tag in 1.7.10. The Overworld is dimension 0; do not assume all modded dimensions have no sky. |
| `SccConfig` (client) / `SccServerConfig` (server) | Forge `Configuration` files; sync the server values with a packet on login/reload as in 4.2, or read them from the server for UI. |
| `Capabilities.EnergyStorage`, `ItemStackHandler`, `IItemHandler`, NeoForge energy | 1.7.10 has no capabilities; use `IInventory`/`ISidedInventory`, and whichever energy API the 1.7.10 project targets (GTNH uses GT EU; the port may choose its own internal FE-like abstraction). The sky renderer does not need any of this. |

Key 1.7.10 rendering facts to plan around:

- `IRenderHandler` **replaces** vanilla sky. If you want to keep the vanilla sun, moon, clouds, horizon and
  void, you must either redraw equivalents yourself or add a narrow ASM/mixin-style hook after vanilla
  sky; the Forge-only `IRenderHandler` path does not layer on top of vanilla sky the way
  `Stage.AFTER_SKY` does in 1.7.3. This is the single biggest visual difference from the modern source.
- In the vanilla 1.7.10 sky pass the current model-view is the camera rotation (the camera is at the
  origin); follow that same convention as `StarSkyRenderer`: place sky geometry at
  `SkyObject.direction * 100` with no player-position translation, and restore every matrix/state
  change. If a custom background/dome needs an orthographic or identity projection, push and pop both
  matrices and restore them before returning.
- `RenderWorldLastEvent` is after terrain. For world-space effects (harvester beams, meteors,
  VoxelHole, Forge/Cradle FX) translate by `-RenderManager.instance.viewerPosX/Y/Z`, leave depth
  testing on, and write/clear depth deliberately. Do not try to draw the celestial sky there: it would
  be drawn over terrain or fail depth against far terrain.
- 1.7.10 has no `NativeImage`; for `black_hole_mesh.bin` read bytes with `ByteBuffer` and the same
  little-endian layout as `BlackHole.Mesh.load` (`BlackHole.java`, `Mesh.load`); for PNGs use
  `ImageIO`/`BufferedImage` and manual upload. The shipped `sky_black_hole.png` is 256×4096; check the
  GL maximum texture size on target machines and keep a smaller fallback if needed.
- `sky_black_hole_pixel.png` and `sky_black_hole.png` have `.mcmeta` files, but the modern code indexes
  frames manually with UV offsets; 1.7.10 `.mcmeta` animation is not required for these paths.
- GLSL 1.50 → 1.20 mapping for the two fragment shaders:
  - `in vec2 texCoord0; in vec4 vertexColor; out vec4 fragColor;` → `varying vec2 texCoord0; varying
    vec4 vertexColor;` and write to `gl_FragColor`.
  - `texture(Sampler0, texCoord0)` → `texture2D(Sampler0, texCoord0)`.
  - `gl_FragCoord`, `smoothstep`, `length`, `step`, `sin`, `clamp` are available in GLSL 1.20.
  - `ColorModulator`, `ScreenSize`, `MaskMode`, `Ripple` become uniforms set via `GL20.glUniform...`;
    `sky_soft.fsh` has no effect on the fixed-function path, so porting it is optional until a shader
    path exists.
- The 1.7.10 code must be Java 8 compatible; avoid records, sealed classes, pattern matching switch,
  `var`, `List.of`, etc. from the modern source (translate them to plain classes/arrays).

### 5.2 Small steps with a visible result

The order below keeps every step testable and puts the smallest visible sky first. Each step is a
working state; later steps only add to it.

#### Step 1 (first visible step, deliberately small): new sky with stars and one black hole

Goal: a self-contained client sky renderer that replaces the Overworld sky with a dark background, the
four star sprites and one Singularity/black-hole sprite. No shaders, no mesh bending, no blocks, no
server logic, no networking, no gameplay.

What to add:

1. Copy the five textures needed for this step into the 1.7.10 resource domain:
   `sky_red_dwarf.png`, `sky_yellow_star.png`, `sky_blue_giant.png`, `sky_neutron_star.png`,
   `sky_black_hole_pixel.png` (all from `estrelas/texturas/` / `x/assets/scc/textures/environment/`).
2. Port only the constants and `SkyObject.turn`/`direction`/`orbitDegrees` math (no registry, no
   blocks): `RED_DWARF(13,0,5,0)`, `YELLOW_STAR(24,144,6.5,12)`, `BLUE_GIANT(34,288,9,-9)`,
   `NEUTRON_STAR(27,196,3.5,30)`, `SINGULARITY(43,70,11,3)` (`SkyObject.java`, enum constants,
   `direction`). Both sides will need it later; keep it server/client neutral.
3. Implement `SccSkyRenderer implements IRenderHandler`:
   - `render(partialTicks, WorldClient world, Minecraft mc)`:
     - compute `long dayTime = world.getWorldTime()` (or the 1.7.10 equivalent; see 5.1) and
       `double turn = (dayTime + partialTicks) / 24000.0`;
     - set `GL11.glDisable(GL11.GL_FOG)`, `GL11.glDisable(GL11.GL_ALPHA_TEST)`,
       `GL11.glDisable(GL11.GL_CULL_FACE)`, `GL11.glDepthMask(false)`, `GL11.glEnable(GL11.GL_BLEND)`,
       `GL11.glEnable(GL11.GL_TEXTURE_2D)`; push matrix;
     - draw a simple dark navy background quad/dome (for example one quad in a pushed/popped
       orthographic projection, or a large camera-facing dome at the far end of the view) so the old
       sky is gone (in 1.7.10 the custom sky renderer replaces vanilla; without a background the
       clear colour/fog would show);
     - for each of the 4 star objects: get `direction(turn)`, compute the two tangent vectors `right`,
       `top` with the same `basis` rule as `StarSkyRenderer.basis`, bind `sky_<id>.png`, draw a
       camera-facing quad at `direction * 100` with half-size `object.size` (so Red 5, Yellow 6.5,
       Blue 9, Neutron 3.5), additive blend (`GL_SRC_ALPHA, GL_ONE`), white alpha 1.0, UV the first of
       the four vertical frames (u 0..1, v 0..0.25); optionally animate the frame index
       `(int)((gameTime/7 + ordinal*3) % 4)` as in `Sky.core`;
     - for the Singularity: compute its `direction(turn)`, if it is in front of the camera (or just
       always draw in step 1), bind `sky_black_hole_pixel.png`, draw a camera-facing quad at half-size
       15 × 9.375 with **normal** blend (`GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA`), frame
       `(int)((gameTime/5) % 8)`, UV `u 1..0`, `v frame/8..(frame+1)/8` (or a static frame 0 to be even
       smaller in step 1);
     - restore: pop matrix; `GL11.glDepthMask(true)`, `GL11.glEnable(GL11.GL_CULL_FACE)`,
       `GL11.glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)`, `GL11.glDisable(GL11.GL_BLEND)`,
       `GL11.glColor4f(1,1,1,1)`, enable alpha test/fog again.
   - Use `Tessellator` or immediate `GL11` quads for step 1; one `glBegin(GL11.GL_QUADS)` per sprite is
     enough. No GLSL, no `BlackHole` mesh, no `SkyShader` port.
4. Install it client-side only on `WorldEvent.Load` (Forge 1.7.10; verify event bus) when
   `event.world.isRemote` and the dimension is the Overworld (dimension 0):
   `event.world.provider.setSkyRenderer(new SccSkyRenderer())`. Add a client config toggle so turning
   it off restores vanilla sky (a boolean in `Configuration`; if the toggle is flipped, set the vanilla
   sky renderer back — for the Overworld, vanilla `WorldProvider`'s default `IRenderHandler` is null or
   its original value; save the previous handler before replacing it).
5. Keep it out of server code; no server changes are needed for this step.

Visible result: on entering the Overworld, the sky is a dark new sky with the four star sprites and
one black-hole sprite, each at the correct calculated position and moving through the day; the toggle
returns the vanilla sky. This proves the math, the GL state handling and the texture path before any
black-hole mesh or gameplay is involved. Known limitation of this step: vanilla sun, moon, clouds and
horizon are not drawn unless added; `StarSkyRenderer` in 1.7.3 is additive on top of vanilla sky, while
1.7.10 `IRenderHandler` replaces it.

#### Step 2: match the 1.7.3 celestial sky

Add all five object renderers, blending rules, animation and visibility:

- Port `visibility`, `air`, `twinkle`, `tint`, `faint`, `night`, `alpha`, and all per-object layers from
  sections 3.2–3.4 (`GLOW`, `CORONA`, `NEBULA`, `REMNANT`, `FLARE`, `SPIKE`, `PULSAR`).
- Add the four-frame core strips and 8-frame Singularity sprite; set texture filters
  (`GL_LINEAR`/`GL_NEAREST`, mipmap off) to match the modern `setFilter` calls.
- Add conjunction links and `Conjunctions` math (section 1.9); they need only dayTime and the shared
  server config flag.
- Add the optional `HarvesterClient.lit`-style glow (can be driven by a test flag first) and the
  client config switches `skyObjects`, `skyBrightness`, `skyWithShaders` if desired (shader detection
  in 1.7.10 is separate; see risks).
- Decide the vanilla-sky question: either redraw a simple sun/moon/cloud layer in `IRenderHandler`, or
  use an ASM/mixin hook to run after vanilla sky; keep the first path as the Forge-only baseline.
- Add a tiny debug key or config to freeze `animationTime` for comparison screenshots/tests.

Visible result: the overworld sky visually matches the 1.7.3 sky (five objects, glow, coronas, spikes,
pulsar beams, twinkle/horizon tint, conjunctions, 8-frame Singularity) with a client toggle. No
black-hole mesh or gameplay yet.

#### Step 3: black hole lensing, ring, Doppler and shader fallback

- Port `black_hole_mesh.bin` loading and `sky_black_hole_disk.png` mip upload (`BlackHole.java`,
  `Mesh.load`, `MipTexture`); implement `lens`, `disk`, `tint`, `emit`, LOD selection and `WorldSink`
  equivalent in 1.7.10 GL (billboarded at the target position, scaled by `half`).
- Use the existing `sky_black_hole.png` 32-frame sprite as fallback; implement the same LOD thresholds
  and segment/step counts (section 3.6) and the same `half`/`time` arguments.
- If a shader path is wanted, port `sky_soft.fsh` to GLSL 1.20 (`texture2D`, `gl_FragColor`,
  `varying`); in fixed-function the alpha-cutoff problem does not exist, so this is optional.
- Wire it first to a test block/entity or a debug key (a billboarded black hole at a fixed point in
  front of the player), then to a simple Star Forge/Cradle renderer if those blocks exist by then.
  Verify depth write off, color write state, billboard orientation, mip seam and ring layering.

Visible result: a black hole with its shadow disc, lensed ring, two disk images, Doppler brightness and
rotating bands is visible in world; the collapse animation grows/shrinks it and the fallback sprite
appears if the mesh/texture fails or a shader pack is active. Measure frame time at LOD 0/1/2.

#### Step 4: world/sky effects and entities

- Harvester beam rendering (ribbons from lens to the sky object, 256-block length, singular dark core
  and bent far path) using a test TileEntity or the real harvester when available; use
  `RenderWorldLastEvent` with camera translation.
- Great Harvester dish aiming/main beam, Stellar Cradle/Star Forge simplified TESRs or billboards,
  shockwave afterglows, `StarBurstPayload` particle bursts.
- `VoxelHole` above a Singularity Star Quarry (or a debug block) with its fixed `Random(1337L)` build
  and 13k-vertex geometry; consider a VBO/display list in 1.7.10.
- `ShootingStars` deterministic streak pass (client only, during `MeteorShowers.active`), and
  `MeteorRenderer` with the 1.7.10 `Entity`/`DataWatcher` equivalent.
- Sky Sensor/Star Chart/Spyglass UI can be ported as client-only screens at this point if desired.

Visible result: beams reach from a lens to the correct sky object; a black hole/star/supernova/collapse
can be seen at a test block; shooting stars appear on a new-moon night; meteors leave a trail and a
crater; a Singularity quarry has a voxel black hole. All are visual and can run with stub gameplay.

#### Step 5: gameplay, server and data

Split this into small sub-steps, each working in single player and on a dedicated server:

- 5a: balance defaults/config, `SkyObject`/lens item types, Sky Harvester block/TE/menu/form/status/tick,
  matter outputs, network/cable integration or a simplified energy/inventory interface, config sync.
  Visible result: place the harvester, insert a lens, watch progress, matter appears in output/network,
  statuses/beams match.
- 5b: Star Forge block/TE/multiblock/recipes (`IRecipe` or custom recipe), forge upgrades, events,
  results, tier upgrade stones, seeds, prisms, lenses, star cores. Visible result: forge a lens/seed by
  hand; supernova/collapse events show their effects.
- 5c: Stellar Cradle block/TE/multiblocks (3/5/7), seeds, ignition, lifetimes, fuel, supernova barrier,
  pulsar, collapse, black hole eating/merging/interference/Chronon, keep/order options, output buffer.
  Visible result: ignite all three star classes; hold and lose a supernova; collapse to a black hole;
  feed/starve/merge; get Chronon.
- 5d: Star Quarry tiers/cards/orbital, meteor scheduler/crater/loot/claim checks/commands, Sky Sensor
  modes/menu, Star Chart/Logbook, Sky Events announcements/commands, Spyglass, Star Log/Stats, starlight
  blocks, Star Anvil hooks. Visible result: the full loop in 1.11 plus meteor and sensor events.
- Port the data files into Java/config and check every number against section 2; tests for direction,
  heightFactor, bonus, conjunction peaks, lens reach, igniter/barrier/collapse timers, black-hole
  feeding/evaporation/merge/interference, meteor catch range and loot weights.

#### Step 6: compatibility, performance and polish

- Test with Angelica enabled and disabled, with and without shader packs, in the Overworld and in
  dimensions with other mods' sky renderers.
- Batch sky quads per texture/blend into VBOs/display lists; cache vectors/matrices; LOD the black hole;
  cap/replace immediate-mode VoxelHole; avoid per-frame allocations; restore all GL state.
- Add config whitelists/toggles, documentation, localisation (with credit), and an in-game way to turn
  sky objects/effects off for low-end machines or shader packs.

### 5.3 Risks and mitigations

1. **Angelica / GTNH shader and render path (highest risk).** GregTech: New Horizons ships Angelica,
   an OptiFine-style performance/shader mod with its own render pipeline; shader packs can supply their
   own sky/cloud rendering and alter GL state, and `IRenderHandler` may be wrapped, bypassed or called
   with different expectations. The modern source already detects Iris/Oculus and switches to vanilla
   render types (`Shaders.java`, `active`, `skyEffectsAllowed`); the 1.7.10 port needs its own
   feature detection and fallback. Mitigations: fixed-function path first; check whether Angelica/
   shader-pack sky is active and either disable SCC sky or draw only the simple sprite version; expose
   a client config switch; never assume GL state leaks (save/restore everything); test with the exact
   GTNH + Angelica versions; avoid relying on raw GLSL if a shader pack is active; coordinate with the
   pack/maintainers before requiring a mixin.
2. **Dimension skies of other mods.** `IRenderHandler` is per `WorldProvider`. Replacing it globally or
   for every dimension would remove other mods' sky (space/Galacticraft-style dimensions, Twilight
   Forest, The Betweenlands, etc. — examples, not a list from the material). Only install on the
   Overworld by default and add an explicit config whitelist by dimension ID; never overwrite a
   provider that already has a non-default sky renderer unless the player enables it. 1.7.10 has no
   dimension-type tag; use `WorldProvider`/dimension IDs and test modded worlds. Server yield gating
   must use the same whitelist so client and server agree.
3. **Vanilla sky replacement.** Unlike `Stage.AFTER_SKY`, `IRenderHandler` replaces sun, moon, clouds,
   horizon and void. If the port draws only the star objects, the sky loses its sun/moon/clouds. Either
   redraw them or add an explicit post-vanilla-sky hook; do not pretend the modern additive behaviour
   is free in 1.7.10.
4. **GL state leakage and depth/blending bugs.** Sky is drawn before terrain; writing depth, leaving
   blending/cull/fog/color/texture state changed, or failing to restore matrices will break terrain or
   other mods' renderers. Follow the modern order: depthMask false, depth test on, cull off, blend
   additive for stars and normal for the Singularity, restore in `finally` (1.7.10 `try/finally` too).
   For `RenderWorldLastEvent` effects, translate by the camera and do not disable depth globally.
5. **GLSL 1.50 vs 1.20 and driver variance.** `in/out`, `texture()`, `fragColor` and `#version 150`
   will not compile on GLSL 1.20; port to `varying`/`texture2D`/`gl_FragColor` and provide a fixed-
   function fallback. Compile/link logs can be silent on some drivers; test NVIDIA/AMD/Intel and
   shader-pack environments. `sky_soft` is only about alpha cutoff; fixed-function already behaves as
   desired, so do not gate the feature on shader compilation.
6. **Texture limits and loading.** `sky_black_hole.png` is 256×4096; a 4096-high texture is legal on
   modern GPUs but may exceed older GL 2.1 limits. `sky_black_hole_disk.png` is 2048×320; keep a smaller
   fallback. Manual mip generation for `BlackHole` must match the modern alpha-weighted halving
   (`BlackHole.java`, `MipTexture.half`) or the disk seams/ring will look wrong; ensure non-power-of-two
   textures are handled as intended by the 1.7.10 driver.
7. **Time, moon, weather and dimension API differences.** The formulas are shared but 1.7.10 method
   names/semantics differ (`getWorldTime` vs `getDayTime`, `calculateCelestialAngle`, moon phase,
   per-world time, rain/heightmap/sky checks). Write one shared time/moon adapter and test that client
   visuals and server yields agree at day boundaries, full/new moon, rain and in modded dimensions.
   In 1.7.10 world time is generally global; do not assume per-dimension clocks without testing.
8. **Performance.** Modern sky code issues one draw call per quad and allocates many vectors per
   frame; immediate-mode 1.7.10 is slower, and `VoxelHole` has ~13k vertices plus two billboards. Batch
   by texture/blend, cache static geometry, use display lists/VBOs where safe, LOD the black hole
   (already 25k → 6k vertices), and measure with Angelica/Fastcraft-like mods. Avoid re-uploading
   textures or rebuilding `VoxelHole` per frame.
9. **Gameplay/network complexity.** 1.7.10 has no NeoForge payload/capability/menu-data system. Port
   packets carefully (side handling, security checks for hole dump, list/menu sync, block entity update
   tags), and remember the server is authoritative for yields; client-only sky values must never
   drive progress.
10. **Licensing/credit.** The mod is MIT (XxRonaldxX); keep the original notice and credit when reusing
    textures, mesh, formulas or translated text. Sound files under `x/assets/scc/sounds/` should be
    checked for separate attribution before redistribution.

## 6. What can be reused, what must be new, and ideas to improve

### 6.1 Reusable as-is (or with a direct translation)

- **Constants and pure math**: the five `SkyObject` entries (`polarDistance`, `phase`, `size`, `color`,
  `drift`), `POLE_ALTITUDE = 45`, `turn`, `orbitDegrees`, `direction`, `altitude`, `heightFactor`,
  `moonPhase`, day/moon `bonus`, `visibility`; `Conjunctions` pair selection/period/peak/window/factor
  (1.9); `Photons.skyFactor`, `rate`, `share`; `LensItem.reaches`/speed/energy/photon values;
  `StellarCradleBlockEntity` lifecycle constants and formulas; `StarForgeBlockEntity` duration/energy/
  upgrade percentages; `SkySensorBlockEntity` mode formulas; `ShootingStars` streak algorithm;
  `MeteorLoot` weights and `Crater` shapes. All are small, deterministic and already checked against
  the values in section 2 (`SkyObject.java`; `Conjunctions.java`; `Photons.java`; `SccBalance.java`;
  `StarForgeBlockEntity.java`; `StellarCradleBlockEntity.java`; `SkySensorBlockEntity.java`;
  `MeteorLoot.java`; `Crater.java`).
- **Textures**: all `sky_*` environment textures, `sky_black_hole_pixel.png`, `sky_black_hole.png`
  (32 frames), `sky_black_hole_disk.png`, `sky_black_hole_icon.png`, lens/star/block textures, and the
  related effects textures (`StarFx` names: `effect/beam`, `laser`, `glow`, `plasma`, `shockwave`,
  `voxel`, `wormhole_tunnel`, `wormhole_crack`) can be copied with attribution (`estrelas/texturas/`,
  `x/assets/scc/textures/`; `StarFx.java`, constants).
- **`black_hole_mesh.bin`**: the precomputed 153,432-byte mesh can be shipped as a resource and read
  with the same `Mesh.load` layout (magic/version/fields in 3.6.1); no generator is needed to reuse it.
  Its header values and counts are in 3.6.1 (`BlackHole.java`, `Mesh.load`; `black_hole_mesh.bin`).
- **Black-hole renderer algorithm**: `emit`, `lens`, `disk`, `tint`, Doppler formula, LOD thresholds,
  mesh speed formula and fallback sprite/frames (`BlackHole.java`, `emit`, `lens`, `disk`, `tint`,
  `lod`, `pxPerHalf`; `StarForgeRenderer.java`, `renderCollapse`, `hole`).
- **VoxelHole builder**: `Random(1337L)`, sphere radius `29.7025`, 7 ring parameters, palettes and
  vertex/shading formulas (`VoxelHole.java`, `build`, `photon`, `ring`, `core`).
- **Shader logic**: the `sky_soft` semantic (sample × vertex colour × modulator, discard only
  `alpha <= 0`) and the `wormhole_view` screen-space sampling/masks/ripple can be translated line by
  line to GLSL 1.20 (`estrelas/assets/shaders/core/sky_soft.fsh`, `wormhole_view.fsh`; 3.8).
- **Balance data**: the JSON defaults in `x/data/scc/scc_balance/` (sky_object, lens, star_class,
  orbital, tier) are the authoritative numbers in section 2; they can be converted to Java constants
  or a 1.7.10 config file (`SccBalance.java`, defaults; JSON files).
- **Text**: localisation strings in `estrelas/textos-en.txt` (including guide/JEI text) are useful for
  tooltips; some keys referenced by code are missing from the supplied dump (see 6.4).
- **Sound events**: the mod's sound files and `SccSounds` event names can be reused if their licensing
  is confirmed (`x/assets/scc/sounds/`; `SccSounds.java` not inspected in detail).

### 6.2 What must be new for 1.7.10

- Forge 1.7.10 event wiring (`IRenderHandler`/`WorldProvider`, `RenderWorldLastEvent`, client/config
  sync, commands, network packets).
- OpenGL 2.1 fixed-function or GLSL 1.20 renderers replacing `RenderSystem`/`PoseStack`/
  `BufferBuilder`/`RenderType`/`ShaderInstance`; texture loading/mip upload and GL state management.
- All 1.7.10 blocks, items, tile entities, entities, menus, recipes (`IRecipe`/OreDictionary), loot,
  world/dimension whitelist, config files and registration; there are no JSON data packs/capabilities/
  payload records in 1.7.10.
- The 1.7.10 server-side equivalents of the SCC network/power/storage hooks that the star machines
  depend on (this is much larger than the sky renderer); energy/capability abstraction; item/fluid
  handling for the Cradle diet and filters.
- A 1.7.10 `World` time/moon/weather adapter and a common place for the shared formulas; tests for
  client/server agreement.
- A compatibility layer or config for Angelica/shader packs and other dimension sky providers.

### 6.3 Ideas to improve it (later)

- **Rendering**: batch sky geometry per texture/blend into VBO/display lists; precompute the static
  quad basis for each object; use a single shader for all glows and the black hole instead of 20+
  draw calls; analytic/raymarched lensing or a signed-distance ring instead of 25k mesh vertices; GPU
  particle/billboard instancing; resolution-independent black hole; cache textures and mesh once.
- **Data-driven sky**: move `SkyObject` constants (colours, sizes, drift, phase, outputs, bonuses) and
  the lens table into a clean config/data file so packs can add objects/lenses without code; make the
  conjunction list/data optional.
- **Compatibility**: a small optional “sky layer” hook after vanilla sky (so sun/moon/clouds stay);
  explicit per-dimension opt-in (Overworld default, config whitelist); detect Angelica/shader packs
  and expose an automatic simple fallback; keep the simple sprite sky as a supported mode.
- **Gameplay/visuals**: smooth client interpolation of progress from synced data; clearer lens
  selection UI; make the sky Singularity and world `BlackHole` use a consistent visual language;
  optional Milky Way/background starfield (currently there is no generated background); more explicit
  tooltips for “what decides which star”; expose a clean API for other mods' dimensions and Sky
  Sensors; configurable meteor shower cadence and per-dimension weather.
- **Quality**: deterministic unit tests for `SkyObject.direction`/`heightFactor`/conjunction peaks and
  Cradle state transitions; performance budget and config; accessibility toggles for motion/sound
  already partly present in `SccConfig`; credit/licence file for assets.

### 6.4 What is not in the material / open questions

- **Black-hole mesh origin and units**: only the binary is supplied; there is no generator, script,
  comment or doc explaining `xHalf = 24`, `bCrit = 5.19615`, `lensB = 10`, the 252-spoke layout, the
  raw Doppler table, or what `images[0]` vs `images[1]` represent. `bCrit = 3√3` and “image 1 is the
  lensed secondary image” are likely (GUESS), not stated. The exponents 1.1/1.6/2.2 are given only as
  values.
- **Shader-pack/GTNH behaviour**: the modern code checks Iris/Oculus (`Shaders.java`); the material
  has no 1.7.10 Forge/Angelica code or shader-pack API. How Angelica treats a custom `IRenderHandler`
  or GLSL 1.20 shaders cannot be determined from the supplied files; test on the target GTNH instance.
- **No custom sky time/seed sync**: no packet for a sky seed or clock exists in the material; the code
  reads `level.getDayTime()` on both sides. Whether every modded dimension in a pack keeps the same
  day time was not tested.
- **Partial text**: `estrelas/textos-en.txt` lacks several `scc.gui.chart.*` keys used in
  `StarChartScreen.java` (`scc.gui.chart.peak`, `peak.tip`, `moon.*`, `bar`, `forecast.summary`,
  `conjunction.left`, `conjunction.tip`, `conjunction.off`, etc.); the supplied text file appears to be
  incomplete or from a slightly different snapshot (not resolved from the material).
- **No 1.7.10 code exists in this worktree**; the step plan and risk analysis in section 5 are design
  guidance, not tested behaviour.
