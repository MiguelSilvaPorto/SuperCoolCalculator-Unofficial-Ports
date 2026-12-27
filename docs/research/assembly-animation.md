# Assembly animations of the star machines

Study for the 1.7.10 port and record of what the port draws, based only on Super Cool
Calculator 1.7.3 (MIT, XxRonaldxX). Original paths are relative to
`fonte-1.7.3/de/scc/calculator/`; model JSON and textures are under
`x/assets/scc/models/block/` and `x/assets/scc/textures/`. Nothing here was observed in a
running game; the numbers come from the decompiled 1.7.3 sources and the original model files.
"No" in a "port" column means the state before this task started.

## 0. Common rules

### Time source and sync

| Rule | Original 1.7.3 | Port before this task | Port after this task |
|---|---|---|---|
| Animation clock | `level.getGameTime()` (total world time; not changed by `/time set`) + partial tick | `getTotalWorldTime() + partialTicks` in the harvester and quarry; forge had no renderer; great crafter used a 1200-tick wrapped clock and had no `formedAt` | All renderers use `getTotalWorldTime() + partialTicks` for animation and `getWorldTime()` only for sky-object positions (`SkyObject.turn(dayTime, partialTicks)`), as the original does. |
| `formedAt` value | `getGameTime()` at the tick the survey changes to formed, in the block entity | Harvester and forge already set and save `FormedAt`; great crafter did not exist on the server | Harvester core/masts, Star Forge core/frames/pylons and Great/Huge Crafter core/parts all set `formedAt` on the server when formation changes and save + sync it. |
| Reach clients at forming | `sync()` writes a block entity update | Harvester and forge synced `FormedAt`; harvester survey was 10 ticks late and single harvester missed only the next 10-tick survey; great crafter had no `formedAt` | Single harvester surveys every tick, great harvesters every 5 ticks (original), great crafters every 10 ticks (original); formation changes call `markBlockForUpdate()` and `markDirty()` so the description packet with `FormedAt` reaches clients immediately and the chunk saves it. |
| No replay on chunk load | Star Forge/harvester save `FormedAt`; GreatCrafter in 1.7.3 only set a client-side timestamp when the synced `complete` flipped, so a chunk reload or late player replayed the 30-tick ring | Harvester/forge safe; great crafter impossible to replay because it had no animation | Client timestamps come only from saved/synced `FormedAt`, never from a client-side transition, so loading a chunk or a second player arriving later sees the structure already at its current stage. |
| Broken and rebuilt | `formedAt` set again each time formation flips false→true | Harvester/forge yes; great crafter missing | Yes for all: breaking clears formed metadata/state; rebuilding sets a new total-world-time timestamp. |
| `/time set` | Game time does not change; sky direction changes because `getDayTime()` changes | Harvester/forge/quarry use total world time for animations; great crafter used total world time but with `% 1200` | Animation stages are functions of total world time − `formedAt`; only aiming/beam directions use day time. |

Partial ticks are added to the total world time before subtracting `formedAt` and before
evaluating all idle sine waves. A `formedAt` of `-1000` means "never formed" and must not show
a starting assembly; unformed structures draw only their preview ghosts where the original has
them.

### GL state and batching

1.7.10 has no model/shader pipeline for these parts: every TESR uses fixed-function OpenGL,
`Tessellator`, and `BlockRenderer` lightmaps. All renderers push `GL_ENABLE_BIT`,
`GL_COLOR_BUFFER_BIT`, `GL_DEPTH_BUFFER_BIT`, `GL_CURRENT_BIT`, `GL_LIGHTING_BIT`,
`GL_TEXTURE_BIT`, `GL_FOG_BIT`, `GL_ALPHA_TEST`, the matrix stack, and the bound texture,
and restore them in `finally`. Depth mask, blend function, shade model, texture environment
and colour are restored explicitly where GL `pushAttrib` is not portable (compatibility
profile via Angelica or other coremods). No per-frame model parsing: original model JSON is
baked once into static float arrays; no `Random`, `Vec3`, matrix or buffer object is created
per frame where a primitive or cached scratch can be used.

### Hidden blocks and Angelica

The 1.7.3 block states hide or shrink the blocks replaced by TESR geometry:

| Block | Unformed model | Formed model |
|---|---|---|
| `star_forge` | `star_forge.json` | `star_forge/hidden.json` (empty; TESR draws `base`) |
| `star_forge_frame` | `star_forge_frame.json` | `hidden` + optional `frame_port` per cable link |
| `focus_pylon` | `focus_pylon.json` | `hidden` (TESR draws pedestal + `arm`) |
| `sky_harvester` | `sky_harvester.json` | `hidden` (TESR draws `foot` + two `lattice` + four `arm` + lens/gimbal) |
| `harvester_mast` | `harvester_mast.json` | `hidden` (TESR draws the tower lattices) |
| `big_sky_harvester` / `huge_sky_harvester` | `big_sky_harvester.json` / `huge_sky_harvester.json` | `hidden` (TESR draws `foot`, masts, dish, spires) |
| `harvester_mirror` | `harvester_mirror.json` | `harvester/deck.json` + optional `frame_port` |
| `crafter_lattice` | `crafter_lattice.json` | `crafter_lattice_formed.json` + optional ports |
| `crafter_spire` | `crafter_spire.json` | `crafter_spire_formed.json` |
| Big/Huge crafter core | `great_crafter_<tier>.json` | `great_crafter_<tier>_formed.json` (active texture swap while working) |

In 1.7.10 the equivalent is: the formed core/frame/pylon/harvester-core/mast ISBRHs must
return `true` and emit no quads at all, while `isOpaqueCube()` and `renderAsNormalBlock()`
stay `false` and light opacity stays 0 so neighbours' faces are still emitted. If an
invisible formed block still claimed to be an opaque cube (or an ISBRH left its old box in
place), Angelica's chunk face culling would omit the touching faces of the neighbours: a
hole around the machine, or a face drawn both by the block and by the TESR. Formed mirrors,
lattice and spire blocks keep their smaller models, so they are drawn by the ISBRH exactly
once. The preview (ghost) models are translucent ISBRH/TESR geometry and are never written to
the world.

## 1. Small Sky Harvester

Files: `client/star/SkyHarvesterRenderer.java`, `client/star/HarvesterClient.java`,
`star/SkyHarvesterBlockEntity.java`, `star/HarvesterMastBlock.java`.

### Parts and model space

`SkyHarvesterRenderer.render`: if `size() > 1` delegate to `GreatHarvesterRenderer`; otherwise:

1. `lensHeight = 3.15` (feet at the block origin; lens centre at `(0.5, 3.15, 0.5)`).
2. Lens (`harvester/lens` model, three crossed/rotated crystals): 0.5 scale, bright full
   light `0xF000F0`, tinted with the lens tier colour (Singularity `2759226 = 0x2A1A3A`;
   other tiers use `tier.color() & 0xFFFFFF`).
   Position `y = lensHeight + sin(time*0.06)*0.03`; rotation `Y = time*1.5°`,
   `X = time*0.7°` (when animations are off: `Y=30°`, `X=20°`, no bob).
   Gimbal: three `star_forge/ring` parts at scale `0.62, 0.52, 0.42`, tilt `90°, 62°, 24°`,
   spin signs `+1, -1.35, +1.8`, speed `3.2°/tick` while beams are on, `0.6°/tick` idle;
   ring colour is lens colour while working, else mixed 45 % toward `0x202830`
   (`2107440`). If `beams()==0` a soft glow billboard radius 0.35 alpha 0.25 is drawn at the
   lens (the original draws this only when no beams; beams draw their own core glow).
3. Beams when `lens != null`, `beams()!=0`, `!beamsHidden` and animations on:
   - direction from `SkyObject.direction(turn(dayTime, partial))`, `heightFactor`.
   - width `(0.07 + 0.09*hf) * factor`; factor 1.0 for single, 1.5 big, 2.2 huge.
     alpha `min(1, 0.45+0.4*hf) * (0.55+0.45*visibility)`; Neutron multiplied by
     `0.6+0.4*|sin(time*π/20)|^6`; visibility from `SkyObject.visibility(celestialAngle, rain)`.
   - near ribbon from lens + dir*0.22 to lens + dir*24.0; far from 24 to 256. Singularity
     lens: dark core `#140A1E` width ×1.6→2.4 near, ×2.4→6 far, alpha 0.95→0.85 near and
     0.85→0 far; coloured core width ×0.35→0.5 near/×0.5→1.2 far alpha 0.9→0.6 near and
     0.6→0 far. Other lenses: white-mixed 15 % colour, width ×1→1.5 near, ×1.5→5 far, alpha
     `v→0.85v→0`; plus wide faint ribbon colour width ×3→4 alpha 0.25v→0.15v. Texture scroll
     rate `-time*0.035` (U) and U+6 near / U+64 far.
   - Singularity far beam is a 10-segment arc: side = dir × up (`up=(0,1,0)`, or `(1,0,0)` if
     `|dir.y|>0.95`), amplitude `7*(0.75+0.25*sin(time*0.05))`, offset `sin(t*π)` at
     distance `24+t*232`.
   - Core glow at lens: billboard radius `0.55*factor*(0.8+0.2*sin(time*0.25))` colour lens
     tier (Singularity warm `0xFFAE58`), alpha 0.75, plus white radius `0.22*factor`, alpha 0.9.
4. Tower when `isFormed()`:
   - light from block above at `y+3`; `towerColour`: no lens `0x2A3A48`; else lens tier colour
     mixed 45 % with `0x202830` when not working, or `0.85+0.15*sin(time*0.3)` scaled while
     working (Singularity `0xFFAE58`).
   - `harvester/foot` at the core block; two `harvester/lattice` at `y=1` and `y=2`, each
     rotated around Y by `spin = time*0.35 % 360°` (even/odd lattice direction is the same
     positive spin in the renderer loop; the lattice model is symmetric).
   - four `star_forge/arm` at `y=3`, positioned on a circle of radius 0.4 around
     `(0.5,3,0.5)` at angles `spin + 45° + 90°*k`; yaw points away from the centre:
     `atan2(-(0.5-x), -(0.5-z))`; pitch angle
     `fold = -85° + 61° * easeBack(clamp01((time - formedAt)/30))`,
     plus `4°*sin(time*0.2 + k*1.6)` while working. Scale 0.34. `easeBack(t)` with
     overshoot 1.4 (`1 + 2.4*(t-1)^3 + 1.4*(t-1)^2`); at 0 ticks the arms depend at −85°,
     at 30 ticks at −24° (overshoot then settle). When animations are disabled the fold is
     complete.
   - Shockwave while `0 <= since < 18`: two flat `shockwave` discs at `(0.5,0.3,0.5)`,
     `t_k = (since - 5k)/13`, radius `0.3 + 1.6*(1-(1-t)^3)`, colour `0x8FE0FF` alpha
     `0.9*(1-t)`.
   - Working sparkles: three billboards rising from `y=0.95` to `3.10` over
     `frac = (time*0.025 + k/3) % 1`, radius 0.26 tier colour + 0.1 white, alpha
     `sin(frac*π)*0.85`.
5. Idle rest: no tower shockwave after 18 ticks; arms keep at −24° plus a tiny idle sway?
   The original single tower arm has no idle sway (only working adds `4*sin`). Lens bob,
   gimbal spin (idle 0.6), lattice spin continue. Taking apart: when the core or a mast is
   broken the formed bit clears; the tower disappears immediately (no fold-away animation in
   the original), beams stop because `beams` becomes 0 next status tick; the lens stays
   floating over the core.

### Sounds, particles, light (client)

- Server: forming plays `forge_charge` (volume 0.8, pitch 0.8) and burst kind 0 at
  `(x+0.5, y+1, z+0.5)`; collecting matter plays `harvester_collect` at `skyCheck` (pitch
  `0.8+ordinal*0.12`); Neutron pulse plays `harvester_pulse` (0.35, 1.0); lens insert plays
  `lens_insert` (0.6, 1.0). Light: core 6, mast 13 while harvesting (`LIT` metadata bit).
- Client (`HarvesterClient.tick`, only within 64 blocks of the core): while beams exist,
  marks every reached sky object lit for 30 ticks (used by the sky renderer overlay), plays
  a looping `harvester_beam` hum at volume `0.12 + 0.06*bitCount(beams)` at the lens; with
  probability 1/3 per tick, dust particles near the lens along each active beam direction
  (distance 1.5–5.0, velocity `-dir*dist/12`, object colour).
- Original outer distance: renderer `getViewDistance() = 256`; render bounding box is the
  block expanded by 4 blocks upward, extended to the five beam endpoints at 256 blocks and
  padded 10 blocks (small) / 34 (big).

### Port before this task / gaps fixed

Port had a floating lens **item icon** (billboard, not the 3D lens model), a simple glow,
a glow-only “gimbal”, beams (except texture scroll, neutron pulse alpha and lens factor
were present), and a hum re-played every 18 ticks. It had **no** foot/lattice/arm models, no
30-tick fold, no shockwave, no rising sparkles, no tower colour modulation, no hidden formed
blocks (the ISBRH kept drawing the full core and both masts over the tower), no client dust
particles, no looping sound instance, no 3×3/5×5 sizes or mirrors, and a hard-coded 64-block
bounding box instead of the original beam-inclusive box. After this task the port implements
all of the above.

## 2. Big and Huge Sky Harvester

Files: `client/star/GreatHarvesterRenderer.java`, `star/GreatHarvester.java`,
`star/SkyHarvesterBlockEntity.java`, `star/GreatHarvesterBlock.java`,
`star/HarvesterMirrorBlock.java`.

### Structure and parts

- Big: core `big_sky_harvester` (size 3, light 7), reach 1 (8 `harvester_mirror` blocks
  around the core at the same Y), 3 `harvester_mast` blocks above the core.
- Huge: core `huge_sky_harvester` (size 5, light 9), reach 2 (24 mirrors), 5 masts.
- Survey looks at the ring and mast column only in loaded chunks (returns null if a needed
  chunk is not loaded), and scans radius `reach+2` for another great harvester core whose own
  reach overlaps; an overlap is `blocked`. Formation sets `FORMED` on core, all mirrors and
  all masts; masts are hidden and replaced by TESR tower, mirrors show the lower `deck` model.
  Breaking the core or a required part unforms the rest. Big/huge cannot form with a
  vertical/horizontal structure; the recipes are crafting `harvester_mirror` (4) and Star
  Forge `big_sky_harvester` / `huge_sky_harvester`.
- Factors (server config defaults): matter ×4 (big) / ×12 (huge), photons ×8 / ×25, energy
  `max(1, matterFactor*0.75)` = ×3 / ×9. Lens height 6.1 / 10.2. A great harvester reports
  `incomplete` before `nolens` when unformed (original order).
- Renderer: `SkyHarvesterRenderer` delegates to `GreatHarvesterRenderer.render`, then draws
  beams from `fanPoint` (lens + aim*(14 big / 24 huge)) with lens factor 1.5 / 2.2 when
  formed, beams active, lens present, not hidden and animations on.

### `GreatHarvesterRenderer.render` order and parts

Let `gameTime = totalWorldTime + partial`, `since = anim ? gameTime - formedAt : 1000`.
Parts: `harvester/foot` (core base), `harvester/lattice` (mast), `harvester/crown`,
`harvester/strut`, `harvester/petal` (mirror dish), `sky_harvester/rim`, `sky_harvester/corner`,
`harvester/spire`, `star_forge/ring` (gimbal rings), `harvester/lens`, plus effect textures.

1. Deck (distance LOD ≥1): `rim` along every edge block of the ring (each ring block gets
   rim facing outward: north/south 0°/180°, west/east 90°/270°), four `corner` pieces at
   the four ring corners, at block y=0. All tinted tower colour, lit at `masts+1` above the
   core.
2. Masts (`mast` progress): `foot` at the core; for mast index i=1..masts:
   `ease((since - 4 - i*5)/8)`; if p>0: translate `(0.5, i-(1-p), 0.5)`, Y rotation
   `((i%2==0 ? -1 : +1)*spin) + (1-p)*90°`, vertical scale `max(0.05,p)`, horizontal scale
   1.15 (big) / 1.35 (huge), draw `lattice`.
   Crown: `ease((since - 4 - (masts+1)*5)/8)`; translate y `masts+1-(1-p)*0.8`, Y rotation
   `spin*0.5`, scale `(1.35 big / 2.1 huge)*(0.4+0.6p)`, draw `crown`.
   Struts (LOD≥2): `ease((since-12)/22)`; four diagonal struts from ring inner corner points
   `(0.5±(reach+0.18), 1.15/0.55, 0.5±(reach+0.18))` to mast top
   `(0.5±(0.7/0.38), masts+0.95, ...)`, thickness 1.5/1.1; huge adds four lower struts from
   ring corners y=0.3 to `(0.5±0.55, masts*0.55, ...)` thickness 1.25; each `strut` is
   scaled along the segment (length = distance) and oriented from +Y by `rotationTo`.
   All `lattice/strut` use `towerColour(lens, working, time)`: no lens `0x2A3A48`; lens tier
   colour mixed 45 % with `0x202830` when not working; while working scale brightness by
   `0.85+0.15*sin(time*0.3)`. Photon mode uses gold `0xFFC94A` in `colour()`.
3. Dish: pivot `(0.5, masts+1.4, 0.5)`; the whole dish group is rotated by `dishTurn`:
   aim direction = normalized sum over active beam objects of
   `SkyObject.direction(turn(dayTime, partial)) * heightFactor`; smoothed once per game tick
   by `0.05` toward the target per block entity (starts at target). Tilt angle
   `min(30°, acos(clamp(aim.y,-1,1))*0.55)` around axis `normalize((aim.z,0,-aim.x))`.
   `lensPos = pivot + dishTurn*(0, lensY-pivotY, 0)`.
   Rings: big has one ring (8 petals, inner 0.36, length 1.5, tilt 34°, rise 0.3, spin
   1.0); huge has two (8 @ inner 0.62, length 1.95, tilt 26°, rise 0.75, spin 1.0; and
   12 @ inner 2.3, length 1.7, tilt 50°, rise 1.6, spin −0.7).
   `dishStart = 8 + (masts+1)*5` (big: 28, huge: 38 ticks). For each petal index j:
   `p = clamp01((since - dishStart - j*1.6 - ring*8)/22)`. Draw if `p>0` or
   `since>=dishStart`. Tilt angle
   `-78° + (tilt+78°)*easeBack(p)`; if working add
   `2.5°*sin(time*0.08 + j*0.9 + ring)`. Y rotation `spinAngle*ring.spin + 360/count*(j + ring*0.5)`
   where `spinAngle = time*(working?0.6:0.15)%360`; translate `(0.5, dishBase - (huge?0.75:0.3) + rise, 0.5)`,
   rotate Y, translate `(0,0,-inner)`, rotate X by tilt, scale by `length`, translate
   `(0,0,-1)`, draw `petal`. Working colour mixes toward white by
   `(max(0, cos(rad(yRotation) - time*0.09*(ring==0?1:-1)))*0.55)^2`.
   Working ground glow: at `(0.5, dishBase+(huge?0.9:0.35), 0.5)` a flat glow radius
   `huge?3.6:1.8`, alpha `0.55*(0.75+0.25*sin(time*0.12))`.
4. Orbit rings (huge, lens progress >0): two rings radius `4.2*p` and `3.8*p`, tilt
   ±14°/−11°, rotating with time (0.5 idle/working), 32 segments of `laser` ribbon width
   0.22, plus (working) 4 glow points per ring (0.45 colour + 0.15 white). Height
   `dishBase(5)+1.5 + ring*0.4`.
5. Lens: `lens progress = ease((since - dishStart - 22)/10)` (big: 50–60 ticks, huge:
   60–70). Scale `(huge?1.9:1.15)*p`; lens model at `(0.5, lensY + working?sin(time*0.05)*0.06:0, 0.5)`
   with Y `time*1.2°`, X `time*0.55°` (idle 30°/20°), tint crystal `0x2A1A3A` for
   Singularity, gold while photon mode and working, otherwise tier colour. Gimbal rings:
   huge 4 at scales 2.3, 1.95, 1.62, 1.32, tilts 90°,62°,28°,0°, spins 1,−1.3,1.75,−2.2;
   big 3 at 1.3, 1.08, 0.88, tilts 90°,60°,24°, spins 1,−1.35,1.8; speed 2.6 while
   working, 0.5 idle. Lens glow: working two billboards (radius 1.15*(huge?1.9:1)*pulse
   colour alpha 0.7, pulse=0.85+0.15*sin(time*0.22); white 0.42*(huge?1.9:1) alpha 0.95);
   idle one billboard 0.6*(huge?1.9:1) alpha 0.3.
6. Satellites (huge, lens p>0, working, LOD2, lens present): three small petals orbiting at
   radius 2.75, inclined 18°, angle `time*0.9%360 + 120*k`; a laser ribbon from satellite
   to lens (width 0.12→0.06, colour→white), a glow billboard 0.55, and a `petal` model
   0.7 scale tilted -90° at the satellite.
7. Spires (huge, spires progress >0): four `spire` models at ring corners, y
   `0.19 - (1-p)*3.1`, scale (1.15, 1.55, 1.15). When done, glow billboard at the top
   (y+1.85*1.55; radius 0.35 idle/0.7 working; colour alpha 0.4/0.9). Working LOD2: two
   `laser` ribbons from spire top toward the lens with a wobbling midpoint
   `(top+lens)/2 + (0.25*sin(...), 0.9+0.4*sin(...), 0)` and a 0.3 white glow at the
   midpoint; alpha/width vary with `0.45+0.5*(0.5+0.5*sin(time*0.7+corner*2.1))`.
8. Sparks (done, working, LOD2): on every 2nd/3rd petal tip, particle `frac =
   (time*0.03 + j*0.37 + ring*0.5)%1`, position `petalTip + (lens - petalTip)*frac²`, radius
   `huge?0.22:0.16` colour and 0.07 white, alpha `sin(frac*π)*0.9`.
9. Build light (`since` in [0,90]): two shockwave discs at `(0.5,0.35,0.5)` with
   `t=(since - 6k)/18`, radius `0.5 + (reach+2.5)*(1-(1-t)^3)`, colour `0x8FE0FF`, alpha
   `0.9*(1-t)`; a light orb dropping from `y=0.6` to `lensY` between `since=4` and
   `since=dishStart+22` (radius `huge?0.9:0.6`, colour `0x8FE0FF` alpha 0.9 + white 0.25), then
   a white shockwave billboard at lensY during `since=dishStart+22..+40`, radius
   `0.5 + (reach+2.5)*1.4*t`, alpha `0.85*(1-t)`.
10. Working beams/effects (done, working, beams visible, animations on):
    - pulses at LOD2: 4 billboards rising from `0.9` to `masts+0.6+0.9` with
      `frac=(time*0.02+k/4)%1` (reversed in photon mode), radius `huge?0.45:0.32`, alpha
      `sin(frac*π)*0.85`, plus white 0.13.
    - focus sparks at LOD2: 10 tiny billboards spiralling within `(huge?1.6:0.9)` about lens
      (`angle=time*(0.11+0.013k)+2.4k`, `spin=...`; radial `frac=(time*0.05+0.1k)%1`),
      radius 0.09 white + 0.2 colour alpha `0.7*(1-frac)`.
    - main beam from lens along aim to `fanPoint` (14 big / 24 huge): a `beam` ribbon from
      pivot+aim*0.4 to lens (width 0.5*f→0.2*f, alpha 0.15→white 0.85); bright ribbon from
      lens+aim*0.4*f to fanPoint (width `0.42*f`→×1.6, colour to white, alpha 0.95→0.8);
      wide low ribbon ×3.2→4.5 alpha 0.3→0.18; glow billboards at fan point 1.4*f alpha 0.6
      and 0.5*f white 0.85; at LOD1: 4/6 glow dots travelling back along beam, and 22/36
      helix dots around each of 1/2 strands (`angle=±time*0.12 + i*0.55`, radius
      `(0.55+0.6*t)*f`); photon spill beam from fanPoint 200 blocks further, width
      `0.5*f`→`1.26*f`, alpha 0.6→0. (colour gold mixed white 30 % in photon mode, else part
      colour mixed white 25 %); photon shockwave rings (3, radius `0.8+1.8*p`, alpha
      `0.8*(1-p)` gold) at LOD2 working.
11. Preview when unformed: if the player holds the core, a mirror or a mast item within 24
    blocks (distance squared ≤576), translucent ghost blocks for missing mirrors in the
    ring (scale 0.96, alpha `0.32+0.14*sin(time*0.15)`) and missing masts above the core
    (`*0.85` alpha), no ghosts on blocks that already are the right part or not replaceable.

### Port before / after

Port had no big/huge blocks, mirrors, survey or renderer at all (task 37 explicitly left
them out). After this task the port has the two core blocks, `harvester_mirror`, the
survey/unforming/factors/recipes/names, the full `GreatHarvesterRenderer` parts, preview
ghosts, beams with fanPoint and lens factor, and the client particles/sound.

## 3. Star Forge

Files: `client/star/StarForgeRenderer.java`, `client/star/ForgeClient.java`,
`star/StarForgeBlockEntity.java`, `star/StarForgeBlock.java`,
`star/StarForgeFrameBlock.java`, `star/FocusPylonBlock.java`.

### Parts and hidden blocks

Core at `(x,y,z)`, frames at the eight horizontal neighbours, pylons at the four corners
`CORNERS = {(-1,-1),(1,-1),(1,1),(-1,1)}` one block above. When formed, core, every frame
and matched pylons switch to the empty model and the TESR draws:

- `star_forge/base` at core block origin: one model spanning 3×3 blocks (−1..2 in X/Z),
  containing the nine 3×3 base tiles (0..3 high), the corner pedestals up to 11/16, the
  inward trims, vents, pipes, conduits, crucible, central 12-pixel block and pylon feet.
  Light from the block above the core; tinted faces (vents/crystals/conduits) use
  `glowColour(core, time, charging, tierColor)`; untinted white.
- `star_forge/arm` once per present pylon corner. Transform (original `armMatrix`):
  corner origin `cornerX<0 ? -0.75 : 1.75`, same for Z, at `y=0.6875`; yaw
  `atan2(-(0.5-cornerX), -(0.5-cornerZ))`; pitch by `-armAngle`; then translate
  `(-0.5,0,-0.5)` in model space.
- `star_forge/ring` two rings at `(0.5,1.75,0.5)`:
  first scale `unfold`, rotation `Y = time*ringSpeed %360` (working: `6+26*progress`; idle
  `1.2`), `X = 12° + (anim?6°*sin(time*0.03):0)`; second scale `0.72*unfold`, `Y = -1.4*Y`,
  `X = 58°`. Fullbright, tinted faces glow colour.
- Upper light `glowColour`: while charging scale tier colour by
  `0.85+0.15*sin(time*0.6)`; in the 20 ticks after `doneTick` mix tier colour toward
  `0x3A7690` (`3831440`); otherwise scale `0x63C8F0` (`6539504`) by
  `0.6+0.15*sin(time*0.05)`.
- `renderWork`: item in work slot 0 (else output slot 2) floats at
  `y = charging ? 1.35+0.4*chargeProgress : 1.3`, bobbing `sin(time*0.08)*0.04`, Y rotation
  `time*(charging ? 4+14*progress : 2)`, scale 0.5, fullbright FIXED item render.
- `renderIdle` when `pylonCount>0 && !charging`: billboard at each pylon tip (0.18+0.05*p
  radius, tier colour alpha 0.35+0.2p, `p=0.5+0.5*sin(time*0.1+corner*1.7)`); when formed a
  focus glow `0.22+0.06*p` colour `0x8FDEFF` alpha 0.45+0.2p + white 0.07 alpha 0.8.
- `renderAfterglow`: for 40 ticks after `doneTick`: first 10 ticks a flash billboard at
  focus (`1.2*(0.6+0.4*(1-dt/10))` normal, `3.5*...` supernova/collapse; colour mixed 60 %
  white, collapse warm `0xFFAE58`, alpha `1-dt/10`); non-normal events: expanding
  shockwave flat disc over 40 ticks, radius `0.5+7*sqrt(dt/40)`, alpha `(1-dt/40)^1.5`;
  supernova gold `0xDDEBFF`? (`14544639 = 0xDDEBFF`) + tier colour, collapse dark inner
  `0x0A0512` (`656658`) + warm ring `0xFFAE58`.
- Upgrade orbs around focus (`renderUpgradeOrbs`): `overclock + regulator` orbs (max 8) at
  radius `1.05*unfold`, y `1.2+sin(angle*2+index)*0.08`, angle
  `time*(charging ? 0.09+0.1*progress : 0.035) + index*2π/n` (idle default 0.4); overclock
  colour `0xFFA8A8`? (`16752680 = 0xFFA8A8`), regulator `0x50D3F0`? (`5298416 = 0x50D9F0`);
  radius `0.3*(charging?1.25:1)*(0.85+0.15*sin(time*0.3+i))`, alpha 0.55 + white 0.11
  alpha 0.95.

### Unfold, working and events (exact time curves)

- `armAngle`: `t = clamp01((time - formedAt)/30)`; if animations off `24°`; else
  `-75° + 99°*easeBack(t)` plus, while charging, `5°*chargeProgress + 1.5°*sin(time*0.9+corner*1.3)`
  else `1.2°*sin(time*0.04+corner*1.7)`. At 0 ticks arms are at −75° (folded inward);
  they overshoot slightly and settle at 24° at 30 ticks.
- `ring unfold = ease(clamp01((time - formedAt - 14)/20))`: rings hidden before 14 ticks,
  grow from 14 to 34 ticks (starts at scale 0, ease-out cubic).
- Formation shockwave: `since < 18`: two flat shockwave discs at `(0.5,0.25,0.5)`,
  `t=(since-5k)/13`, radius `0.4+2.2*ease(t)`, alpha `0.9*(1-t)`.
- Charging:
  - progress `pg = clamp01((time-startTick)/max(1,duration))`;
    `charge = min(pg, chargePermille/1000 + 0.05)` (lead so the animation visibly reaches
    full slightly before the server).
  - tier colour `(charging ? tier : doneTier).color()`.
  - work item rotation speed and charge adjust arm angle/ring speed/focus size as above.
  - beam lines (unless shaders active) from each pylon tip to focus `(0.5,1.75,0.5)`:
    laser ribbon width `0.09+0.06*charge`→×0.6, colour mixed 35 % white alpha
    `0.95*(0.8+0.2*sin(time*1.7+corner*2.1))`, white end, U `-time*0.15`, U+2.
    glow ribbon width ×4→×3, colour alpha 0.25→0.35; billboard at tip 0.3*p alpha 0.8.
  - `arcs` (formed and anim): per pylon and three rim points at `y=0.56`, radius 0.36,
    angle `2π*k/3 + floor(time/6)*1.3`: each arc is a broken lightning from tip/rim point to
    focus, regenerated every 2 ticks: two candidate arcs if charge >0.66 else one; seed
    `floor(time/2)*7919 + seedIndex*104729 + candidate*31`, enabled if
    `rand.nextFloat() <= 0.45+0.5*charge`; alpha `(1-frac)*(0.7+0.3*charge)`; width 0.05;
    6 segments with lateral wobble radius `0.06+0.12*charge`; colour mixed 60 % white →white.
  - focus plasma (not collapse): billboards at focus: glow radius
    `(0.12+0.38*charge)*3.2` colour alpha 0.35; plasma `*(1.4)` colour alpha 0.95 rotated
    `-time*0.05`; plasma ×1.15 mixed 40 % white alpha 0.8 rotated `+time*0.05*1.7`; glow
    ×0.9 white alpha 0.9; Neutron/Supernova adds pulse glow radius `×4.5` colour `0xE6F4FF`?
    (`15135999 = 0xE6F4FF`) alpha `0.3*|sin(time*π/8)|^8 * (1.6*spike)` while supernova
    last 14 ticks grows `charge` by `1+1.6*(1-remaining/14)^2` and mixes toward white.
  - Collapse last 32 ticks: `renderCollapse` with `u = remaining/32` (remaining counts down);
    `v=1-u`; glow billboard radius `0.9*max(0,1-v*1.4)+0.1` colour alpha; second warm glow
    `0.9+0.5*v` alpha `0.35*v`; black hole disc radius `r = v<0.85 ? 0.35+0.75*v :
    0.99*(1-(v-0.85)/0.15)`; if r>=0.02 draw hole texture 32-frame strip with
  `anim = v*32*0.1 + (v*32)^2/32` (if anim) frame `floor(anim)%32` + fractional blend,
  alpha `min(1, v*2.5)`; the 1.7.10 port uses the original 32-frame strip
  `star_black_hole.png` (copied from `sky_black_hole.png`, 256x4096) as a half-height
  billboard, equivalent to the original non-shader fallback.
- Preview ghosts: player holds frame or pylon item within 16 blocks (distance squared ≤256);
  when unformed draw ghost frames for all 8 ring positions not already frame and
  replaceable; for each corner whose frame exists and whose above is replaceable, draw ghost
  pylon above; scale 0.96, alpha `0.32+0.14*sin(time*0.15)`; line box around shape
  (`0.45,0.9,1.0`, alpha `min(1, alpha*2.2)`).
- Client particles (`ForgeClient.tick` while charging and within 48 blocks): per pylon
  (1/3 chance per tick) dust particle at pylon tip moving toward focus (velocity
  `(focus-tip)*0.09`, colour tier); during collapse last 36 ticks 4 reverse-portal particles
  per tick at radius 2.5–4.5 around focus moving inward; during supernova last 14 ticks 50 %
  chance an end-rod particle at focus with small random speed.
- Light: core light 8 idle, 15 charging; pylon light 5; frames no light; the original also
  renders `neoforge_data` fullbright on crystals/vents (handled by baked model flags).
- Sounds: forming `forge_charge` 1.0/0.6 + `forge_complete` 0.8/0.55 + burst kind 1 at
  `(x+0.5,y+0.6,z+0.5)`; begin `forge_laser` 0.8/(0.9+0.3*tierStep) + `forge_charge`
  0.7/(0.85+0.3*tierStep); supernova/collapse warning 14/32 ticks before end at 1.2/1.0;
  normal finish `forge_complete` 0.9/(0.9+0.3*tierStep); finish burst kind 2/3/4.
- Taken apart: breaking core clears formed on all frames/pylons and drops slots; breaking
  a frame or pylon is caught by the next 10-tick survey (`incomplete`).

### Port before / after

Port had only the ISBRH boxes (unformed and formed) and no TESR, no animated parts, no
hidden formed blocks, no preview, no particles, no bounds (default 1-block box) and no
view-distance override. After this task: original baked models for core/frame/pylon/base/
arm/ring, formed blocks hidden in the ISBRH (opaque=false, no quads; Angelica safe), full
TESR in the original order/timing, hidden block states preserved on unform, preview ghosts,
particles, full GL restore, 96-block view distance and the original inflated ±8 box with
+3 blocks above (`y-2..y+6`).

## 4. Big and Huge Calculation Crafters

Files: `client/star/GreatCrafterRenderer.java`, `star/GreatCrafterBlockEntity.java`,
`star/Multiblock.java`, `star/MultiblockDeckBlock.java`, `star/MultiblockPillarBlock.java`,
`network/CalculationCrafterBlockEntity.java`.

### Structure and models

Big = size 3, reach 1, 8 `crafter_lattice` around the core + 4 corner spires 1 high
(one `crafter_spire` above each ring corner); Huge = size 5, reach 2, 24 lattices + 8
spires (two high). Survey checks loaded chunks, marks overlapping cores `blocked`, and
re-checks every 10 ticks (re-applies FORMED every 40). Formed blocks are **not hidden**:
core uses `great_crafter_<tier>_formed` (0..6 platform + 6..12 core, active texture swap),
lattice uses `crafter_lattice_formed` (0..6 platform), spire uses `crafter_spire_formed`
(column 0..16 + an extension down to −10, i.e. into the block below). The TESR adds only
effects and floating items over the formed core.

### Renderer (`GreatCrafterRenderer.render`)

`time = totalWorldTime + partial`, `size`, `reach = size/2`, `pillar = reach`,
`tierColour = BASIC ? 0xE0A63A : tier.color()`, `focusY = size>=5 ? 2.15 : 1.65`,
`focus = (0.5, focusY, 0.5)`, camera-relative vector.

1. Shockwave for 30 ticks after `formedAt`: `p = (since + partial)/30` (original
   `((float)since + var2)/30` where `var2` partial tick), flat shockwave at `(0.5,0.42,0.5)`,
   radius `(reach+1.2)*p`, tint tier colour alpha `0.8*(1-p)`.
2. Four rune-less corner beams at `(±reach+0.5, pillarHeight+1.05, ±reach+0.5)` connecting
   the four corners in a square: laser ribbon width 0.08, alpha 0.7 working / 0.3 idle,
   U `time*0.03`→`+reach*2`.
3. Ground ring: flat shockwave at `(0.5,0.4,0.5)` radius `reach+0.45`, alpha 0.55 working
   / 0.28 idle, rotation `time*(working?1.2:0.3)`.
4. Four corner glows at ring corners y=`pillarHeight+1.05`: billboard radius
   `working?0.42*pulse:0.26`, colour alpha 0.9/0.6, `pulse=0.8+0.2*sin(time*0.9+i*1.7)`;
   while working a laser ribbon from each corner toward focus (width 0.11→0.06, mixed 30 %
   white → white, alpha 0.75*pulse/0.8*pulse, U `time*0.08`→+2).
5. Centre glow billboards: radius `(working?0.75:0.4)*(0.85+0.15*sin(time*0.12))`, colour
   alpha 0.55/0.22; a flat glow radius 0.55 at `(0.5,0.78,0.5)` alpha 0.5/0.2.
6. While jobs exist (`jobInfos` non-empty):
   - first job result item at `(0.5, focusY+sin(time*0.07)*0.06, 0.5)`, scale
     `size>=5?1.25:0.9`, Y rotation `time*3°`.
   - pattern items from first job (`patternCopy` 9 slots, originals only) orbit: `frac =
     time%24/24`, `collapse = frac*frac`; for each non-null slot `k`, angle
     `-time*0.02 + k*2π/n`, radius `(size>=5?1.15:0.8)*(1-collapse)+0.08`, y
     `focusY+0.05*sin(time*0.1+k)`, scale `(size>=5?0.42:0.32)*(1-0.6*collapse)`, Y
     rotation `time*4° + k*40°`; during `frac>0.86` a white glow expands to 0.5+0.7*`q`
     alpha `0.8*(1-q)` at focus (the draw-in flash).
   - up to 12 other jobs orbit at radius `size>=5?2.1:1.3`, angle
     `time*0.035 + k*2π/count`, y `focusY-0.25 + sin(time*0.05+k)*0.12`, scale
     `size>=5?0.5:0.38`, Y rotation `time*2° + k*40°`, with a line ribbon from item to
     focus (width 0.05→0.02, colour alpha 0.35→0.05).
7. Preview when not complete: if player holds `crafter_lattice`, `crafter_spire` or the core
   item within 24 blocks (≤576), translucent ghosts for every missing lattice in the
   square (except centre) and every missing spire in the four corner columns
   (`1..pillarHeight`), alpha `0.32+0.14*sin(time*0.15)`, spires ×0.85; only where the
   current block is replaceable.

Idle: after 30 ticks no shockwave; corner beams/glows/ring/centre glow stay at idle alpha;
no items when no jobs; previews stay when unformed. Working: beams, ring speeds, corner
ribbons and items run. Taken apart: breaking core or any lattice/spire clears FORMED; models
return to their unformed shapes; TESR disappears with the core; there is no take-apart
animation.

### Port before / after

Port had a rough `CrafterRenderer` for all blocks (shapes close to the original, good), but
its TESR only drew two untextured line-loop rings and four `GL_LINES` beams, no shockwave,
no float items, no previews, no formedAt, no sync, no bounding box or view distance; it also
re-drew a fake core box even though the ISBRH already drew the formed core (doubled faces).
After this task: the block ISBRH stays as the single block model renderer (no duplicates),
the TESR implements the original effects/items/previews with baked model/texture effects,
the server records and syncs `formedAt`, and the render box/96-block distance match the
original. The port's crafter jobs are net order plans, not 3×3 grids: result and other job
items are shown; the first-job pattern ring uses the job's plan ingredient keys when
available (original grid not stored by the port's atomic order job).

## 5. Star Quarry

Files: `client/star/StarQuarryRenderer.java`, `network/StarQuarryBlockEntity.java`,
`star/StellarCradleRenderer.java` (not in port).

No assembly animation exists in the 1.7.3 quarry renderer: the core block is always drawn
by the normal block model (facing metadata, active state swaps textures); the TESR draws the
effect frame, star/black hole, beams and flying blocks. Everything is continuous from the
quarry's `running`/`status`/`flights` state.

- Geometry: `starPos`: if `clientOrbital` → `(0.5, 3.5, 0.5)`; else area centre
  `((minX+maxX+1)/2 - coreX, maxY+1 + 4.5+min(6, max(sizeX,sizeZ)/10) - coreY, ...Z)`.
  (The port stores `Area` in absolute coordinates; same formula.)
- Frame (unless orbital and status done, unless `preview` core): top rectangle at
  `maxY+1`, inset 0.02 outside the area, 0.03 above; laser ribbon width 0.13, colour alpha
  `(0.55 idle / 0.9 preview)*(0.75+0.25*sin(time*0.12))`; four corner posts 1.2 high,
  width 0.14→0.02 fading to alpha 0; if previewed, bottom rectangle at `minY-0.02` alpha
  0.45 and vertical corner lines.
- Star (non-Singularity): display colours Basic `0xFFD27A`, Red `0xFF6A4A`, Yellow
  `0xF0BE2C`, Blue `0x5F9BFF`, Neutron `0xD8EAF6`, Singularity `0xB06CFF`. `anim` on:
  rotation `time*0.04`, `pulse=1+0.06*sin(time*0.09)`, base `(0.5+0.06*tierOrdinal)*pulse`.
  Layers: glow `base*3.2` colour alpha `0.4*life`, plasma `base*1.4` colour alpha
  `0.95*life`, plasma `base*1.15` mixed 40 % white alpha `0.8*life`, glow `base*0.9` white
  alpha 0.9; `life = running && !done ? 1 : 0.35`. Rotations +0.04/−0.04 etc.
- Singularity: `VoxelHole` (static voxel core radius 5 voxels of 0.13, 7 tilted rings of
  voxels with angular velocities, two photon rings, glow billboards) rotating at
  `time*0.004`, scale `max(0.5, life)`, built deterministically from seed 1337. The
  1.7.10 port ships the original voxel geometry (`VoxelHole.java`, `star_effect_voxel.png`).
- Orbital beam when `clientOrbital && running`: a vertical beam from star position up 96
  blocks, `0.35→0.9` width, alpha `0.8*(0.6+0.4*|sin(time*0.05)|)` colour→0, U scroll
  `time*0.05`→+6.
- Flights: server records up to 12 mined blocks in the current sync; each flight starts at
  `clientTime + index*2` ticks (`readSyncNBT`). For `elapsed = time - start` (time includes
  partial ticks): >30 remove; <0 wait; `<8`: laser from star to block position (`beam`
  width 0.16→0.1, white→colour, alpha `0.6*(1-elapsed/8*0.5)` + glow width 0.5→0.35 alpha
  0.3→0.25 and billboard at block 0.45 mixed 50 % white alpha 0.8, rotating `time*0.3`);
  `p = clamp01((elapsed-2)/22)`, `pp=p*p`; position = blockCentre.lerp(star, pp) + spiral
  `(cos(p*4π)*(1-pp)*0.9, 0, sin(p*4π)*(1-pp)*0.9)` in world axes; while singularity and
  p<0.9 spawn reverse-portal particles client-side, once per game tick; scale
  `0.45*(1-pp)+0.05` (singularity Y scaled `*(1+p*1.5)`), rotate Y `elapsed*0.25`, X
  `elapsed*0.17`, render the actual block model (not an icon) fullbright.
- Idle mining beam when `running && !done && ACTIVE && flights.isEmpty() && !orbital`:
  from star to centre of cursor block via `area.at(cursor)`, same `beam` helper.
- `shouldRender`: main camera distance to area box (or core block for orbital) ≤160 blocks;
  `getRenderBoundingBox`: core inflated 1, star ±4, area box +0.5 (orbital expands +96 Y);
  `getViewDistance()=160`.

Port before: frame/star/black-hole icon/flights/beam exist in an approximate form, but
flights used block icons instead of block models, ignored partial ticks, used camera axes
instead of world axes for the spiral, had no particles, no VoxelHole, no orbital beam, no
selection frame fill/vertical lines, no preview, frame thickness differed, distance was
512 blocks from the core with a fixed ±64 area box. After this task the quarry renderer
follows the original flight timing/positions, draws block models, adds VoxelHole, orbital
beam, particles, preview fill, area-based 160-block culling and bounding box.

### Stellar Cradle (studied, not part of the port)

`client/star/StellarCradleRenderer.java` is in 1.7.3 but the port has no cradle blocks,
tile entity, menus or recipes (out of scope of the port's sky task). Its structure is
different from the three machines above: a small 3×3 core with four corner coils, or a
big 5×5 deck with pillars (like the great harvester), with formed coils scaling up over 24
ticks and rings/beams/star stages (ignite → star → collapse/supernova/black hole/pulsar).
For a future cradle task the parts (`coil`, `ring`), the 24-tick coil rise, 30-tick
shockwave, stage-driven radii, stage-start clock (`stageStart`) and event afterglow are the
pieces to port; nothing of it is present or changed by this task.

## 6. Pure math classes and tests

No OpenGL, no `Minecraft`, no client classes: `io.github.miguelsilvaporto.sccport.assembly`:

- `AssemblyMath`: `easeBack`, `ease`, `clamp01`, `mix`, `scale`, `towerColourScale`.
- `HarvesterAssembly`: small harvester arm fold/pitch/colour/shockwave/sparkles/lens
  bob/ring spins; great harvester sizes, reach/masts/lens heights/factors, build progress
  (mast/crown/struts/spires/dishStart/petal/lens/done/buildLight), petal transforms and tip,
  pivot/lens/fan point with dish quaternion, orbit ring points, satellite points.
- `ForgeAssembly`: arm angle and corner transform/tip, ring unfold, shockwave, afterglow,
  collapse hole frame/radius, glow colour, upgrade orb positions.
- `CrafterAssembly`: shockwave, corner beam endpoints, ground ring, corner/focus glow
  values, orbit item transform for result/pattern/other jobs, preview ghost positions.
- `QuarryAssembly`: star position, flight progress/position/scale/rotation/beam presence,
  orbital/frame bounds and visibility box.

JUnit tests (`AssemblyAnimationTest`) compute the original formulas independently in the
test for 0, 1, 5, 10, 15, 20, 25, 30 ticks and fractional moments (0.25, 2.5, 7.3, 11.9,
17.5, 22.7, 28.4, 40.5, 55.25, 70.75, 99.5) and compare every quantity within 1e-9. Each
assertion is written so a wrong constant, curve or tick offset fails the test.
`AssemblyModelAssetsTest` checks all 27 part models and effect textures are present;
`GreatHarvesterTest`, `SkyHarvesterCoreTest`, `StarForgeTileEntityTest`,
`GreatCrafterSyncTest`, `MultiblockTest`, `StarQuarryRenderBoundsTest` and
`LoadingBlocksTest` cover formation survey/factors, timestamps, packets and render bounds.

## 7. Reviewer guide: building and photographing

Creative/command shortcuts: all blocks are in the SCC creative tab or `/give` with their
ids (`scc_unofficial:star_forge`, `star_forge_frame`, `focus_pylon`, `sky_harvester`,
`harvester_mast`, `big_sky_harvester`, `huge_sky_harvester`, `harvester_mirror`; the
crafter package ids in `scc_crafters` are registered from the scc_crafters mod, e.g.
`big_calculation_crafter`, `crafter_lattice`, `crafter_spire`; quarry
`star_quarry`/`star_quarry_<tier>`). Use a flat, well-lit void/superflat; set
`/gamerule doDaylightCycle false` and `/time set 6000` so sky beams are visible; stand at
least 8 blocks back and look slightly up for towers, 4 blocks away for the forge/crafter.

### Small Sky Harvester

1. Core at ground `C=(0,64,0)`, two `harvester_mast` at `(0,65,0)` and `(0,66,0)`.
   Put a basic lens in the core and a controller/cable within range (or turn power off)
   to get beams.
2. **Photograph**: immediately after placing the second mast (t=0: arms folded down,
   shockwave starting), t≈5 (second shockwave, arms lifting), t≈15 (arms halfway,
   overshoot approach), t≈30 (fully unfolded, −24°), t≈40 after finishing a piece of
   matter (lens/gimbal/beam; compare `breaker` state no beams too), after removing the top
   mast (tower gone, unformed model visible) and after re-placing it (shown again, no
   stale animation replay after F3+A chunk reload or a second client joining).
3. Check: formed core and masts are invisible (no cube faces through the tower), no holes in
   the ground/neighbours, no doubled faces, arms fold on the 30-tick curve, shockwave two
   rings, rising sparkles while beam active, lens crystal model (not item icon), rings.

### Big Sky Harvester (size 3, reach 1)

1. Core `big_sky_harvester` at `(0,64,0)`; eight `harvester_mirror` at the 3×3 ring
   `[-1..1]×[-1..1]` except `(0,0)` at y=64; three `harvester_mast` at `(0,65..67,0)`.
   Use a lens in the core; light beam.
2. **Photograph**: just formed (t=0, shockwave, light orb at base), t≈8 (first masts
   telescoping up), t≈14 (lattice 2, crown starting), t≈20 (struts extending), t≈28
   (dishStart: petals at −78° and lens still hidden), t≈36 (first petals rotating up,
   second petal 1.6 ticks later), t≈45, t≈50 (dish full, lens unfolding 50–60),
   t≈60 (lens full, done at >70), working (dish tracking a sky object, lens gimbal rings,
   fan point + main beam, pulses/focus sparks/sparks), idle without lens (dim tower),
   and after breaking one mirror (unformed, preview ghosts while holding a mirror/mast).
3. Repeat with the **Huge** (size 5): core `huge_sky_harvester`, 24 mirrors at radius 2,
   five masts; dishStart = 38 ticks, lens 60–70, huge two dish rings, four gimbal rings,
   three satellites, four spires with links, orbit rings. Photograph the same tick set plus
   t≈72 (second dish ring with 12 petals, big orbit rings, satellites at radius 2.75).

### Star Forge

1. Core `star_forge` at `(0,64,0)`; eight `star_forge_frame` at all horizontal
   neighbours y=64; one or more `focus_pylon` at `(±1,65,±1)` (the four corners of the 3×3
   footprint, not above the core's own neighbours); put a valid recipe work item and matter
   in the core to start charging, and leave room above the core clear.
2. **Photograph**: just formed (shockwave at base y+0.25, arms folded at −75°), t≈5,
   t≈15 (arms unfolding, ring starts at 14 ticks), t≈25 (rings unfolding, arms near
   vertical), t≈34 (rings full, arms settle at 24°), idle, charging at 0 %, 50 %, 99 %
   (beams/pylon tips/lasers, plasma focus size, work item float/spin, upgrade orbs if
   overclock/regulator installed), supernova last 14 ticks (white flash + pulse) and
   afterglow 0..40 ticks, collapse last 32 ticks (black hole grows/shrinks) and afterglow,
   normal finish afterglow flash, unformed preview while holding a frame or pylon.
3. Check hidden formed core/frames/pylons (no boxes through the 3×3 base), base covers the
   whole 3×3 platform, one arm per present pylon, no arm on a missing pylon, temporary
   removal of a pylon unforms and re-forms.

### Big / Huge Calculation Crafter

1. Big: core `big_calculation_crafter` (or any tier suffix) at `(0,64,0)`, eight
   `crafter_lattice` at the 3×3 ring y=64, four `crafter_spire` at `(±1,65,±1)`.
   Huge: core `huge_calculation_crafter` at `(0,64,0)`, 24 lattices at radius 2 y=64,
   eight spires at `(±2,65..66,±2)`. Start an order so jobs appear (or assign jobs).
2. **Photograph**: just formed (30-tick shockwave flat disc), t≈15 (mid shockwave), t≈31
   (idle ring/beams/glows), working with one job (result item, pattern ring collapse flash
   at `time%24` >0.86, other jobs on the outer orbit, corner ribbons), idle without jobs,
   preview ghosts while holding a lattice/spire/core item, after breaking a lattice or
   core (unformed models, no TESR items).
3. Check the plugged extension of formed spires into the block below, formed lattice
   platforms, active texture swap, no hole/double face on lattice/spire/core, and that a
   chunk reload/late join does not replay the 30-tick shockwave.

### Star Quarry

1. Place `star_quarry` (Basic) on a flat area facing the work area, set fields to an 8×8×8
   area, give power and a buffer/fill/survey slot; run it. For the Singularity look use
   `star_quarry_singularity` (creative).
2. **Photograph**: idle (frame, star layers/faded life), running (frame pulse, star pulse,
   cursor mining beam when no flight), just after a block is mined (flying block for 22
   ticks, laser for first 8, spiral scale), Singularity (voxel black hole + orbital beam
   when Orbital card + running), done (frame hidden, star dim), and the 160-block culling
   from a far corner of a huge area.
3. Check frame box matches the area, block models fly (not icons), reverse-portal
   particles at Singularity, no rendering when the camera is >160 blocks outside the area
   box.

### Global checks for every machine

- `/time set day` and `/time set midnight` while an animation runs: the animation stages
  and item orbits stay at the same tick offset (only sky directions shift).
- Walk away past 96/128/160/256 blocks: TESR stops at the original distance.
- Re-log / F3+A / second player: no replay of the shockwave or arm unfold.
- Break a part, rebuild: new `formedAt`, fresh 30/70-tick assembly once, no leftovers.
- Angelica in the pack: no faces missing around hidden formed blocks, no z-fighting
  doubled faces, sky/tech effects still visible and GL state restored after them.
