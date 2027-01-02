# Super Cool Calculator 1.7.3 — the sky, Sky Harvester and Star Quarry

Study for the 1.7.10 port, based only on Super Cool Calculator 1.7.3 (MIT, XxRonaldxX):
`de/scc/calculator/star/SkyObject.java`, `SkyHarvesterBlockEntity.java`, `LensItem.java`,
`Photons.java`, `Conjunctions.java`, `client/star/StarSkyRenderer.java`,
`SkyHarvesterRenderer.java`, `SpyglassSky.java`, `network/StarQuarryBlockEntity.java`,
`QuarryCardItem.java`, `client/star/StarQuarryRenderer.java`, the balance JSON files and the
language file. Paths below are relative to `fonte-1.7.3/de/scc/calculator/` unless noted.
`GUESS` marks something inferred. No game or server was started for this study.

## 1. The five sky objects

`SkyObject` enum constants `(polarDistance°, phase°, size, colour, drift°/day)`:

| Object | id | Colour | Size | Polar dist. | Phase | Drift | Altitude | Height factor | Orbit | Bonus | Base ticks | Gives |
|---|---|---|---:|---:|---:|---:|---|---|---|---:|---|
| Red Dwarf | `red_dwarf` | `#FF6A4E` | 5.0 | 13° | 0° | 0 | 32°–58° | 1.030–1.348 | 1.000 d | none | 400 | `red_dwarf_ember` ×1 |
| Yellow Star | `yellow_star` | `#FFD24A` | 6.5 | 24° | 144° | +12 | 21°–69° | 0.858–1.434 | 0.968 d | day ×1.5 | 600 | `sun_core` ×1 |
| Blue Giant | `blue_giant` | `#6FA2FF` | 9.0 | 34° | 288° | −9 | 11°–79° | 0.691–1.482 | 1.026 d | none | 900 | `blue_plasma` ×1 |
| Neutron Star | `neutron_star` | `#E6F4FF` | 3.5 | 27° | 196° | +30 | 18°–72° | 0.809–1.451 | 0.923 d | full moon ×2, pulses | 1,200 | `neutronium` ×1 |
| Singularity | `singularity` | `#FFA850` | 11.0 | 43° | 70° | +3 | 2°–88° | 0.535–1.499 | 0.992 d | new moon ×2 | 1,800 | `dark_matter` ×1 |

Every object is a pure function of `dayTime` (the world time, saved and synced by Minecraft):

- `turn = (dayTime + partialTick) / 24000`
- `orbitDegrees = phase + turn * (360 + drift)`
- Pole `(0, sin45°, -cos45°)`, east `(1,0,0)`, side = `-(pole × east)` normalised.
  `direction = normalize(pole*cos(polarDistance) + (east*cos(orbitDeg) + side*sin(orbitDeg))*sin(polarDistance))`
- `altitude = degrees(asin(direction.y))`
- `heightFactor = 0.5 + sin(degrees(max(0, altitude)))`
- `dayBonus`: `dayTime % 24000` (floored mod) is `< 12300` or `> 23850` → Yellow Star ×1.5.
- `moonPhase = floorMod(dayTime / 24000, 8)`; 0 = full moon, 4 = new moon. Neutron full moon ×2,
  Singularity new moon ×2.
- `daysUntilPeak = ((90 - orbitDegrees) floor-mod 360) / (360 + drift)`.
- `visibility(timeOfDay, rain)`: `b = clamp(1 - (cos(timeOfDay*2π)*2 + 0.25), 0, 1)`,
  `c = b*b*0.5`, `(0.42 + min(1, c*2)*0.58) * (1 - rain*0.6)` in [0.168, 1].
  Nothing is drawn below `0.01`. Objects are drawn in sky worlds only (Overworld and dimensions
  with the modern `scc:sky_objects` / Overworld-effects dimension type; 1.7.10 has no dimension
  type tags, so the port uses the Overworld only).
- Target tolerance when looking through a Spyglass: `max(1.5°, atan(size*1.2/100))`; the closest
  object inside the cone is chosen.

Conjunctions (`Conjunctions.java`): pairs of objects with different drift and
`|polarDistanceA - polarDistanceB| <= 12`: Red+Yellow, Yellow+Blue, Yellow+Neutron, Blue+Neutron,
Blue+Singularity. A pair meets at
`peak = firstAlignment + k * (360/|driftA-driftB|) * 24000`; the window is
`peak - 6000 .. peak + 6000` ticks (10 minutes) and doubles the yield (`factor = 2`). Periods:
30, 17.143, 20, 9.231 and 30 days. On the client a soft glow joins the two objects during the
window.

### Sky drawing (`StarSkyRenderer.java`)

Drawn after the vanilla sky at fixed distance 100 in world directions (camera rotation only, no
translation). `time = starAnimations ? (gameTime % 240000) + partial : 0`. For every object:
`dirY = max(0, direction.y)`, `alpha = visibility * min(1, 0.55 + dirY*1.6)`,
`air = (1 - min(1, dirY*2.2))^2`,
`twinkle = 1 + (0.04 + 0.16*air)*sin(time*0.31 + ordinal*4.1)*sin(time*0.173 + ordinal)`,
`night = min(1, starBrightness*2) * (1 - rain)`, `faint(f) = alpha*f*(0.15+0.85*night)`.
Tint near the horizon: `k = air*0.55`, `r' = round(r + (255-r)*k*0.2)`, `g' = round(g*(1-k*0.35))`,
`b' = round(b*(1-k*0.6))`. Basis: `up = |dir.y| > 0.98 ? (0,0,-1) : (0,1,0)`; `right = up × dir`;
`top = dir × right`. All additive (`SRC_ALPHA, ONE`) except the Singularity (`SRC_ALPHA, ONE_MINUS_SRC_ALPHA`).

| Object | Layers (half-size in distance-100 units, colour, alpha) |
|---|---|
| Red Dwarf | glow `size*2.2` `#FF4A28` `a*0.3`; core strip `sky_red_dwarf` `size*twinkle`; flare `sky_flare` `size*0.34*(0.6+0.4p)` at offset `size*0.62`, angle `floor(time/600)*2.39996`, rotation `angle-π/2`, white `a*p`, only `time % 600 / 600 < 0.1`, `p=sin(progress/0.1*π)` |
| Yellow Star | glow `size*2.6` `#FFD24A` `a*0.28`; corona `sky_corona` `size*1.55` rotation `time*0.0012` white `faint(0.55)`; 2 spikes (`size*2.6 × size*0.09`, `#FFF0C0`, `faint(0.45)`) at angles `0.785 + π*k/2`, length boost `0.85 + 0.3*(twinkle-1)*3`; core |
| Blue Giant | nebula `sky_nebula` `size*2.8` rotation `time*3e-4` white `faint(0.3)`; glow `size*2.3*pulse` `#6FA2FF` `a*0.32` (`pulse = 1 + 0.045*sin(time*2π/200)`); 3 spikes `size*3.0 × size*0.09` `#DDE8FF` `faint(0.55)` at `0.26+π*k/3`; core `size*pulse*twinkle` |
| Neutron Star | remnant `sky_remnant` `size*5` rotation `-time*5e-4` white `faint(0.3)`; glow `size*(2+0.25p)` `#CFE4FF` `a*(0.4+0.12p)`; 2 spikes `size*2.2 × size*0.09` white `faint(0.26+0.08p)`; core `size*(1+0.05p)`; 2 pulsar beams `sky_pulsar_beam` from centre width `2*0.15` to length 18 width 2 at angle `time/(fullMoon?600:900)*2π+0.6+kπ`, colour `#E6F4FF`, `faint(0.45+0.12p)`. `period = full moon ? 40 : 50`, `p = smoothstep(0.5+0.5*sin(time/period*2π))` |
| Singularity | sprite `sky_black_hole_pixel` half-size `15 × 9.375`, normal blend, only if in view cone `halfDiag + atan(15*1.3/100)`, 8 frames every 5 ticks from the 48×240 strip, UV u 1→0, v frame/8→(frame+1)/8, white `a` |
| Conjunctions | per active pair: glow disc half-size `R*2*pulse` mixed colour, `min(1,faint(0.75)*env)`; stretched `R*1.45 × R*0.55` `#FFF3C8` `min(1,faint(1)*env*pulse)`; stretched `R*1.1 × R*0.22` white `min(1,faint(0.9)*env)`. `R = tan(separation/2)*100 + (a.size+b.size)/2`; `env = 0.35+0.65*smoothstep(clamp(1-|dayTime-peak|/6000))`; `pulse = 0.85+0.15*sin(time*0.08)` |
| Lit overlay | if a harvester beam hit the object in the last 30 ticks: additive glow `size*2.8*pulse` (Singularity `size*2.3*(0.9+0.1p)` `#FFAE58`), colour = object colour, alpha `a*0.45` (0.3), `pulse=0.7+0.3*sin(time*0.15+ordinal)` |

Core strips are 32×128 (4 frames of 32×32), frame `(int)((time/7 + ordinal*3) % 4)`, white tinted.
Glow/nebula/remnant textures use linear filtering without mipmaps; the Singularity uses nearest.

### Tools for finding and aiming

- `Star Chart` (`star_chart`: ` A / GMG / A ` = 2 amethyst shard, 2 gold nugget, 1 map): right-click
  opens a 256×248 window showing a whole-sky map seen from below (centre = zenith, rim = horizon,
  north at top), the five objects sorted by altitude with altitude, rising/falling arrow and time
  to peak, active/next conjunction with countdown, moon phase with full/new moon countdowns, and a
  48-bar photon forecast (500 ticks per bar) for a selectable lens. The selector starts at the
  highest lens in the inventory and cycles through all six tiers. It works in all dimensions and
  shows a warning outside sky worlds.
- `Spyglass sky overlay`: when scoped in first person, no fluid fog, visibility > 0.01, in a sky
  world, it finds the object under the crosshair and shows its name, matter item, altitude,
  current harvest factor, time to peak and active conjunction. A chime plays when the target
  changes. 1.7.10 has no vanilla Spyglass item; this port keeps the target mathematics and shows
  the same information in the Star Chart/Harvester map instead of an overlay.

## 2. Sky Harvester

Block `scc:sky_harvester` (panel properties, light 6), shape union
`0..16×0..4×0..16 + 1.5..14.5×4..13×1.5..14.5 + 3..13×13..16×3..13`. A second block
`scc:harvester_mast` forms the tower: the two blocks directly above the core must be masts.
When formed, core and masts carry `FORMED`; the masts light 13 while harvesting (`LIT`).
Lens floats at `y + 3.15`. Big/Huge multiblocks (3×3/5×5 mirrors, 3/5 masts, factors ×4/×12
matter, ×8/×25 photons, ×3/×9 energy) are part of the original but not built in this port.

Slots: 0 lens (max 1); 1..5 matter outputs for Red/Yellow/Blue/Neutron/Singularity (max 64,
each accepts only its own matter). Automation may insert only into slot 0 and extract only from
slots 1..5. NBT: `Inventory`, `P0..P4`, `Beams`, `Status`, `Drawing`, `Photon`, `HideBeams`,
`Producing`, `Share`, `Formed`, `FormedAt`.

Lenses (`LensItem`, max stack 1, rarity COMMON except Singularity EPIC):

| Lens | Reaches | Speed | FE/t while harvesting | Photons/t | Forge recipe |
|---|---|---:|---:|---:|---|
| `lens_basic` | 1 (Red) | 1.0 | 40 | 50 | crafted |
| `lens_red_dwarf` | 2 | 1.0 | 160 | 120 | `lens_basic` + 2 ember, 20k, normal |
| `lens_yellow_star` | 3 | 1.0 | 500 | 300 | `lens_red_dwarf` + 1 solar prism, 80k, normal |
| `lens_blue_giant` | 4 | 1.0 | 1,500 | 600 | `lens_yellow_star` + 1 plasma prism, 320k, normal |
| `lens_neutron_star` | 5 | 1.0 | 4,000 | 1,000 | `lens_blue_giant` + 2 pulsar prism, 1.28M, supernova |
| `lens_singularity` | 5 | 3.5 | 12,000 | 1,600 | `lens_neutron_star` + 4 horizon prism, 5.12M, collapse |

`reaches(object) = object.ordinal() < objects`. Tooltip lists objects reached (aqua/grey),
speed if > 1, FE/t and photons/t. `lens_basic`: `AGA/GIG/AGA`, amethyst shard (ore `gemAmethyst`,
fallback quartz), glass, gold ingot (ore `ingotGold`); shaped, 1.

Server tick (`SkyHarvesterBlockEntity.tick`, every tick checks formed, every 20 ticks status):

1. Latch progress (`P0..P4`, doubles) persists over restarts; progress is per object.
2. Formation: two masts above; on change set `Formed`/`FormedAt` on core+masts, play
   `forge_charge` (pitch 0.8) and a kind-0 burst; when harvesting set mast `LIT`.
3. Status every second, in order: `nolens` (no lens in slot 0), `incomplete` (not formed),
   `nodim` (not sky world), `nosky` (cannot see sky at `skyCheck = y + masts + 1` = y+3),
   `rain` (`isRainingAt(skyCheck)`), otherwise if power is enabled and no online
   network/controller → `nopower`, else `harvesting` (or `blind` when server allows no-sky:
   `skyHarvesterNoSky`, cost ×`skyHarvesterNoSkyCost`/100). The original single harvester checks
   the lens before formation, so an unformed harvester without a lens reports `nolens`; with a
   lens it reports `incomplete`. The original power-grid load-shedding state `shed` is not
   reachable in this port because the 1.7.10 controller has no shed-order configuration; its
   unused text was removed.
4. Energy: `costPerTick = lens.energyPerTick * harvestEnergy/100 * sizeEnergyFactor` (0 when
   power off); every second draw `costPerTick * 20` FE from the network (energy storages first,
   then controller `spareEnergy`, keeping 10% reserve). If it cannot pay: `lowpower`, no progress.
   `Drawing` is the FE/t actually paid. Power off = free.
5. Matter: for each reached object
   `progress += 20 * lens.speed * harvestSpeed/100 * sizeMatterFactor * heightFactor(turn) * bonus(dayTime) * conjunctionFactor(object, dayTime) / max(1, baseTicks)`.
   Neutron Star pulses: only when `gameTime/20 % 2 == 0`, progress is doubled and
   `harvester_pulse` plays (same average, half the ticks).
   While `progress >= 1`: deliver one item (`matterFor(object)`, count 1) to the network first;
   then adjacent non-network inventories/chests; then that object's output slot. If nothing fits,
   leave progress at 1.0, status `full`, stop this object. On each delivered piece play
   `harvester_collect` at `skyCheck` (volume 0.5, pitch 0.8 + ordinal*0.12).
6. `Beams` bitmask = reached objects in the last active second; synced with `Status`. Client UI
   repaints progress from synced data while watched. `skyCheck` visibility: `canSeeSky` at y+3.
   Masts/core break clears formed state; core drops all six slots exactly once.

### Photon mode

Toggled with window action 1 (`Photon`); allowed only if server `photonOutput > 0` (default 100).
Requirements: formed, lens, sky world, open sky at `skyCheck`, not raining (no-sky config does not
help). Rate `= lens.photonPerTick * skyFactor * photonOutput/100`, where `skyFactor` is the mean
over reached objects of `heightFactor * bonus * conjunctionFactor`. `sizePhotonFactor` 1/8/25.
Sharing: other photon harvesters in the same world within `photonRange` (16) + reaches are ranked
by raw rate (tie: lower block position wins); multiplier `0.5^(number strictly ahead)`, capped
at 30; `Share` is that percentage. FE per second `= round(rate * share * 20)`, offered to
controllers first then network energy storage; `Producing` is accepted FE/t. No network/room →
`nonetwork` / `powerfull`. Photon mode uses no power itself. Statuses: `nolens`, `incomplete`,
`nodim`, `photonoff`, `nosky`, `rain`, `photons`, `nonetwork`, `powerfull`.

Window (`SkyHarvesterMenu`/`Screen`, 176×198): lens slot at (17,34); five matter output slots at
(40 + 20*i, 84); player inventory at (8,116) 9×3 and hotbar (8,174). Stage 7,18 162×63 draws the
lens mount, status text, beam count, power/rate and a sky map of radius 28 at (136,49) with moon
phase and active beams; progress bars below the five slots. Left rail buttons: mode (matter /
photons, action 1), beams visible/hidden (action 2, global `HideBeams`), both with tooltips.
Hovering map objects shows name, altitude, height %, bonus/hint and progress or "needs lens".

### Beam (`SkyHarvesterRenderer.java`)

Drawn only when formed, lens present, `Beams != 0`, `!HideBeams` and star animations on. For each
set bit: object direction, `heightFactor`; base width `(0.07 + 0.09*hf) * sizeFactor`; base alpha
`min(1, 0.45 + 0.4*hf) * (0.55 + 0.45*visibility)`. Neutron Star beam alpha ×
`0.6 + 0.4*|sin(time*π/20)|^6`. Near part: lens + dir*0.22 to lens + dir*24.0. Far part: 24 to 256
blocks. For objects other than Singularity it is straight. For Singularity it is an arc of 10
segments: sideways vector = dir × up (up `(0,1,0)`, or `(1,0,0)` when `|dir.y| > 0.95`),
`lateral(t) = 7 * (0.75 + 0.25*sin(time*0.05)) * sin(t*π)`, point at distance
`24 + t*232` plus sideways. The Singularity lens adds a dark core ribbon `#140A1E` (alpha 0.95 to
0.85 near, 0.85 to 0 far; width ×1.6/2.4 near, ×2.4/6 far) under the thin coloured line; other
lenses use the object colour mixed 15% to white (width ×1 to 1.5 near, 1.5 to 5 far, alpha
`v`→`0.85v`→0) plus a wide low-alpha ribbon `object.color` alpha 0.25v→0.15v width ×3→4.
Beams are drawn in world space with depth test on so terrain hides what lies behind it; depth
write off; GL lighting/depth/blend/texture restored afterwards.

## 3. Star Quarry

Six blocks: `scc:star_quarry` (Basic) and `_red_dwarf`, `_yellow_star`, `_blue_giant`,
`_neutron_star`, `_singularity`. Horizontal facing; active state bit; light 4 idle, 9 active
(port uses metadata bits 0–1 for facing and bit 4 for active, since 1.7.10 metadata has only
4 bits). All three blocks use the original `strength(2.0, 6.0)`: hardness 2 and effective
explosion resistance 6 (in 1.7.10 `setResistance(10.0F)` gives `10 × 3/5 = 6`). Front faces the
player on placement; the area lies behind the core. Right-click opens a 292×278 window.

| Tier | maxSide | maxDepth | ticks/op | layers | columns | Fortune | Harvest tool | FE/block | energyCap | blocks/s | orbital ticks |
|---|---:|---:|---:|---:|---:|---:|---|---:|---:|---:|---:|
| Basic | 32 | 64 | 10 | 1 | 1 | 1 | iron (0) | 800 | 50,000 | 2 | 120 |
| Red Dwarf | 64 | 128 | 5 | 1 | 1 | 2 | diamond (1) | 1,000 | 100,000 | 4 | 90 |
| Yellow Star | 128 | 192 | 2 | 1 | 1 | 3 | diamond | 1,200 | 250,000 | 10 | 60 |
| Blue Giant | 256 | 256 | 1 | 1 | 1 | 3 | netherite (2) | 1,500 | 500,000 | 20 | 36 |
| Neutron Star | 512 | 384 | 1 | 2 | 1 | 4 | netherite | 2,000 | 1,000,000 | 40 | 24 |
| Singularity | 1,000 | 384 | 1 | 3 | 2 | 5 | netherite | 2,500 | 4,000,000 | 120 | 12 |

`blocksPerSecond = 20/ticks * layers * columns`; `fePerTick = ceil(lastCost * blocksPerSecond/20)`
with `lastCost` or nominal cost.

### Area fields and clamping

Six fields, defaults `[width=8, length=8, depth=8, ahead=1, side=-3, height=0]`.
`origin = core + back*ahead + clockwise(back)*side + up*height`, where `back = opposite(facing)`
and `clockwise(back)` is the 90° right seen from above. Max corner = origin + back*(length-1) +
clockwise*(width-1). Y top = originY clamped to world max build height (255); bottom = max(0,
top - depth + 1). Effective values clamp:
width/length `1..maxSide` (or `1..surveySide = maxSide*surveyBonus/100`, default 150% when a
linked Survey Tool is in the survey slot); depth `1..maxDepth`; ahead
`-maxSide .. maxSide + maxAllowedSide - max(1,length)`; side `-maxSide .. maxSide + maxAllowedSide
- max(1,width)`; height `-maxDepth .. maxBuildHeight-1-y`. `Area.total = slots * sizeX * sizeZ`,
`slots = ceil(sizeY/layers)*layers`; cursor scans layer by layer, bottom of each layer's columns
first, snaking in X; areas from 97 wide are tiled by chunk columns (max 16×16 columns) so
unloaded chunks stop the work at that cursor and report `unloaded`; this port does not load or
generate them and does not defer tiled chunks. Comparator: 0 before first block/orbital, 1..14
from progress, 15 done.

### Cards (`QuarryCardItem.Kind`)

Unlocked slots `min(6, tier.ordinal()+1)`. Cards are max stack 1; locked slots eject cards at the
core. Surcharge adds to FE/block for all except Fill, Fluids and Orbital:

| Card | id | Surcharge | Effect |
|---|---|---:|---|
| Void | `quarry_card_void` | +10% | items in tag `scc:quarry_void` (cobblestone, cobbled deepslate, stone, deepslate, dirt, coarse dirt, gravel, netherrack, tuff, granite, diorite, andesite, calcite, end stone, blackstone, basalt, smooth basalt, dripstone block) vanish; `voided` counts |
| Silk Touch | `quarry_card_silk` | +50% | mines with Silk Touch (wins over Fortune) |
| Fortune | `quarry_card_fortune` | +100% | Fortune level = tier fortune (I..V) |
| Ores Only | `quarry_card_ores` | +10% | only mines blocks in tag `c:ores` (1.7.10: OreDictionary ore names / BlockOre) |
| Fluids | `quarry_card_fluids` | +25% | removes fluids; source blocks would go to network fluid storage; seals leaks on the area boundary |
| Fill Holes | `quarry_card_fill` | +25% | fills each mined spot from gathered/network/buffer filler (cobble, dirt, netherrack) |
| Orbital | `quarry_card_orbital` | 0% | no hole: every `orbitalTicks` pay 250,000 FE and roll the tier's orbital loot table |
| Filter | `quarry_card_filter` | +10% | 9-entry whitelist/blacklist (or `#tag` patterns in the original; port uses `ItemFilter` with item/ore entries) kept in the card NBT key `QuarryFilter` |

Cards max stack 1; 1.7.10 item tags become OreDictionary names / block sets.
`capacity()` = energyCap, or max(energyCap, 2 * 250,000) with Orbital.
`nominalCost = ceil(fePerBlock * (100 + surcharge)/100)`.
`cost(block) = ceil(fePerBlock * (1 + clamp(hardness,0,50)/10) * (100 + surcharge)/100)`.
Fluid removal costs `max(1, fePerBlock/2)`; fill/refill/replace costs
`max(1, fePerBlock * 25/100)`; orbital haul costs `250,000`.

### Server tick and safety

Work runs every `ticks` game ticks while `running` (cooldown `ticks-1`), only when the chunk is
loaded. A redstone signal pauses (`redstone`). Each work step checks at most 512 positions and
skips at most 8,192 air blocks; at most `layers * columns` blocks are mined per step.

For each candidate block: unloaded chunk → never load/generate, wait (`unloaded`) at the
cursor; air → skip free; fluid → fluids card/replace-fluids path; `hardness < 0` →
unbreakable, skip; Ores/Filter cards → skip if rejected; tile entity that holds items or is a
network block → skip (a non-inventory tile entity such as a GT ore is mined); if the tier's
virtual pickaxe cannot harvest it and the best tool could while tier harvest < 2 → skip
(iron/diamond/netherite rules); pay cost (`nopower` if buffer/network cannot pay; buffer refilled
from the network like a machine, group `machines`); fire `BlockEvent.BreakEvent` with a fake
player of the quarry owner (claims/protection can cancel); if cancelled skip; gather drops from
the block itself with the virtual tool (silk stack or fortune level); remove block with notify;
charge energy; gather drops. `Void`/`Silk`/`Fortune`/`Filter`/`Ores`/`Fill`/`Fluids` effects run;
record FX for the client; increment mined. The tool is iron for Basic, diamond for Red/Yellow,
netherite from Blue Giant.

Drops go: SCC network storage (`network.insert`), else adjacent non-network inventories
(chests/hoppers), else the quarry's 9-slot buffer, else an `overflow` list saved in NBT; if
anything remains in overflow the quarry stops with `full` and waits. Nothing is ever popped into
the world. Buffer is flushed to network/neighbours every work step. On block break cards, buffer,
survey item and overflow drop once at the core; a closed window loses nothing.

Statuses: `idle`, `paused`, `working`, `done`, `filling`, `donefilled`, `redstone`, `full`,
`nopower`, `nofill`, `unloaded`, `orbital`. The original `protected`, `loading` and `settling`
states are omitted with the protected-ore, chunk-loading and falling-block settling features.
When done, the owner receives a chat notice with the core position (if online). `refillPit` fills the recorded
dug columns from bottom up after mining (hole top per column stored as `short[]`, packed with
delta varints + Deflater; `holePack`/`holeAt`), only air/liquid cells below each hole top, at
quarter mining cost per block; `replaceFluids` swaps source fluids for the fill block and seals
boundary leaks. Fluid source blocks would be pumped to network fluid storage; port has no fluid
network path in this package.

### Windows, actions and renderer

Star Quarry window 292×278: six fields at x=8, y=18+12i, labels x=8, numeric inset x=56 width 31,
`-`/`+` buttons x=88/x=100 (step ±1, Shift ±16, Ctrl ±64, Ctrl+Shift ±256; click number to type,
Enter/Tab confirms, Esc cancels). Top map x=118,y=18 166×72 (map as in original), hologram at
x=197,y=18 87×72. Progress/status bar y=114; cards x=8+18i,y=94 (0..5); buffer x=124+18i,y=94
(0..8, extract only); fill block slot x=27,y=212; survey slot x=27,y=248; player inventory
x=65,y=198 9×3, hotbar y=256. Rail buttons: run/pause (0), restart (1), scan (3), refill toast
(4), replace fluids (5). Tabs Estimate (default), Found, Filter (when a Filter card is inserted):
3×3 list rows with icon, count and name; Filter tab draws 9 filter slots and a whitelist/blacklist
toggle. Tooltips describe fields, cards, power, fill, survey, map and list entries.

Renderer (`StarQuarryRenderer`): top frame of the area (4 laser ribbons at `maxY+1`, corner
posts 1.2 high, glow pulse `0.75+0.25*sin(time*0.12)`); star at area center X/Z, Y = maxY+1 +
4.5 + min(6, max(sizeX,sizeZ)/10) (or 3.5 for orbital), or a voxel black hole for Singularity;
layers: glow billboard `(0.5+0.06*tierOrdinal)*pulse*3.2` alpha 0.4, plasma billboard ×1.4
alpha 0.95, bright plasma ×1.15 `mix(colour,white,0.4)` alpha 0.8, white glow ×0.9 alpha 0.9;
`pulse = 1+0.06*sin(time*0.09)`, rotations `time*0.04` and `-1.7x`. Display colours: Basic
`#FFD27A`, Red `#FF6A4A`, Yellow `#F0BE2C`, Blue `#5F9BFF`, Neutron `#D8EAF6`, Singularity
`#B06CFF`. Every mined block is recorded (last 12) and sent in the block update; the client
animates a block flying from its position to the star over 22 ticks (2-tick delay, quadratic
ease-in, scale `0.45*(1-p²)+0.05`, spiral radius `0.9*(1-p²)` around the path, rotating
`t*0.25`/`t*0.17`), drawing a laser from the star to the block for the first 8 ticks; when no
flights are active, the laser targets the current cursor block. The port still draws the star,
hole, frame, laser and flying block icons; animated block states use block icons.

### Recipes added by this package

Crafting table (each with its own ingredients):
- `lens_basic`: `AGA/GIG/AGA` = amethyst shard ×4, glass ×4, gold ingot ×1.
- `sky_harvester`: `GDG/ICI/III` = glass ×2, daylight detector ×1, iron ingot ×5, cable ×1.
- `harvester_mast`: `B/L/B` = iron bars ×2, lightning rod ×1 → 2.
- `star_quarry`: `GLG/IDI/RPR` = gold ingot ×2, glowstone ×1, iron ingot ×2, Destructor ×1,
  redstone ×2, iron pickaxe ×1.
- `quarry_card_void`: paper, redstone, ender pearl, cactus.
- `quarry_card_silk`: paper, redstone, emerald, string ×2.
- `quarry_card_fortune`: paper, redstone, diamond, lapis block.
- `quarry_card_ores`: paper, redstone, raw iron, raw gold.
- `quarry_card_fluids`: paper, redstone, bucket, sponge.
- `quarry_card_fill`: paper, redstone, dispenser, cobblestone.
- `quarry_card_orbital`: paper, redstone, neutronium ×2, ender eye, diamond block.
- `quarry_card_filter`: paper, redstone, comparator, hopper.
- `star_chart`: ` A /GMG/ A` = amethyst shard ×2, gold nugget ×2, map.
- `quarry_survey_tool`: ` S /ICI/ R` = spyglass ×1, iron ingot ×2, compass ×1, redstone ×1.

Star Forge (type `scc:star_forging`, all consume 1 input):
- `lens_red_dwarf`: `lens_basic` + 2 Red Dwarf Ember, 20k, red, normal.
- `lens_yellow_star`: `lens_red_dwarf` + 1 Solar Prism, 80k, yellow, normal.
- `lens_blue_giant`: `lens_yellow_star` + 1 Plasma Prism, 320k, blue, normal.
- `lens_neutron_star`: `lens_blue_giant` + 2 Pulsar Prism, 1.28M, neutron, supernova.
- `lens_singularity`: `lens_neutron_star` + 4 Horizon Prism, 5.12M, singularity, collapse.
- `star_quarry_red_dwarf`: `star_quarry` + 2 ember, 20k, red, normal.
- `star_quarry_yellow_star`: `star_quarry_red_dwarf` + 3 Sun Core, 80k, yellow, normal.
- `star_quarry_blue_giant`: `star_quarry_yellow_star` + 4 Blue Plasma, 320k, blue, normal.
- `star_quarry_neutron_star`: `star_quarry_blue_giant` + 4 Neutronium, 1.28M, neutron, supernova.
- `star_quarry_singularity`: `star_quarry_neutron_star` + 6 Dark Matter, 5.12M, singularity, collapse.
- Big/Huge Sky Harvester recipes (`sky_harvester`+8 ember 60k; `big_sky_harvester`+8 plasma 400k)
  are not registered: those multiblock blocks are not in this port.

## 4. What 1.7.10 lacks and what this port does

- **Dimension type tags / effects location**: 1.7.10 `WorldProvider` has only `hasNoSky`,
  `isSurfaceWorld` and dimension id. Sky objects and harvesting are enabled in the Overworld
  (dimension 0) only; Nether, End and other modded dimensions keep their own sky and are `nodim`.
  No config whitelist is added.
- **After-sky render event**: Forge 1.7.10 `IRenderHandler` replaces the whole sky. The port
  installs a renderer on the Overworld provider that redraws the vanilla sky (dome, sunrise
  colours, sun, moon, 1,500 stars, horizon/void) with its own display lists and then draws the
  five objects and conjunctions with the exact formulas above. Other dimensions are untouched.
  `glPushAttrib`/`glPopAttrib` and depth/blend/colour restore cover all state.
- **Shaders and shader packs**: no Iris/Oculus/Angelica detection or GLSL; fixed-function only.
  No client config switches (`skyObjects`, brightness, animations) are exposed yet; star
  animations are always on.
- **Spyglass**: no vanilla Spyglass item in 1.7.10; the target formula is kept as pure math and
  the Star Chart/Harvester map is the way to find and aim at objects.
- **Minecraft tags and modern items**: `c:ores`, `c:ingots/gold`, `scc:quarry_void` become
  OreDictionary lookups / block sets; `amethyst_shard` → ore `gemAmethyst` (fallback quartz);
  `smooth_stone` → stone; `blast_furnace` → furnace (already in Star Forge recipes); `lightning
  rod` → ore `ingotCopper` (fallback gold ingot); `raw_iron`/`raw_gold` → ore `oreIron`/`oreGold`
  (fallback iron/gold ore block); `spyglass` → compass; `scc:destructor` does not exist in this
  branch → fallback piston (or a registry item with that id if another task adds it);
  `raw_copper`/`raw_iron`/`raw_gold`/`lapis_lazuli`/`amethyst_shard`/`ancient_debris` in orbital
  loot → ore dictionary or ingots/dye/quartz/obsidian (see code).
- **Chunk loading**: `QuarryChunks` holds the chunk of a running quarry and the one it digs in
  through `ForgeChunkManager` (`quarryLoadsOwnChunk`, `quarryLoadsWorkChunk`, both on as in the
  original). Differences: areas from 33 blocks on are dug chunk by chunk (original: from 97 on),
  smaller ones keep their at most nine chunks together; unseen land is made with its eight
  neighbours before it is dug; after a restart a running quarry goes on by itself. The deferred
  queue is not needed while chunks are loaded; with the setting off the quarry waits.
  The original power-grid load-shedding groups
  (`shed` status) are also omitted because the 1.7.10 controller configuration has no shed
  order; the unused text was removed.
- **GT ores and tile entities**: GT5U ores can be tile entities without an inventory; the quarry
  only skips tile entities that hold items (inventories with contents) or are network blocks, and
  takes drops from the block itself with the tier's virtual pickaxe and Fortune/Silk Touch.
- **Chunk border/height**: world min Y is 0 and max Y 255 (1.7.10 build height), not -64/320.
- **Big/Huge harvesters, Sky Sensor, Star Logbook, Meteors, Craters, Stellar Cradle**: out of
  this task's scope; not built.
- **Server config / commands**: `power` comes from the existing Controller config; harvest
  speed/energy, photon output/range, conjunctions, survey bonus and no-sky are constants with
  defaults matching 1.7.3 (settable in tests), not yet a config file or command.
- **Spyglass/Star Chart forecast**: the Star Chart window is client-only and does not pause the
  game; it shows the map, object list, conjunction, moon countdown and photon forecast.
