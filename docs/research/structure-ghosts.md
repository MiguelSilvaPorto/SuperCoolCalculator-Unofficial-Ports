# Structure ghost blocks of the star machines

Study for the 1.7.10 port and record of what the port draws, based only on Super Cool
Calculator 1.7.3 (MIT, XxRonaldxX). Original paths are relative to
`fonte-1.7.3/de/scc/calculator/`; the original block models and textures are under
`x/assets/`. Nothing here was observed in a running game; the numbers come from the
decompiled 1.7.3 sources and the original model/block-shape files. "Port before" means
the state before this task (some of the previews had been sketched by the preceding
assembly-animation work, but each renderer still had its own copy of the loops and the
single Sky Harvester had no preview at all).

## 1. Original rules in 1.7.3

### 1.1 Where the preview is drawn

The original draws the ghosts inside the block entity renderer of each core, using the
same block models that are used for the placed parts:

| Core / renderer | Original call site | Preview method |
|---|---|---|
| Star Forge: `client/star/StarForgeRenderer.java` | `render` line 72, every frame (also when formed) | `renderPreview` lines 447-490; shared `ghost` lines 491-520 (`StarForgeRenderer.ghost`) |
| Great Sky Harvester (3×3 and 5×5): `client/star/GreatHarvesterRenderer.java` | `render` line 67 only in the `!isFormed()` branch | `renderPreview` lines 784-826 |
| Great Calculation Crafter (3×3 and 5×5): `client/star/GreatCrafterRenderer.java` | `render` line 41 only in the `!complete()` branch | `renderPreview` lines 224-268 |
| Small Sky Harvester: `client/star/SkyHarvesterRenderer.java` | none — 1.7.3 has no preview for the single tower | — |
| Stellar Cradle (not in this port): small 3×3 core and great 3/5/7 deck, `client/star/StellarCradleRenderer.java` | `render` line 76 only in the `!isFormed()` branch | `renderPreview` lines 626-671 (small); `renderGreatPreview` lines 673-721 (great) |

There is no global "nearest core" selection. Every core's block entity renderer runs on
its own and asks the client player the same questions: is one of *my* part items in a
hand, and is the player close enough to *me*? If two cores are in range and the player
holds a matching item, both cores show their ghosts. A core whose item does not match
the held item shows nothing. For example, holding a Harvester Mirror next to a Star
Forge shows nothing on the forge, and holding a Forge Frame in front of a Great
Crafter shows nothing on the crafter. The original checks both hands in 1.20.1
(`InteractionHand.MAIN_HAND` and `OFF_HAND`); 1.7.10 has no off hand, so the port
checks the one held stack (`EntityPlayer.getCurrentEquippedItem()`).

The original guide screen names the same rule in two texts: `scc.guide.forge.preview`
("Hold a frame or a pylon near the core: ghost blocks show where parts are still
missing.") and `scc.guide.autocraft.multicrafter` ("Building a multiblock: hold a
Crafter Lattice, a Crafter Spire or the core near the core block and the missing parts
show as ghosts. Cables connect to any lattice of a finished crafter. The window lists
the running jobs and says what is missing."). The port has no guide screen; its
crosshair hint reuses the original in-game texts that do fit (`scc.gui.greatcrafter.build`
and the Star Forge / Sky Harvester incomplete state keys) plus the port's
`scc.hud.structure.missing` line for the counts.

### 1.2 Which item is held, which distance, which parts

All distance checks use the squared Euclidean distance from the player's feet
(`Entity.position()` in 1.20.1) to the centre of the core block,
`Vec3.atCenterOf(pos)` = `(x+0.5, y+0.5, z+0.5)`.

| Core | Items that enable its preview | Max distance² | Parts shown |
|---|---|---|---|
| Star Forge | `star_forge_frame` item or `focus_pylon` item | 256 (16 blocks) | Frames in the 3×3 ring around the core excluding the core itself; Focus Pylons above the four frame corners |
| Great Sky Harvester (size 3 or 5) | `harvester_mirror` item, `harvester_mast` item, or the core block's own item | 576 (24 blocks) | Harvester Mirrors on the deck ring around the core; Harvester Masts above the core |
| Small Sky Harvester (size 1) | *none in 1.7.3*; port extension uses `harvester_mast` or the core item | 576 in the port extension | The two masts above the core; no mirrors |
| Great Calculation Crafter (size 3 or 5) | `crafter_lattice` item, `crafter_spire` item, or the core block's own item | 576 (24 blocks) | Crafter Lattices on the 3×3/5×5 ring around the core; Crafter Spires in the four corner columns above the ring |
| Stellar Cradle, small | `star_forge_frame` item or `confinement_coil` item (not the core item) | 256 (16 blocks) | Frames in the 3×3 ring; Confinement Coils above the four corners |
| Stellar Cradle, great | `cradle_deck` item or `cradle_obelisk` item (not the core item) | 576 (24 blocks) | Cradle Decks on the deck ring; Cradle Obelisks in the four corner columns |

A part item is matched by item identity (`Item.getItemFromBlock(block)` in 1.7.10).
The Held check happens first in the port; if it fails there is no world query at all.

### 1.3 What counts as a missing part and what counts as replaceable

The part lists are the same definitions the server uses to recognise formation:

* **Star Forge** (`star/StarForgeBlockEntity.java:322-363`): the core is formed when
  every one of the eight positions `(-1..1)² \ {(0,0)}` at the core's Y contains a
  `StarForgeFrameBlock`. The four positions one block above the corners
  `CORNERS = {(-1,-1),(1,-1),(1,1),(-1,1)}` may hold `FocusPylonBlock`; they are
  optional for the `formed` bit (each pylon adds charge speed and a laser) and are
  tracked in a 4-bit mask. The block directly above the core must also have an empty
  collision shape (`clear`). The preview nevertheless shows missing pylons above
  corners that already have a frame.
* **Great Sky Harvester** (`star/GreatHarvester.java` and
  `star/SkyHarvesterBlockEntity.java`): for size `s` (3 or 5), `reach = s/2`; every
  block of the `(2*reach+1)²` deck around the core except the core itself must be a
  `HarvesterMirrorBlock` (8 for size 3, 24 for size 5), and every block at
  `(core.x, core.y+1..core.y+masts(s), core.z)` must be a `HarvesterMastBlock`
  (`masts = s`, so 3 and 5). Another great harvester core whose own reach overlaps
  this footprint blocks formation. A partial/unloaded footprint returns no survey
  result instead of changing the formed state.
* **Small Sky Harvester** (`star/SkyHarvesterBlockEntity.java` `formed()`): the two
  blocks directly above the core (dy 1 and 2) must be `HarvesterMastBlock`; there are
  no mirrors.
* **Great Calculation Crafter** (`star/Multiblock.java`, `GreatCrafterBlock.java`):
  for size `s` (3 or 5), `reach = s/2`, `pillarHeight = (s >= 5 ? 2 : 1)`;
  all `(2*reach+1)² - 1` positions of the ring at core Y must be
  `BlockCrafterLattice` (8 for size 3, 24 for size 5); at the four corners
  `(±reach, ±reach)` every `dy = 1..pillarHeight` must be `BlockCrafterSpire`
  (4 for size 3, 8 for size 5). Another multiblock core (this port's check is another
  `BlockGreatCrafter`; the original also includes great harvesters) with overlapping
  reach blocks formation.
* **Stellar Cradle, small**: eight `StarForgeFrameBlock` around the core and a
  `ConfinementCoilBlock` above each of the four corners; the two blocks above the
  core must be collision-free (`clear`). The coil is required for formation.
* **Stellar Cradle, great** (`Multiblock.survey`, `GreatCradleBlock`): Cradle Decks at
  all ring positions and Cradle Obelisks at the four corners for
  `dy = 1..pillarHeight`; `buildSize` may be 3, 5 or 7 (`reach = 1, 2, 3`), and
  `clearHeight` is checked above the core.

The preview rules are slightly narrower than the server rule in one place: a ghost is
only drawn where the current block **can be replaced** (`canBeReplaced()` in 1.20.1;
`block == air || block.isReplaceable(world, x, y, z)` in 1.7.10), and is not drawn if
the current block already is the expected part type. A wrong solid block in the way
(for example stone where a lattice belongs) makes the server survey count that part
as missing and prevents formation, but no ghost is drawn there, so the wrong block
stays visible. If the position holds the expected part type—even with wrong metadata
or wrong tier—the server counts it present and the preview skips it. Unloaded
chunks are never queried and never force a load; a ghost is skipped for any part
whose chunk is not loaded, while the server survey sees an unloaded required part as
not present (harvester/crafter surveys wait without changing state; the Star Forge
survey treats an unloaded ring/corner position as absent, as the original
`getBlockState` did).

One extra rule exists only in the **Star Forge** preview: a Focus Pylon ghost is
drawn only if there is already a `StarForgeFrameBlock` directly below that corner at
the core's Y (`StarForgeRenderer.java:482-486`). A bare forge core with no frames
therefore shows the eight frame ghosts but no floating pylon ghosts. The Great
Harvester masts, Great Crafter spires and great Cradle obelisks do not have a support
condition — they are shown above the core even when the ring below is missing.
The small Cradle coil has the same "frame below" condition as the Forge pylon. The
port encodes the Forge pylon support in the shared definition and applies it to
ghosts and the hint.

### 1.4 What is drawn when the structure is complete

| Core | Preview when all parts are present |
|---|---|
| Star Forge | The frame loop is explicitly gated by `!isFormed()`; with all eight frames present it draws no frame ghosts. The pylon loop still runs even when formed (pylons are optional for formation), but draws nothing when all four pylons are present. If the eight frames are present and a pylon is missing, the original still draws the pylon ghost above its frame even though the forge is "formed". |
| Great Sky Harvester | `renderPreview` is only called when `!isFormed()`; no ghosts at all when formed. |
| Great Calculation Crafter | `renderPreview` is only called when `!complete()`; no ghosts when complete. |
| Small Sky Harvester | No original preview; the port extension shows nothing once both masts are present. |
| Stellar Cradle | No ghosts when formed (both small and great). |

### 1.5 Colours, transparency, pulse, scale, light and line box

The original `StarForgeRenderer.ghost` (reused by all three other previews) draws:

1. A baked block model with the full-bright light value `15728880 = 0xF000F0`
   (`15 << 20 | 15 << 4`), independent of the world light level, so ghosts are
   visible in daylight and in darkness.
2. A translucent vertex colour `(0.6, 0.95, 1.0, alpha)` — i.e. RGB `#99F2FF` after
   converting to bytes — through a translucent item sheet, which has alpha blending
   and no depth write.
3. Scale `0.96` uniformly about the block centre:
   `translate(offset + 0.5)`, `scale(0.96)`, `translate(-0.5)`. The block model is
   the default/unformed model of that part.
4. `alpha = 0.32 + 0.14 * sin(time * 0.15)`, where
   `time = level.getGameTime() + partialTicks` (`getTotalWorldTime()` in 1.7.10;
   not the day time). The alpha therefore oscillates between 0.18 and 0.46 with a
   period of about 41.9 ticks.
5. Most parts use that alpha directly. Two part classes are dimmer:
   * Focus Pylons (Forge and small Cradle): `alpha * 0.8` (range 0.144..0.368).
   * Harvester Masts, Crafter Spires and small-Cradle coils: `alpha * 0.85`
     (range 0.153..0.391). Great-Cradle Obelisks use `alpha * 0.9` (original
     `StellarCradleRenderer.java:709`), not 0.85.
6. A cyan line box around the part shape after the model: colour
   `(0.45, 0.9, 1.0)`, alpha `min(1.0, alpha * 2.2)`, the block shape bounds moved by
   the part offset and inflated by `0.002`. If the shape is empty, a full block box
   is used. The line box is drawn with the line render type (no depth write in the
   port) and width 1.

The block shapes used for those boxes (original `getShape` bounds; the port uses the
same bounds in metadata form):

| Part | Unformed shape bounds (blocks, 0..1) |
|---|---|
| Star Forge Frame | `0,0,0 .. 1,1,1` |
| Focus Pylon | `2/16,0,2/16 .. 14/16,1,14/16` (union of base, crystal and tip boxes) |
| Harvester Mirror | `0,0,0 .. 1,12/16,1` (12/16 high when unformed) |
| Harvester Mast | `3/16,0,3/16 .. 13/16,1,13/16` |
| Crafter Lattice | `0,0,0 .. 1,1,1` |
| Crafter Spire | `0.25,0,0.25 .. 0.75,1,0.75` |
| Confinement Coil (Cradle) | `2/16,0,2/16 .. 14/16,1,14/16` |
| Cradle Deck | `0,0,0 .. 1,1,1` |
| Cradle Obelisk | `0.25,0,0.25 .. 0.75,1,0.75` |

The ghost blocks are never written to the world; they are only geometry drawn by
the renderer and are not selectable/collidable.

### 1.6 Costs in the original and the port's rules

The original renders each matching core every frame and scans the world's block
states in the render thread inside `renderPreview` — while the held item check
fails, the method returns before the loops. The port keeps that held-item early
out and adds a small per-world survey cache:

* No structure scan, no distance calculation and no world lookup happens for a core
  when the player does not hold a matching part for that core (the first operation
  is the held-stack check).
* While a matching part is held and the core is within range, the shared survey is
  recomputed at most once every 10 game ticks (2 scans per second) per core; the
  cached list is reused for all other frames/ticks. A scan never calls
  `World.getBlock`/`getBlockMetadata` on a position where `World.blockExists` is
  false.
* The HUD hint uses the same cache and the same early held-item check while the
  crosshair points at a core, so it adds no scan when nothing relevant is held and
  at most the same 2 scans per second when it is.
* The whole survey (part positions and matches) lives in one common definition used
  by both server recognition and the client preview/hint, so the two can never
  disagree.

## 2. What the port implements

Common (dedicated-server-safe) package
`io.github.miguelsilvaporto.sccport.structure`:

* `StructurePartKind` — the six part types of the port's three multiblocks
  (`STAR_FORGE_FRAME`, `FOCUS_PYLON`, `HARVESTER_MIRROR`, `HARVESTER_MAST`,
  `CRAFTER_LATTICE`, `CRAFTER_SPIRE`): matching block class, ghost model name,
  shape box, name key/fallback name and item resolution.
* `StructureRequirement` — one expected part: kind, relative `(dx,dy,dz)`, whether
  formation requires it, ghost alpha multiplier, optional support index (used for
  the Forge pylon frame-below rule).
* `StructureKind` — definitions and surveys for `STAR_FORGE`, `SKY_HARVESTER`
  (sizes 1, 3, 5) and `GREAT_CRAFTER` (sizes 3, 5), with orientation 0..3 rotation
  support (these three structures are four-way rotationally symmetric and their
  blocks carry no facing metadata, so all four orientations have the same offsets;
  the API and tests still cover all four). `survey(view, ...)` checks loaded chunks
  through `StructureView`, produces the missing list in canonical scan order
  (frames/mirrors/lattices then pylons/masts/spires), counts per kind, first
  missing and `complete()` derived from the required missing parts. `holdsPart`
  derives the held item set from the definition (plus the core item for Sky and
  Great Crafter, not for Star Forge).
* `StructureWorld` — a `StructureView` over a Minecraft `World` that checks
  `blockExists` before every block read.
* `StructureScanCache` — tick-throttled per-core survey cache (10 ticks).
* `StructureStyle` — the shared alpha pulse, ghost colour and full brightness.
* `StructureHintText` — localised title/name/summary formatting for the crosshair
  hint (missing parts grouped as `countx Localized Part Name`).

The server surveys are thin wrappers over these definitions:
`TileEntityStarForge.survey`, `GreatHarvester.survey` /
`SkyHarvesterWorldImpl.isFormed` and `Multiblock.survey`. The old
`StarForgeRules.ringComplete`/`pylonMask` helpers remain for the tests and use the
same part matcher. The renderers (`StarForgeRenderer`, `SkyHarvesterRenderer` /
`GreatHarvesterRenderer`, `GreatCrafterRenderer`) no longer contain their own
preview loops: they call one shared client renderer `StructureGhosts`, which asks
`StructureGhostCache` for the missing list and draws each missing loaded,
replaceable, supported part with `StarRender.ghost` using the shared model, box,
alpha multiplier, scale and full-bright tint. `StarRender.ghost` saves and restores
the matrices, bound texture, depth write mask, blend/alpha/depth/lighting/cull/fog/
texture enables, current colour, shade model and line width in `finally`, and never
writes depth. This is safe with Angelica's fixed-function path and with daylight.

The single Sky Harvester gets the port extension preview described above (masts at
`dy=1,2`, held mast or core item, 24-block distance, mast alpha ×0.85). The Stellar
Cradle is not ported and has no blocks or renderer in the port; its rules are
recorded above for the future.

## 3. Crosshair text (port addition)

While the player holds a relevant part and the crosshair points at a core whose
missing list is non-empty, a short two-line HUD text is drawn near the bottom of the
screen:

* The title is the original's existing text where one applies:
  * Great Crafter: `scc.gui.greatcrafter.build` — "Build the multiblock to craft" /
    "Construa o multibloco para fabricar" (original key).
  * Star Forge (when frames are missing): `scc.gui.forge.state.incomplete` —
    "Needs eight frames around the core" / "Precisa de oito molduras em volta do
    núcleo". With all frames present and only pylons missing the title is omitted
    (the state text would be wrong) and the missing line alone names the pylons.
  * Small Sky Harvester: `scc.gui.harvester.state.incomplete` — "Needs 2 harvester
    masts above" / "Precisa de 2 mastros da colheitadeira acima".
  * Big/Huge Sky Harvester: `scc.gui.harvester.state.incomplete.great` — "Needs
    every deck mirror and mast" / "Precisa de todos os espelhos e mastros".
* The second line is `scc.hud.structure.missing` — "Missing: %s" / "Faltando: %s" —
  where `%s` lists each missing part kind in definition order as
  `countx <localized block name>`, for example `2x Star Forge Frame, 1x Focus
  Pylon` / `2x Moldura da Forja Estelar, 1x Pilar de Foco`. Block names come from
  the existing localised `tile.*.name` keys of the three packages.

The crosshair is read from `Minecraft.objectMouseOver` (the block type hit); no
extra ray trace is done. The text is drawn with shadow and a dark translucent
background; GL light, depth, blend, texture and colour state are restored in
`finally`, like the recipe progress bar.

## 4. Reviewer guide

Build a flat world with `/gamerule doDaylightCycle false` and `/time set 6000` (or
midnight to check full-bright visibility). Hold a part item and look at an unformed
core within the ranges above (16 blocks Star Forge / small Cradle, 24 blocks the
other three). Check:

* ghosts appear only for missing parts, with a cyan pulsing transparent look, at
  0.96 scale, with a cyan outline box; wrong solid blocks block the ghost at their
  position; already placed parts show no ghost; unloaded chunks show no ghost;
* a bare Star Forge core shows the eight frame ghosts but no pylon ghosts; after
  placing the eight frames the missing pylons appear above the corners;
* the single Sky Harvester shows two mast ghosts; Big shows 8 mirrors and 3 masts;
  Huge shows 24 mirrors and 5 masts; Big Crafter shows 8 lattices and 4 spires;
  Huge Crafter shows 24 lattices and 8 spires;
* a complete structure shows no ghosts; a formed Star Forge without some pylons
  still shows only those pylon ghosts;
* look at an incomplete core while holding a matching part: the short text shows
  the actual missing counts in the selected language (switch English/Portuguese);
  with an empty hand or a non-matching item (e.g. a Forge Frame at a Crafter) no
  text and no ghosts appear;
* remove a part from a complete structure: only that part's ghost appears; place a
  wrong block there: no ghost is drawn at that spot but the text still counts it
  as missing and the structure does not form;
* check memory/CPU behaviour: with no part held there is no block scan; with a part
  held the survey updates at most about twice a second (a block replaced by a solid
  block should show/hide the ghost within half a second, not every frame);
* verify the ghosts are visible in daylight with Angelica enabled and do not write
  depth (no z-fighting/occlusion artifacts and entities/blocks drawn later still
  render correctly).
