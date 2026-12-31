# Super Cool Calculator 1.7.3 — Stellar Cradle, star life and black hole

Study for the 1.7.10 port, based only on the supplied Super Cool Calculator 1.7.3
sources, data and assets (MIT, credit XxRonaldxX). Paths below are relative to
`fonte-1.7.3/de/scc/calculator/`; data files are under `x/data/scc/...` and assets under
`x/assets/scc/...`. `GUESS` marks something inferred from surrounding code. Nothing here was
observed in a running game; all numbers come from the decompiled 1.7.3 code and the data
files.

## 1. Registration, blocks and items

### 1.1 Registry (`network/SccRegistry.java`)

| Id | Class | Properties | Light |
|---|---|---|---|
| `scc:stellar_cradle` | `StellarCradleBlock` | `panelProps()` (strength 2 / resistance 6, metal sound, no occlusion) | 15 lit, else 8 |
| `scc:confinement_coil` | `ConfinementCoilBlock` | `panelProps()` | 5 always |
| `scc:cradle_deck` | `CradleDeckBlock` | `panelProps()` | 3 always |
| `scc:cradle_obelisk` | `CradleObeliskBlock` | `panelProps()` | 12 formed, else 0 |
| `scc:big_stellar_cradle` | `GreatCradleBlock(5)` | `panelProps()` | 15 lit, else 8 |
| `scc:huge_stellar_cradle` | `GreatCradleBlock(7)` | `panelProps()` | 15 lit, else 8 |
| `scc:mini_sun` | `MiniSunBlock` | strength 1.5 / resistance 6, amethyst sound, no occlusion, no collision, destroy-push | 15 lit, else 3 |
| `scc:orbit_light` | `OrbitLightBlock` | invisible, replaceable, no collision, instant break, no drops | `LEVEL` property (12..15) |
| `scc:chronon` | `Item` | stack 64, rarity EPIC | — |
| `scc:mini_sun` item | `MiniSunItem` extends BlockItem | stack 1, rarity RARE | — |

`stellar_cradle`, `confinement_coil`, `cradle_deck`, `cradle_obelisk`, `big_stellar_cradle` and
`huge_stellar_cradle` are registered with block items in that order; `orbit_light` is registered
as a block only (no item). `mini_sun` is a block plus the `MiniSunItem` block item.
The creative tab order (`SccRegistry.tabOrder` + `SccTab` in the port) leaves the six cradle
blocks in registry order right after `focus_pylon` and before `chronon`; `mini_sun` appears with
the other gadgets, right after `gravity_grenade` and before `star_shield`.

### 1.2 Shapes and collision

* `StellarCradleBlock`: `LIT` and `FORMED` booleans. Unformed shape = floor `0..16 × 0..4 ×
  0..16` plus core `1..15 × 4..11 × 1..15`. Formed shape = `0..16 × 0..9 × 0..16`. Light 15
  while `LIT`, else 8. `LIT` is set by the block entity to `stage.live() && formed`.
* `GreatCradleBlock`: unformed shape = full block; formed shape = `0..16 × 0..6 × 0..16` plus
  `2..14 × 6..10 × 2..14`; occlusion empty. `multiplier()` = 3 for size 5 and 6 for size 7;
  `clearHeight()` = 3 for size 5 and 4 for size 7.
* `ConfinementCoilBlock`: `FORMED` boolean, shape = `2..14 × 0..3 × 2..14` plus
  `5..11 × 3..16 × 5..11`; always light 5.
* `CradleDeckBlock`: `FORMED`, `SPOT` (19 enum values), `GRAND` (reach >= 3, i.e. huge cradle).
  Unformed full block; formed `0..16 × 0..6 × 0..16`; occlusion empty; light 3. `spotAt(dx, dz,
  reach)` assigns 8 edge spots (`EDGE_*`), 4 gate spots (`GATE_*`, where `dx == 0` or `dz == 0` on
  the rim), 4 corner spots (`CORNER_*`), 4 cross spots (`CROSS_*`, directly around the core),
  4 diagonal spots (`DIAG`), and `FIELD_A`/`FIELD_B` by `(dx + dz) & 1`. Size 7 sets `GRAND`
  and uses separate great textures/models.
* `CradleObeliskBlock`: `FORMED`, `PART` (`SINGLE`, `LOWER`, `UPPER`), `GRAND`. Shape
  `4..12 × 0..16 × 4..12`; light 12 when formed else 0. `arrange` sets `PART = SINGLE` when
  `pillarHeight <= 1`, else `UPPER` for the top block (relative y >= pillarHeight) and `LOWER`
  for the others; `GRAND` when reach >= 3.
* `CradleDeckBlock` and `CradleObeliskBlock` extend `MultiblockDeckBlock` /
  `MultiblockPillarBlock`, which have six `LINKS` booleans; a formed deck or pillar opens the
  core window on right-click and acts as a cable port.
* `StarForgeFrameBlock` is shared with the Star Forge. A formed frame right-clicked first looks
  for a Star Forge core within one block below/sideways, then for a Stellar Cradle core in the
  same box (`StellarCradleBlock.coreNear`). Its six `LINKS` draw ports toward network nodes
  (never toward a core).
* `MiniSunBlock`: shape `4..12 × 4..12 × 4..12`, no collision, invisible render shape (drawn by
  the tile entity renderer), propagates skylight down. `LIT` boolean drives light.
* `ConfinementCoilBlock` only opens the window when `FORMED` and a cradle core is within
  `dx,dz ∈ [-1,1]`, `dy ∈ [-1,0]` (the same `coreNear` search as frames).
* `OrbitLightBlock`: invisible, empty collision, `LEVEL` integer property (default 12), random
  tick every 20 ticks: removes itself when no sun / little star lights it; otherwise schedules
  another check.

### 1.3 Block removal and drops

`StellarCradleBlock.onRemove` (server):
1. clears `FORMED` on the eight frames and four coils (small) or on all decks and corner obelisk
   columns (great, via `Multiblock.unform`), and on the core itself;
2. drops every inventory slot at the block centre `(x+0.5, y+0.5, z+0.5)`;
3. drops `ignitingSeed()` — while the stage is `IGNITING`, this is `mult()` seeds of the
   `igniteTarget` kind, because the seeds were consumed when ignition started;
4. drops every stack returned by `takeChronons()` — Chronon items held in the core's memory
   because the network and output slot were full (up to 4096).

No block item dupes: inventory contents, the reconstructible ignition seed and stored Chronons
are each dropped exactly once. Decks, obelisks, coils and frames drop themselves normally.

### 1.4 Redstone

`StellarCradleBlock.isSignalSource()` is true; `getSignal` returns 15 from every side while
`StellarCradleBlockEntity.dying()` is true. `dying` is true in these cases (recomputed every
second):
* Red Dwarf, Yellow Star, Blue Giant: `lifePermille < 100` (remaining life is less than 10 % of
  the base lifetime);
* Supernova: always;
* Black Hole: `lifePermille < 100` (hunger is in the last 10 % before evaporation);
* everything else: false.
Whenever `dying` flips, the block entity notifies neighbours (`updateNeighborsAt`).

## 2. Window (`StellarCradleMenu` / `StellarCradleScreen`)

Size 176 × 238. Title `scc.gui.cradle.title` (or the core block description when it is a great
cradle), drawn at `(8, 4)`.

| Element | Position |
|---|---|
| Star viewport (44 × 48) | `(8, 18)` |
| Stage / time / rate / interference text | x = 58, y = 19, 30, 41, 52 |
| Progress/glass bar | `(58, 61)` width 110, height 5 |
| Seed slot 0 | `(8, 70)` |
| Matter slot 1 | `(30, 70)` |
| Output slot 2 | `(52, 70)` |
| "Next:" line | `(8, 90)` |
| Status/hint (2 lines max, tooltip if longer) | `(8, 101)` |
| "Black hole diet" label | `(8, 120)` |
| 9 filter slots, 18 px apart | `(8, 130)` |
| Player inventory (3 × 9) | `(8, 156)`, pitch 18 |
| Hotbar (9) | `(8, 214)` |

Slots: 0 accepts only the three seeds (stack limit 16 from the item), 1 accepts only Sun Core,
Neutronium or Dark Matter, 2 is output-only (no insert; automation extracts from it). The menu
quick-moves machine slots into the player inventory, a fuel item into slot 1, and a seed into
slot 0.

Buttons (left rail, 16 × 16, step 18):
* action 1 — Feeding toggle (icon `void` in the port); tooltip `scc.gui.cradle.feeding.title` /
  `scc.gui.cradle.feeding.tip`, state line `scc.gui.cradle.feeding` (`On` / `Off` via
  `scc.gui.state.on` / `.off`);
* action 2 — Keep burning (icon `fuel`); cycles off → Red Dwarf → Yellow Star → Blue Giant → off.
  Tooltip `scc.gui.cradle.keep`, state = stage name or `scc.gui.state.off`, tip
  `scc.gui.cradle.keep.tip`. While active, text under the engine area shows
  `scc.gui.cradle.keep.line` and `scc.gui.cradle.keep.short.<state>`;
* action 3 — Order food (icon `craft`, only meaningful for a black hole); tooltip
  `scc.gui.cradle.food`, state from `scc.gui.cradle.food.<state>` (idle/busy/stocked/ordered/
  full/missing), tip `scc.gui.cradle.food.tip`;
* redstone indicator (icon `rs_high`) with `scc.gui.cradle.redstone.title` /
  `scc.gui.cradle.redstone.tip` — display only; the core emits the signal automatically.

Filter slots: click with an item on the cursor (or shift/NEI drag in the original) sets the diet
slot to that item; right-click (or click with empty cursor) clears it. A bucket/fluid container
item means its fluid (drawn with a fluid badge). Tooltip for a filled slot: item name, then
`scc.gui.cradle.diet.item` (`%s FE per item`) or `scc.gui.cradle.diet.fluid` (`%s FE per
1,000 mB`), then `scc.gui.cradle.diet.clear`; empty slot tooltip is `scc.gui.cradle.diet` +
`scc.gui.cradle.diet.tip` with per-item value and hole maximum.

Hover tooltips:
* star viewport: stage name, `scc.gui.cradle.about.<stage>`; for a merged black hole also
  `scc.gui.cradle.merged` (merges, `merges × cradleHoleMergeBonus` formatted with grouping,
  `cradleHoleMerges`); always `scc.gui.cradle.output.tip`;
* interference line: title `scc.gui.cradle.interference.title` + tip `.tip`;
* keep text: title, keep state (including `scc.gui.cradle.keep.barrier` with required FE), tip;
* empty slot 0/1/2: `scc.gui.cradle.slot.<seed|matter|output>` + `.tip`;
* filter empty/filled as above.

Stage texts use `scc.gui.cradle.stage.<id>`; time line:
* EMPTY `scc.gui.cradle.time.none`;
* RED_DWARF / YELLOW_STAR `scc.gui.cradle.time.left` with `time(remaining)`;
* BLUE_GIANT `scc.gui.cradle.time.nova`;
* IGNITING `scc.gui.cradle.time.igniting` with `ignitePermille / 10` percent;
* SUPERNOVA `scc.gui.cradle.time.barrier` with `barrierPermille / 10`;
* PULSAR `scc.gui.cradle.time.spin` with `spinPercent`;
* COLLAPSE `scc.gui.cradle.time.collapse`;
* BLACK_HOLE `scc.gui.cradle.time.eating` with `feedRate` when > 0, else
  `scc.gui.cradle.time.evaporates` with `time(remaining)`.

`time(ticks)`: negative → `-`; otherwise `seconds = ticks / 20`; if >= 3600 s use
`scc.gui.cradle.hm` (`%sh %sm`), else if >= 60 s use `scc.gui.cradle.m` with rounded-up
minutes, else `scc.gui.cradle.s` (`%s s`).

Rate line: `scc.gui.cradle.rate` (`%s FE/t`) or for great cradles `scc.gui.cradle.rate.stars`
(`%s FE/t (x%s)` with `mult()`). Interference line: `scc.gui.cradle.interference` with the
permille value divided by 10, showing one decimal (`1000` → `100`, `50` → `5`, `333` → `33.3`).

Next line: PULSAR `scc.gui.cradle.next.pulsar` with time; IGNITING
`scc.gui.cradle.next.igniting` with the target stage name; otherwise
`scc.gui.cradle.next.<stage>`.

State/hint line: when status is one of `incomplete`, `blocked`, `nopower`, `nofilter`, `hungry`
show `scc.gui.cradle.state.<status>` (great: `incomplete.great` with missing deck and obelisk
counts, or `incomplete.overlap` when another multiblock overlaps, `blocked.great` with 4 or 3);
otherwise show the stage hint:
* RED_DWARF `scc.gui.cradle.hint.red_dwarf`;
* YELLOW_STAR `hint.yellow_star` with `mult() × 30` minutes (server-synced `SunCore`);
* EMPTY `hint.empty` or `hint.empty.great` with `mult()`;
* BLACK_HOLE `hint.black_hole`;
* COLLAPSE `hint.collapse`;
* PULSAR `hint.pulsar` with `mult() × 20` and `mult() × 4`;
* IGNITING `hint.igniting`;
* BLUE_GIANT `hint.blue_giant` with barrier need;
* SUPERNOVA `hint.supernova` with `mult() × 2` (server-synced `Nova`).

The viewport (`StarFx.stage` background with 44 × 48 stage) draws four coil/corner markers at
`(4,4)`, `(37,4)`, `(4,41)`, `(37,41)` (offset +1 for the dot), a glow when formed, and beams
toward the centre when formed and not EMPTY. The centre star:
* EMPTY: small disc radius `1.5 + sin(t/300) × 0.3`;
* IGNITING: target colour, radius grows from `1.5` to target radius according to
  `ignitePermille`;
* RED_DWARF radius 6, YELLOW_STAR 9, BLUE_GIANT 13, SUPERNOVA 15 ± 1.5 with a barrier ring
  (alpha `32 + 96 × barrierPermille/1000` shifted into the alpha byte), white core;
* PULSAR: rotating dotted spiral (two arms `r = 3..19`, flattened 0.7) and disc radius
  `7` on the first half of the 40-tick pulse, `4.5` on the second half, white centre 3;
* COLLAPSE / BLACK_HOLE: dark discs radius 13, 10.5, 8, horizontal band `±17 × 1`, core 6.5;
* all other stages: outer glow `radius+8` at 0.8 alpha, two rotating arcs at `radius+3`
  (0.8 and 0.5 alpha), three discs at `radius+4`, `radius+2`, `radius` (alphas 0x30, 0x70,
  0xFF), and a white inner disc at `0.45 × radius`.

The port keeps the same layout and numbers in a 176 × 238 `SccContainerScreen`; item icons are
drawn before tooltips and after the star graphics; light/depth/blend are restored in `finally`.

## 3. Multiblock structures (`star/StellarCradleBlockEntity.java`, `star/Multiblock.java`, `star/GreatCradleBlock.java`)

| Block | Core size | Structure | Clear height | `mult()` |
|---|---|---|---|---|
| Stellar Cradle | 3 | core + 8 `StarForgeFrame` in the 3×3 ring (same level) + 4 `ConfinementCoil` at corner positions one block above | 2 | 1 |
| Big Stellar Cradle | 5 | core + 24 `CradleDeck` in the 5×5 ring + 4 `CradleObelisk` columns, 2 high at the corners (±2, ±2) | 3 | 3 |
| Huge Stellar Cradle | 7 | core + 48 `CradleDeck` in the 7×7 ring + 4 `CradleObelisk` columns, 2 high at the corners (±3, ±3) | 4 | 6 |

Small cradle survey (every 10 ticks):
* all eight ring blocks must be `StarForgeFrameBlock` and all four corner blocks at `y+1` must
  be `ConfinementCoilBlock`;
* `clear` requires the collision shape of both blocks above the core to be empty;
* `formed` = ring + coils; on change, `formedAt = gameTime`, set `FORMED` on core, frames and
  coils; when becoming formed play `FORGE_CHARGE` (1.0, pitch 0.5) and `FORGE_COMPLETE`
  (0.8, pitch 0.45) at `y+1`, send burst kind 1 at `(x+0.5, y+0.6, z+0.5)`.

Great cradle survey:
* `Multiblock.survey`: every non-centre block within `reach = size/2` must be `CradleDeck`;
  every corner at `(±reach, ±reach)` at `dy = 1..pillarHeight` (pillarHeight = 2 for all sizes
  >= 5) must be `CradleObelisk`. If any deck position is in an unloaded chunk the survey returns
  `null` and the previous formation state is kept (the port's `StructureKind` survey reports
  `hasUnloaded()` and the port keeps the synced state as well; no chunk is ever loaded).
* Overlap: scan the square of radius `reach + 2` (excluding the core) for another multiblock
  core (`Multiblock.Core` = great cradles and great crafters, or `GreatHarvesterBlock`); if the
  other core's `reach + reach(other)` covers the offset, `blocked = true` and the cradle does
  not form.
* `clear` requires the collision shape of every block from `y+1` to `y+clearHeight` to be empty.
* Formation changes call `Multiblock.applyFormed`: set `FORMED` on every deck and obelisk; on
  formation also `CradleDeckBlock.arrange` (spot and grand) and `CradleObeliskBlock.arrange`
  (part and grand). When formed, the arrangement is re-applied every 40 ticks while
  `gameTime % 40 < 10`. Sound/burst are the same as the small cradle (`FORGE_CHARGE`/`COMPLETE`,
  burst 1 at `y+0.6`).

Previews/ghosts in the original are drawn by `StellarCradleRenderer.renderPreview` /
`renderGreatPreview` (shared `StarForgeRenderer.ghost` rules):
* small: holds a `star_forge_frame` or `confinement_coil` item (not the core item), within 16
  blocks (`distance² <= 256`); shows missing frames at `dy=0` and missing coils at `dy=1` only
  when the frame below is already a `StarForgeFrame`; coil ghost alpha × 0.8, frames × 1.0;
* great: holds a `cradle_deck` or `cradle_obelisk` item (not the core item), within 24 blocks
  (`distance² <= 576`); shows missing decks (`dy=0`) and obelisks (`dy=1..2`), obelisk alpha ×
  0.9, decks × 1.0;
* no ghosts when formed; ghosts are drawn only where the current block can be replaced
  (`air` or `isReplaceable`); wrong solid blocks block the ghost; unloaded chunks are skipped.

## 4. State machine and numbers (`star/StellarCradleBlockEntity.java`)

Constants: `IGNITE_TICKS = 60`, `SUPERNOVA_TICKS = 200`, `COLLAPSE_TICKS = 72`,
`PULSE_PERIOD = 40`, `CHARGE_PER_TICK = 250000`, `BUFFER = 1000000`, `CHRONON_HOLD_MAX = 4096`,
`KEEP_WAIT = 30` s, `FOOD_SECONDS = 30`, `FOOD_MAX_ORDER = 64`, `FOOD_WAIT = 10` s,
`BARRIER_WARN = 12000` ticks.
Stages: `EMPTY`, `IGNITING`, `RED_DWARF`, `YELLOW_STAR`, `BLUE_GIANT`, `SUPERNOVA`, `PULSAR`,
`COLLAPSE`, `BLACK_HOLE`. Stage colours (RGB): EMPTY `0x63C9F0` (6539504 = `0x63C9F0`? it is
6539504 = 0x63C9B0; exact value kept), IGNITING `0xFFFFFF`, RED_DWARF `13781050` (`0xD24B3A`),
YELLOW_STAR `15777324` (`0xF0BC2C`), BLUE_GIANT `4161010` (`0x3F7CB2`), SUPERNOVA `15135999`
(`0xE6F3FF`? exact constant kept), PULSAR `14215926`, COLLAPSE/BLACK_HOLE `16756312`. All
colours are copied verbatim from the enum in the port.

Balance table (`x/data/scc/scc_balance/star_class/*.json`, defaults in `SccBalance`):

| Stage | Seed | Ignite FE | FE/t | Lifetime | Other |
|---|---|---:|---:|---:|---|
| Red Dwarf | `red_dwarf_seed` | 20,000 | 80 | 1,440 min (24 h) | ends quietly |
| Yellow Star | `yellow_star_seed` | 200,000 | 500 | 600 min (10 h) | day ×1.25 (`dayTime % 24000 < 12300 || > 23850`); Sun Core fuel +30 min per `mult()` items |
| Blue Giant | `blue_giant_seed` | 1,000,000 | 2,500 | 180 min (3 h) | Neutronium fuel ages it +30 min per `mult()` items; barrier 2,000,000 FE; supernova yield 2 Neutronium |
| Pulsar | — | — | 10,000 | spin-down 360 min | full moon ×1.25; Neutronium +20 min spin; 4 Dark Matter (× mult) → collapse |
| Black hole | — | — | 40,000 cap | hunger 30 min | 20,000 FE per item, 20,000 FE per bucket, new moon ×1.25 |

### 4.1 Tick

Every tick, if the chunk block exists:
1. survey every 10 ticks (`surveyTimer`);
2. `active = formed && clear`; `clock()` adds `cradleSpeed` to `speedRest`, returns
   `speedRest / 100` whole ticks and keeps the remainder. Fixed waits (ignition, supernova,
   collapse) do not use `clock()`;
3. run the stage tick: `tickEmpty`, `tickIgnite`, `tickStar`, `tickSupernova`, `tickPulsar`,
   `tickCollapse`, `tickHole`; inactive stages `waitFor()` and set status `incomplete` or
   `blocked` (ignition/supernova/collapse keep waiting while inactive without progress);
4. multiply produced power by `interference / 1000`; `deliver(power)`;
5. every 20 ticks call `everySecond()` (interference, merges, rate, remaining, dying, chronon
   rate, chronon delivery, keep burning, order food);
6. update the `LIT` block property (`stage.live() && formed`).

`clock()` is used for ages, spin, hunger and the remaining time shown in the window; with
`cradleSpeed = 200` lifetimes halve, with 50 they double.

### 4.2 EMPTY → IGNITING

In a formed and clear cradle, if slot 0 holds at least `mult()` items of a seed:
* consume `mult()` seeds (extracted from slot 0; if the stack empties, null);
* `igniteTarget` = seed stage; `igniteNeed = star(ignite).igniteFe × mult()` (0 when server
  `power` is off); `igniteHave = 0`; stage = `IGNITING`; play `FORGE_LASER` (0.9, 0.8) and
  `FORGE_CHARGE` (0.8, 0.7) at `y+2`.
Otherwise status `noseed`.

### 4.3 IGNITING

* `stageTicks++`; if power off, `igniteHave = igniteNeed`.
* While `igniteHave < igniteNeed` draw up to `min(need-have, 250000 × mult())` FE with
  `drawPower(..., false)`; if nothing drawn status `nopower`, else `igniting`; sync every 10
  ticks while charging.
* When `igniteHave >= igniteNeed && stageTicks >= 60`: `age = 0`, `lifespan =
  lifetimeMinutes × 1200`, stage = `igniteTarget`, event 1, award advancement `cradle`, play
  `FORGE_COMPLETE` (1.0, `0.6 + target.ordinal × 0.1`) at `y+2`, burst kind 2.

### 4.4 Main sequence (`tickStar`)

* `age += clock()`.
* Yellow Star: if `yellowFuel.minutes × 1200 > 0` and slot 1 holds at least `mult()` Sun Cores
  and `lifespan - age + fuelTicks <= baseLife()` (base lifetime = 600 × 1200), consume
  `mult()` and `lifespan += fuelTicks`; sync. (Cannot extend beyond base lifetime.)
* Blue Giant: if `blueFuel.minutes × 1200 > 0`, `age < lifespan`, slot 1 holds at least `mult()`
  Neutronium: consume `mult()` and `age = min(lifespan, age + fuelTicks)`; sync.
* If `age >= lifespan`: Blue Giant → `startSupernova()`; Red Dwarf / Yellow Star → `die()`
  (stage EMPTY, event 2, play `FORGE_COMPLETE` 0.8, 0.5, burst 2), return 0.
* Else status `burning` and produce `fePerTick × mult()`, Yellow Star × 1.25 during the day.

### 4.5 SUPERNUOVA (`tickSupernova`)

* `stageTicks++`. If not formed → `loseSupernova()` immediately (no barrier, no explosion there
  unless `cradleBlast`; it still breaks coils/obelisks and sends burst 3 + event 4? Original
  `loseSupernova` does all of that and `survey()`).
* If power off, barrier fills.
* Draw up to `max(1, barrierNeed / 150)` FE per tick into `barrierHave` (if `barrierNeed >
  barrierHave`); `barrierNeed = blueGiantBarrierFe × mult()` (2,000,000 × mult, 0 if power off);
  sync every 5 ticks while charging.
* Status `barrier` when full, else `supernova`.
* At `stageTicks == 186` play `FORGE_SUPERNOVA` (1.4, 0.9) at `y+2`.
* At `stageTicks >= 200`:
  * barrier full → `holdSupernova()`: add `supernovaYield.count × mult()` (2 × mult) Neutronium
    to slot 2 (merge into an existing stack of the same item up to max stack; overflow drops at
    `(x+0.5, y+1.2, z+0.5)`); `spin = 0`; stage = `PULSAR`; event 3; burst 3; awards
    `supernova` and `pulsar`.
  * barrier not full → `loseSupernova()`: stage = `EMPTY`; event 4; burst 3; destroy every
    `ConfinementCoil` at the four corners above the core of the small cradle, or every
    `CradleObelisk` in the four corner columns (dy 1..2) of a great cradle, with drops
    (`destroyBlock(pos, true)`); if server setting `cradleBlast` is true, explode with radius
    4 at `(x+0.5, y+2.5, z+0.5)` (null source, block interaction) — default is false (“No
    crater”); then `survey()`.

### 4.6 PULSAR

* `spin = min(spinDownTicks, spin + clock())`, `spinDownTicks = 360 × 1200` (6 h).
* If slot 1 holds `4 × mult()` Dark Matter (pulsarCollapse): consume all, stage = `COLLAPSE`,
  play `FORGE_CHARGE` (1.0, 0.5) at `y+2`, return 0.
* If slot 1 holds at least `mult()` Neutronium and `spin >= 20 × 1200`: consume `mult()`,
  `spin -= 20 × 1200`; sync.
* Status `pulsing`; every 40 ticks at `gameTime % 40 == 0` play `HARVESTER_PULSE` (0.35, 1.4)
  at `y+2`.
* Output only when `gameTime % 40 < 20`: `pulsarFePerTick (10,000) × spinFactor × moonBonus ×
  2.0 × mult()`, where `spinFactor = 1.5 - min(1, spin / (360 × 1200))` (150 % → 50 %) and
  `moonBonus = 1.25` when `world.getMoonPhase() == 0` (full moon), else 1.0. The × 2.0
  compensates for emitting half the time, so full-spin average is 15,000 FE/t × mult (with full
  moon 18,750 FE/t × mult).

### 4.7 COLLAPSE

* `stageTicks++`; status `collapse`; at `stageTicks == 40` play `FORGE_COLLAPSE` (1.4, 0.85) at
  `y+2`; at 72: clear hunger/pool/merges, `holeBorn = gameTime`, stage = `BLACK_HOLE`, event 5,
  burst 4, award `singularity`.

### 4.8 BLACK_HOLE

* `holeCap = (holeMaxFePerTick 40,000 + merges × max(0, cradleHoleMergeBonus)) × mult()`.
* If `feeding` and `gameTime % 10 == 0`, call `feed(holeCap)`.
* If `pool > 0`: take `min(pool, holeCap)`, reduce pool, reset hunger, status `feeding`,
  multiply by `holeNewMoonBonus` (1.25) when `moonPhase == 4` (new moon), return the FE.
* Else: `hunger += clock()`; status `hungry` if it has a filter and feeding is on, otherwise
  `nofilter`; if `hunger >= holeHawkingMinutes × 1200` (30 min) call `evaporate()`: stage EMPTY,
  event 6, burst 4, play `FORGE_COLLAPSE` (0.8, 1.4).

**Feeding (`feed`)** — runs every 10 game ticks only for a black hole with feeding on:
* Target pool `cap × 20` (one second of full output). Stop when reached.
* Needs an online network view. Iterates the 9 filter slots in order:
  * fluid container item (bucket/cell or `IFluidContainerItem` holding fluid): if
    `holeFePerBucket > 0`, compute `needMb = (target - pool) × 1000 / fePerBucket + 1`, drain up
    to `min(64000, needMb)` mB from the network; add `mB × fePerBucket / 1000` FE; count
    `max(1, mB / 1000)` eaten items; `digestChronon(mB)`.
  * item with `holeValue(item) > 0` (default `fe_per_item = 20,000`, overridable per item in
    `item_values`, empty by default): extract from the network up to `min(64, ceil((target -
    pool) / value))` items across all stack variants of that item (all NBT/damage); add
    `count × value` FE; count eaten items; `digestChronon(count × 1000)`.
* Each 1,000 food units = one “food item” equivalent; a bucket contributes its mB/1000, an item
  contributes 1,000. `cradleFoodPerChronon` (default 40) means 40 items or 40,000 mB per
  Chronon. `digestChronon` accumulates `chrononFood`; whenever it reaches
  `cradleFoodPerChronon × 1000`, that many Chronons are added to `chrononReady`, capped at 4,096
  (the remainder stays in `chrononFood`, excess above the cap is discarded if more than 4096
  would be created at once). `chrononSecond` counts Chronons made this second;
  `chrononPerMinute` is the sum of the last 60 one-second samples.
* `deliverChronon` (every second): while `chrononReady > 0`, try to insert stacks of up to 64
  Chronon into the network (`view.insert`); if network cannot take them, put into slot 2 if
  empty or same item with room (up to 64); any remainder stays in `chrononReady` (no loss).
* When a black hole has no food the hunger counter rises with `clock()`; the network can be
  empty, in which case the status is `hungry` (with filter) or `nofilter` (no filter / feeding
  off) and it evaporates after 30 minutes of game time scaled by `cradleSpeed`.
* `devour(item, count)` (used by the original terminal’s “throw into black hole” action) adds
  `count × holeValue(item)` FE (overflow-safe) to the pool, adds `count` to `feedRate`, digests
  `count × 1000` food units, resets hunger when value > 0, plays `FORGE_COLLAPSE` (0.35, 1.9)
  and returns the FE added. Only works when the stage is `BLACK_HOLE`.
* `holeFor(view)`: returns a loaded black-hole cradle whose network view is the same view or
  whose first controller is the same controller as the querying view (for the terminal).

**Merging (`mergeHoles`)** — every second:
* For a `BLACK_HOLE`, if `cradleHoleMerges > 0`, scan loaded cradles of the same level with the
  same stage within `cradleRange` (default 64 blocks, distance² <= range²).
* The older hole wins (`holeBorn` smaller; tie: smaller packed block position). If
  `winner.merges + 1 + loser.merges <= cradleHoleMerges`, absorb: winner `merges += 1 +
  loser.merges`, winner `pool += loser.pool`, winner `hunger = 0`, winner event 7, loser
  `pool = 0`, loser stage `EMPTY`, loser event 7, play `FORGE_COLLAPSE` (1.2, 0.7) at winner
  `y+2`, burst 4 at loser `y+2.5`; sync both; stop after one merge per tick.

**Interference (`interfere`)** — every second:
* `potential()`: `fePerTick × mult` for RED_DWARF/YELLOW_STAR/BLUE_GIANT/SUPERNOVA (blue giant
  value for supernova), `floor(pulsarFePerTick × spinFactor) × mult` for PULSAR,
  `holeCap()` for COLLAPSE/BLACK_HOLE, else 0.
* Two cradles are near when both have the same non-zero network key (first controller position
  packed × 31 + dimension hash) or they are in the same level within `cradleRange`.
* `ahead(a,b)` = higher potential, or equal potential and lower `BlockPos.asLong`.
* `interference = round(1000 × 0.5 ^ min(ahead, 20))` where `ahead` counts near cradles with
  `potential > 0` and `ahead(other, self)` true (only computed if own potential > 0). So
  100 %, 50 %, 25 %, 12.5 % … capped at 2^-20. `sync` when changed.

### 4.9 Delivering power

Each tick:
* `sumSecond += produced` (produced is after interference);
* `toSend = produced + buffer`;
* first `pushOut(toSend)`: every side of the core (6 directions) where the neighbor is loaded
  and is **not** an SCC network block and the tile exposes an energy receiver; send up to the
  remaining amount, respecting `receiveEnergy` / `insert`; sum accepted;
* the remainder is fed to the SCC network with source name `stellar_cradle`:
  **energy storages first, then controller buffers** (`NetworkView.giveEnergy`), 1 RF = 1 FE;
* whatever the network cannot take stays in `buffer` (max 1,000,000) for other mods’ cables;
* `buffer` and `sumSecond` are synced to the window (`rate = sumSecond / 20` FE/t). The buffer
  is saved in NBT and is not lost on restart; block break does not destroy it (it is simply
  discarded with the block, as in the original, which exposed it only as an output capability).

### 4.10 Keep burning and order food

`keepSeed` cycles `null → RED_DWARF → YELLOW_STAR → BLUE_GIANT → null` (action 2). Each second
(only for the server thread) `keepBurning`:
* If `keepSeed == null`, note cleared.
* If network offline: note `offline`.
* Required item and target slot:
  * EMPTY, formed and clear, slot 0 lacks the seed of `keepSeed` (empty, different item or count
    < `mult()`): item = seed, slot 0;
  * YELLOW_STAR: Sun Core, slot 1, if fuel minutes > 0, slot lacks `mult()`, and adding the fuel
    would not exceed base lifetime;
  * BLUE_GIANT: if power on and remaining life < 12,000 ticks (10 min) and network
    `powerStored() < barrierNeed`, note `barrier` and do nothing (warns the player that the
    storage cannot hold a supernova barrier);
  * PULSAR: Neutronium, slot 1, if fuel minutes > 0, slot lacks `mult()`, and `spin >= 20 min`
    (so it is not wasted while spin is low);
  * other stages: none.
* With an item: try to extract `max(1, mult() - current slot count)` from the network; on success
  merge into the slot and note `pulled|<item id>`, reset `keepAskedAt`. If nothing is available
  and `keepWait <= 0` (30 s), ask autocrafting (`FuelOrders.request`) for that amount; note
  `ordered|<id>` when accepted (recording `keepAskedAt = gameTime`) or `missing|<id>`; set
  `keepWait = 30`. With no item needed: note `ready` unless a `pulled`/`ordered` note is still
  shown.
* `awaitingKeepPlan()` is `keepAskedAt >= 0 && gameTime - keepAskedAt < 1200`.
* Dark Matter is never pulled or ordered; collapsing a pulsar stays manual (also pulsar
  Neutronium spin-up is not ordered by keep since the check requires `spin >= 20 min`? keep pulls
  Neutronium for PULSAR as fuel when slot lacks it and spin >= 20 min; Dark Matter never).

`orderFood` (action 3, default off), every second:
* Only for a formed, clear, feeding black hole whose `pool < holeCap × 20`.
* Check each filter slot in order; skip fluid containers and items with value <= 0. If the
  network holds any variant of a filter item, note `stocked` and stop. Remember the first
  non-fluid diet item with value > 0 as candidate.
* If no network stock of the candidate: if any terminal/autocrafting already has an order for
  it, note `busy|<id>`; otherwise, if `foodWait <= 0` (10 s since last request), compute
  `want = clamp(1, 64, (holeCap × 20 × 30 + value - 1) / value)` items (30 seconds of food,
  one stack max), request an order (`FuelOrders.request(..., -6)`), set `foodWait = 10`, record
  `keepAskedAt = gameTime` on success, and note `ordered|<id>` or `missing|<id>`.
* If the pool is already >= `holeCap × 20`, note `full` (unless an order is pending).
* When `orderFood` is off the note is cleared. Fluids are never ordered.

### 4.11 NBT

Saved keys (same names as the original): `Inventory` (3 slots), `Stage`, `Target`,
`IgniteNeed`, `IgniteHave`, `Age`, `Life`, `Spin`, `Hunger`, `Pool`, `Merges` (legacy `Merged`
bool fallback), `HoleBorn`, `BarrierHave`, `BarrierNeed`, `StageTicks`, `StageStart`,
`EventTick`, `EventKind`, `SpeedRest`, `Buffer`, `Filter` (list of 9 item id strings, empty =
none), `Feeding`, `OrderFood`, `FoodNote`, `KeepSeed`, `KeepNote`, `Rate`, `Interference`,
`Remain`, `LifePermille`, `SpinPercent`, `FeedRate`, `ChrononFood`, `ChrononReady`,
`ChrononMin`, `Dying`, `Status`, `Formed`, `GcDecks`, `GcPillars`, `GcBlocked`, `FormedAt`.
`Cfg` is a client-sync tag (see below). `copySettings` / `pasteSettings` copy only `Filter`,
`Feeding`, `OrderFood`, `KeepSeed` (settings card/wrench).

Client sync tag `Cfg` carries derived numbers so the window does not need server constants:
`SunCore = yellowFuel.amount × mult`, `Neutronium = pulsarFuel.amount × mult`,
`DarkMatter = pulsarCollapse.amount × mult`, `Barrier = blueGiantBarrierFe × mult`,
`PerItem = holeFePerItem`, `PerBucket = holeFePerBucket`, `HoleMax = holeMaxFePerTick × mult`,
`Nova = supernovaYield.count × mult`.

### 4.12 Events, sounds, particles, advancements

* Internal stage/event numbers: 1 ignite, 2 death, 3 nova held, 4 nova lost, 5 collapse, 6
  evaporate, 7 merge. The `CradleStageChangedEvent` (NeoForge) is replaced in the port by an
  internal event hook / log; no public API event exists in 1.7.10.
* Sounds (all `scc_unofficial:forge_*` except the pulsar pulse): `FORGE_LASER`, `FORGE_CHARGE`,
  `FORGE_COMPLETE`, `FORGE_SUPERNOVA`, `FORGE_COLLAPSE`, and `scc_sky:harvester_pulse` for the
  pulsar tick. Volumes/pitches are listed in the stage sections.
* Bursts (`StarBurstPayload` kinds): formed = 1 (`ELECTRIC_SPARK` 60 + `END_ROD` 30), normal
  events = 2 (`END_ROD` 24), supernova held/lost = 3 (`FLASH` + 80 `END_ROD` + explosion), collapse/
  black hole/evaporate/merge = 4 (120 `REVERSE_PORTAL`, 40 `LARGE_SMOKE`, 20 `SQUID_INK`).
* Advancements in the original: `cradle` (first ignition), `supernova` (first supernova),
  `pulsar` (first held supernova). The 1.7.10 port has no advancement system; these are
  documented but not registered. The Star Log milestones (`cradle`, `chronon`, `pulsar`,
  `supernova`) likewise have no counterpart in the port.
* Client particles (`CradleClient.tick`, once per tick when formed and within 48 blocks and star
  animations enabled): small dusty star particles around the focus (for red/yellow/blue: one in 6
  ticks, blue giant one in 3), ignition end rods pulled from the four coil/obelisk tips,
  supernova end rods at the focus, pulsar six end rods every 40 ticks at the focus, collapse 4
  and black hole 1 or 3 `REVERSE_PORTAL` particles spiralling in.
* Renderer (`StellarCradleRenderer`, `CradleShow`), exact method-by-method comparison in
  section 9:
  * star focus height `2.55 + (buildSize - 3) × 0.35` (small 2.55, big 3.25, huge 3.95);
  * scale `1.0` (size 3), `1.7` (size 5), `2.3` (size 7);
  * class radii: COLLAPSE/BLACK_HOLE 0.7, PULSAR 0.22, RED_DWARF 0.36, YELLOW_STAR 0.55,
    BLUE_GIANT/SUPERNOVA 0.85, EMPTY/IGNITING 0.3;
  * ignition radius grows from 0.04 to 0.8 × target radius; supernova radius grows +35 % over
    200 ticks and spikes ×2.2 in the last 14 ticks; colour blends blue giant→white over the
    supernova;
  * small formed: base model `star_forge/base`, four coils (`stellar_cradle/coil`) at
    `(-0.75 or 1.75, 0.6875, -0.75 or 1.75)` rising with formation ease over 24 ticks and
    rotating, three `stellar_cradle/ring` models at the focus (yaw speeds depending on stage),
    beams from coil tips to the focus, coil glow billboards, ring/spin/pulsar/hole/afterglow
    effects;
  * great formed: flat formation shockwave and deck rings (`SHOCKWAVE`, alternating colours),
    `CradleShow` shockwave rings (3 or 5, radius reach+1.1 or reach+1.3, tilt 24..50°, alpha
    pulse), plasma discs (2), four corner crystals at tip + crystal lift (2.2 small / 3.2 huge)
    with octahedron meshes, orbiting star dust (near 44/90, far 18/36 within 70 blocks),
    constellation lines/stars (12/22 nodes within 60 blocks), 16/26 laser rays, crystal beams
    to focus and sky beam 220 blocks up when live (not collapse), two pulsar jets, companions
    (`mult()-1` = 2 or 5 small stars orbiting at `reach + 0.9`);
  * black hole: billboard glow + animated black hole sprite (32 frames, `StarFx.BLACK_HOLE`),
    radius `(1.55 + 0.45 × lifePermille / 1000) × (merged ? 1.2 : 1.0) × (1 + (scale - 1) × 0.75)`;
  * afterglow: 40 ticks after an event, colour depends on event kind (white/blue for supernova,
    dark purple for collapse/black hole/merge), disk shockwave 5 or 9 blocks.
  * render bounding box: reach + 7 horizontal, ±2 vertical, +230 up for great cradles; render
    distance squared 128² (original `getViewDistance` 128, port matches it).
* The port uses fixed-function GL, `CradleModel`/`StarModel` JSON geometry and the shared `StarFx`
  primitives instead of shaders; the same colours, sizes, speeds, positions and pulse functions
  are used. The optional shader black hole is replaced by the animated sprite.

## 5. Network connection and power

* Cables connect to a formed cradle the same way as to a Star Forge: one cable may touch any
  formed frame/coil (small) or deck/obelisk (great), or sit directly under the core. In the
  original the core is a `NetworkBlockEntity`; the port does not make frames or decks network
  nodes, so `CradleNetwork` scans the adjacent positions of every part (and under the core) and
  collects every `NetworkView` found (deduplicated). All views are used for power, items,
  fluids and controller lookup. No chunk is loaded: every neighbor is checked with
  `World.blockExists` first.
* Draw order matches the original: energy storages (battery endpoints) first, then controller
  spare energy (`ControllerEnergy.spareEnergy`, 10 % reserve).
* Feed order matches the original (`NetworkView.giveEnergy`): energy storages first, then
  controller buffers (`acceptFromNetwork`). The guide text in the original says the same.
* `powerStored` for keep-burning barrier warning sums battery stored + controller stored.
* The core exposes an output-only energy capability in the original; in 1.7.10 it pushes to
  adjacent non-SCC blocks through reflection (CoFH `receiveEnergy` shape) and keeps the buffer
  for other mods’ cables. It does not accept external energy (charging always comes from the
  network).

## 6. Text of the window, commands and settings

* All window keys are listed in what follows (`scc.gui.cradle.*` in section 2); the original
  also has:
  * `scc.jei.star_life`, `scc.jei.cradle_build`, `scc.jei.chronon`, `scc.jei.mini_sun`;
  * guide chapter `scc.guide.chapter.cradle` and its `scc.guide.cradle.*` texts;
  * Jade texts `scc.jade.cradle.stage`, `.left`, `.rate`, `.chronon`;
  * Star Log keys `scc.starlog.cradle`, `.cradle.hint`, `.chronon`, `.chronon.hint`,
    `.pulsar`, `.supernova`, `.singularity` (only some belong to the cradle);
  * block/item names `tile.stellar_cradle.name`, `tile.big_stellar_cradle.name`,
    `tile.huge_stellar_cradle.name`, `tile.confinement_coil.name`, `tile.cradle_deck.name`,
    `tile.cradle_obelisk.name`, `tile.mini_sun.name`, `item.mini_sun.name`,
    `item.chronon.name`;
  * tooltips `scc.tip.stellar_cradle`, `scc.tip.big_stellar_cradle`,
    `scc.tip.huge_stellar_cradle`, `scc.tip.confinement_coil`, `scc.tip.cradle_deck`,
    `scc.tip.cradle_obelisk`, `scc.tip.chronon`, and Mini Sun `scc.gadget.mini_sun.tip1..4`;
  * messages `scc.sun.on`, `scc.sun.off`, `scc.sun.redstone` (with FE/max FE arguments).
* Command-line settings (`SccServerConfig`):
  | Name | Default | Meaning / clamp |
  |---|---|---|
  | `cradleSpeed` | 100 | star lifetime speed percent; < 1 reset to 100 |
  | `cradleRange` | 64 | interference/merge range in blocks; < 0 reset to 64 |
  | `cradleHoleMerges` | 1 | max absorbed black holes (0 = never merge); < 0 reset to 1 |
  | `cradleHoleMergeBonus` | 10000 | FE/t cap added per absorbed hole; < 0 reset to 10000 |
  | `cradleFoodPerChronon` | 40 | eaten food items per Chronon (0 = none); < 0 reset to 40 |
  | `cradleBlast` | false | failed supernova explodes and breaks blocks (radius 4) |
  | `chrononResonanceMax` | 50 | existing Star Anvil resonance cap (0 off, -1 unlimited) |
  | `chrononCost2x/4x/8x` | 1/4/16 | existing Time Dilation costs (not ported processing feature) |
  Also existing: `overdrive` switch (Chronon Overdrive), `power` (server power on/off, all
  charge/barrier/ignition free when off).
  Help keys: `scc.help.setting.cradleSpeed`, `.cradleRange`, `.cradleHoleMerges`,
  `.cradleHoleMergeBonus`, `.cradleFoodPerChronon`, `.cradleBlast` (and the existing
  `chrononCost*` keys).

## 7. Recipes and substitutions for 1.7.10 / GTNH

### 7.1 Crafting table (`x/data/scc/recipe/*.json`)

| Id | Pattern | Ingredients | Result |
|---|---|---|---|
| `stellar_cradle` | `GAG / DLD / OCO` | G=gold block (4), A=amethyst block, D=diamond (2), L=lodestone, O=obsidian (2), C=SCC cable | 1 |
| `confinement_coil` | `ILI / CRC / IGI` | I=iron ingot (4), L=lightning rod, C=copper block (2), R=redstone block, G=gold ingot (2) | 1 |
| `cradle_deck` | `GFG / FQF / GFG` | G=gold ingot (4), F=star forge frame (4), Q=quartz block | 2 |
| `cradle_obelisk` | `A / C / F` | A=amethyst shard, C=confinement coil, F=star forge frame | 2 |
| `mini_sun` | `GLG / LCL / GLG` | G=gold ingot (4), L=glowstone (4), C=sun core | 1 |

Substitutions used by the port (same rule as `docs/research/star-forge.md`; ore dictionary
first, documented fallback when no 1.7.10 item exists):
* `minecraft:amethyst_block`: no 1.7.10 block in vanilla; `blockAmethyst` ore dictionary if a
  pack adds it, otherwise `minecraft:quartz_block` (closest crystal block; Amethyst Shard itself
  already falls back to quartz in the star-forge study).
* `minecraft:lodestone`: `etfuturum:lodestone` / `minecraft:lodestone` if present, otherwise
  `minecraft:iron_block` (magnet-like metal block).
* `minecraft:lightning_rod`: `minecraft:lightning_rod`/`etfuturum:lightning_rod` if present,
  else ore dictionary `ingotCopper`, else `minecraft:gold_ingot` (same substitution as
  `focus_pylon`).
* `minecraft:copper_block`: ore dictionary `blockCopper` (GT5U/IC2 provide it in GTNH), else
  `minecraft:iron_block`; no drop of the cost.
* `minecraft:amethyst_shard`: ore dictionary `gemAmethyst`, else `quartz` (same as Forge).
* Everything else exists in 1.7.10 (`gold_block`, `diamond`, `quartz_block`, `obsidian`,
  `glowstone`, `redstone_block`, `gold_ingot`, `iron_ingot`, SCC `cable`, `star_forge_frame`,
  `sun_core`).
The four crafting recipes must each keep unique ingredients; nothing duplicates another recipe
in the port (tested).

### 7.2 Star Forge (`x/data/scc/recipe/forging/*.json`)

| Id | Input | Matter | Result | Energy | Tier | Event |
|---|---|---|---|---:|---|---|
| `big_stellar_cradle` | `stellar_cradle` ×1 | `neutronium` ×8 | `big_stellar_cradle` ×1 | 2,000,000 | neutron_star | normal |
| `huge_stellar_cradle` | `big_stellar_cradle` ×1 | `dark_matter` ×4 | `huge_stellar_cradle` ×1 | 8,000,000 | singularity | normal |

The seed chain (`protostar_shell` + 4 Red Dwarf Ember → Red Dwarf Seed, etc.) and the Horizon
Prism recipe already exist in the port's Star Forge; the cradle closes the loop:
Seeds → Cradle → Neutronium/Chronon → higher Star Forge tiers. The fuel and energy balance is
deliberately kept from the original (see section 4) so a Red Dwarf cradle pays back its
20,000 FE ignition in ~4 minutes, Yellow Star 200k in ~6.7 min of burn (plus fuel), Blue Giant
3 h at 2,500 FE/t = 27M FE but needs a 2M FE barrier for its 6M FE worth of Neutronium and a
Pulsar; the black hole converts 20,000 FE of network items into 20,000 FE of power per item
(minus 0 % loss at full feed), making it a throughput-limited disposal/generator, not a free
dupe. Chronon costs 40 items each (~800,000 FE passed through), in line with the overdrive and
blade costs documented by the port. These values match the original 1.7.3 balance data; no
change was made for GTNH.

### 7.3 Mini Sun

Data/behaviour from `gear/MiniSunBlock.java`, `MiniSunBlockEntity.java`, `MiniSunItem.java`,
`MiniSunEntity.java`, `client/gear/MiniSunRenderer.java`, `gear/GadgetLights.java`,
`gear/OrbitLightBlock.java`, `gear/StarVoxels.java`, `client/gear/VoxelMesh.java`:
* block `mini_sun`: shape `4..12` cube, no collision, invisible, light 15 while `LIT` else 3;
  `onBlockPlacedBy` stores owner UUID; right-click toggles `on` (only server), shows the chat
  action-bar message `scc.sun.on` / `scc.sun.off` / `scc.sun.redstone` with `energy() / 250000`,
  plays `BEACON_ACTIVATE` / `BEACON_DEACTIVATE` (0.5, 1.8, BLOCKS); `on` starts true; a
  redstone signal blocks it (`LIT = on && energy >= 200 && !hasNeighborSignal`); when lit it
  consumes 200 FE every 20 ticks (10 FE/t); if energy < 187,500 it draws up to 20,000 FE every
  20 ticks from the SCC network (`SccPowerGrid.draw(network, "other", 20000, false)`); external
  energy input accepts up to 1,000 FE per call up to 250,000 (from CoFH cables or the Stellar
  Distributor); it never outputs.
* while lit: every 40 ticks places invisible `orbit_light` blocks (level 15) in a ring of 8
  positions: `(±6,0,0)`, `(0,0,±6)` and `(±4,0,±4)` at dy 0 and dy -3 (16 positions), if the
  player owner is online and protection allows placement; it does not replace non-air blocks
  (only air with block light < 14 or an existing `orbit_light` lower than 15); lights time out
  and are removed by `OrbitLightBlock` when no sun/little star is near.
* while lit: every 20 ticks `grow()` tries 12 random positions in `±8` x, `y-6..y+1`, `±8`
  z and calls `randomTick` on `BlockTags.CROPS`, `SAPLINGS`, `CropBlock`, `StemBlock`,
  `SugarCaneBlock`, `CactusBlock`, `CocoaBlock`, `NetherWartBlock`, `SweetBerryBushBlock`,
  `BambooStalkBlock`.
* spawn prevention: `MobSpawnEvent` check cancels MONSTER spawns of type `NATURAL`,
  `CHUNK_GENERATION` or `PATROL` within 16 blocks of any sun (per dimension).
* item `mini_sun`: stack 1, rarity RARE, energy bar (13 px scaled by energy/250000, colour
  `16762414`), tooltips `scc.gadget.mini_sun.tip1..4`; right-click a block places it (keeping
  energy, owner set on placement), right-click air throws `MiniSunEntity` with velocity 0.9
  and pitch/yaw of the player, sound `SNOWBALL_THROW` (0.5, 0.5, PLAYERS), cooldown 20 ticks,
  consumes one (not in creative).
* entity `mini_sun`: throwable item projectile, size 0.4 × 0.4, tracking range 8, update 5;
  on hit, target is the block face position or floor position; move up while the block above
  is replaceable and has no fluid, at most twice; if the final block is replaceable with no
  fluid and protection allows, place `mini_sun`, transfer the item’s energy and thrower UUID as
  owner, play `AMETHYST_BLOCK_RESONATE` (1.0, 1.4, BLOCKS) and spawn 16 `END_ROD` particles
  (`0.3,0.3,0.3,0.05`); otherwise drop the item stack; discard the entity.
* renderer: voxel sun (radius 3.1 sphere voxels, unit `0.08`, colours `16770138`/`16742928` with
  highlights `16774856` and lows `15751692`; dimmed to `5913122` when off), voxel ring (56
  points radius 7.2, unit `0.064`, colours `16775382`/`16762414`/`12087820`), yaw spin
  `0.8°/tick`, ring tilt 22° and yaw `-1.6°/tick`, bob `sin(gameTime % 24000 × 0.05) × 0.03`,
  glow billboards when lit (`16742936` alpha 0.55..0.70 radius 0.95..1.03 and `16770720`
  alpha 0.9 radius 0.5), texture `entity/voxel.png`, full-bright.
* Recipe `mini_sun` above; data/asset files: `blockstates/mini_sun.json`,
  `models/block/mini_sun.json` (only particle texture), `models/item/mini_sun.json`,
  `textures/item/mini_sun.png`; block has no model, drawn by `MiniSunRenderer`.

## 8. What the 1.7.10 port does and what differs

The port lives in the `cradle` package plus `cradle.client`, with small registrations in the
shared classes:
* **Blocks/items**: `BlockStellarCradle`, `BlockGreatCradle` (size 5/7), `BlockConfinementCoil`,
  `BlockCradleDeck`, `BlockCradleObelisk`, `BlockMiniSun`, `BlockOrbitLight`, `MiniSunItem`,
  `MiniSunEntity`, `TileEntityStellarCradle`, `TileEntityMiniSun`. `Chronon` already existed in
  `ForgeMaterials`. Textures are copied into `assets/scc_unofficial/textures/blocks/cradle/...`,
  `.../stellar_cradle/...` and `.../textures/items/mini_sun.png`; models are copied into
  `assets/scc_unofficial/models/star_parts/...` and baked by `CradleModel`; language
  files are in `assets/scc_cradle/lang/` (loaded by `CradleLang`) plus help keys in
  `scc_unofficial/lang`.
* **Metadata instead of blockstate properties**: core metadata bit 0 `FORMED`, bit 1 `LIT`;
  redstone weak/strong power is read from the tile `core.dying()`; coil bit 0 `FORMED`; deck
  bit 0 `FORMED`, bits 1..5 the `CradleDeckRules.Spot` ordinal + 1 and bit 6 `GRAND`; obelisk
  bit 0 `FORMED`, bits 1..2 `PART` and bit 3 `GRAND`; mini sun bit 0 `LIT`; orbit light
  metadata is its light level. Shapes, collision boxes and lights match the original.
* **Structure**: `StructureKind.CRADLE` with sizes 3, 5, 7 and part kinds `CONFINEMENT_COIL`,
  `CRADLE_DECK`, `CRADLE_OBELISK`; used by both the server survey and `StructureGhosts` /
  `StructureHintText` (small: frame/coil, coil requires frame below and alpha ×0.8; great:
  deck/obelisk alpha ×0.9; max distances 16/24 blocks; no core item in the held set).
  `StructureHintHud` shows the original `scc.gui.cradle.state.incomplete` /
  `state.incomplete.great` title when parts are missing.
* **Server logic**: `CradleCore` (pure state machine, NBT, inventory, formulas, events, NBT
  filter, merge/interference, keep/order food, per-second bookkeeping) + `CradleWorld` seam
  (`CradleWorldImpl` over Minecraft) + `CradleConfig` (settings) + `CradleNetwork` (network
  views, draw/feed/items/fluids/autocrafting). Fully unit tested with an in-memory world; no
  static mutable game state besides the loaded-cradle tracker (cleared on server stop and
  chunk unload).
* **Chronon**: the existing `BreakingChronon` gate accepts a registered source; the cradle
  registers the black-hole source, so the Chronon Overdrive switch becomes visible and works
  whenever a black hole exists / the shared registry sees the source (the port registers the
  source at `Cradle.init`, since the black hole is core content; `BreakingChronon.obtainable()`
  is therefore true in game as long as the cradle blocks are present). Blade Time Stop already
  consumes Chronon from the inventory or a linked network. Horizon Prism recipe already uses
  Chronon.
* **Energy**: `CradleNetwork` implements the draw order (batteries first, then controller spare)
  and feed order (batteries first, then controller buffers) and pushes to adjacent foreign RF
  blocks by reflection (`RfEnergyEndpoint`), no optional mod compile dependency.
* **Window**: `ContainerStellarCradle` + `GuiStellarCradle` at 176 × 238 with the exact slot
  positions, buttons, tooltips, star viewport, progress bar, filter slots and texts from
  section 2. `CradleActionMessage` on channel `scc_cradle` (server validates distance, security
  rights, open container and formed/clear state) handles feeding/keep/order/filter actions;
  every shown button has code behind it. NEI ghost drag for filter slots is not implemented in
  1.7.10 (click with an item, right-click clear; fluid bucket support remains).
* **NEI**: the two new Star Forging recipes appear automatically in `NeiRecipePages.forging()`
  (100 pages); a new `CRADLE` page kind publishes the Chronon black-hole source
  (`cradle:chronon`) and the star-life cycle summary so Chronon is no longer in
  `NO_WAY_EXCEPTIONS`; the crafting recipes are covered by `ForgeRecipes.crafting` pages
  automatically and the NEI crafting handler. Mini Sun's crafting recipe is included too.
* **Mini Sun**: ported as `BlockMiniSun`/`TileEntityMiniSun`/`MiniSunItem`/`MiniSunEntity`,
  `GadgetLights` equivalent (`SunLights` + `BlockOrbitLight`), voxel renderer with the exact
  sphere/ring colours and speeds, `IEnergyReceiver` optional interface, SCC network draw via
  `NetworkBlocks` (cable connection) + distributor detection by reflection. Since 1.7.10 has
  no item use cooldown, the 20-tick throw cooldown is enforced with a per-player tick map.
  `orbit_light` is registered without an item and cleaned up by its own block tick.
* **What cannot exist in 1.7.10 / GTNH and what takes its place**:
  * 1.20 blockstates/models -> 1.7.10 metadata + ISBRH/TESR; JSON models from the original are
    baked by `StarModel`/`CradleModel` and drawn as usual.
  * shaders / RenderType -> fixed-function `StarFx`/`StarRender` with the same colours and
    formulas; the black hole uses the animated sprite and optional voxel hole (same as the
    original’s non-shader fallback).
  * item cooldown, data components, NeoForge capabilities/events -> per-player tick map, NBT,
    `ISidedInventory`, optional `cohere`/`IEnergyReceiver` interfaces and reflection.
  * terminal black-hole dump (`HoleDumpPayload`, Delete key in the terminal) and Processing
    Calculator Time Dilation are not present in this port; `CradleCore.devour` and
    `CradleTracker.holeFor` exist and are tested so a later terminal feature can attach without
    losing items. `chrononCost2x/4x/8x` remain documented settings only (no processor UI).
  * advancements / Star Log / Jade / guide chapter: no counterpart in the port yet; the guide
    texts that said “Stellar Cradle and Chronon are not ported” are corrected, and the review
    checklist below covers the gameplay. (The guide book has no cradle chapter; its texts
    remain truthful.)
* **Balance**: every number (ignite 60 ticks/250k per tick, lifetimes, day/full/new moon bonuses,
  barrier 2M, yield 2 Neutronium, spin-down 6 h/20 min, collapse 4 Dark Matter/72 ticks, hole
  cap 40k, 20k/item, 20k/bucket, 30 min hunger, Chronon 40 food units, merge range 64/+10k,
  interference 0.5^n, keep/order delays) is copied unchanged from 1.7.3. The only additions are
  the documented 1.7.10 ingredient fallbacks for two crafting recipes (amethyst block, lodestone,
  copper block, lightning rod, amethyst shard).

## 9. Renderer comparison: Super Cool Calculator 1.7.3 against the 1.7.10 port

The original renderers are `client/star/{StellarCradleRenderer,CradleShow,StarForgeRenderer,StarFx}.java`
and `client/screen/{StellarCradleScreen,StarForgeScreen,StarFx}.java`; these tables were checked
against the decompiled 1.7.3 sources and the values are now used by the port. `Port` describes
`cradle/client/StellarCradleRenderer.java` (with `CradleFx`), `cradle/CradleModel.java`,
`cradle/client/CradleBlockRenderer.java`, `cradle/client/MiniSunRenderer.java`,
`cradle/client/MiniSunEntityRenderer.java`, `CradleFx`/`MiniSunFx` and `GuiStellarCradle.java`.
Everything here is fixed-function GL on 1.7.10; the original `RenderType` blend/texture pairs map to
`StarFx.beginGlow` (`SRC_ALPHA, ONE`) and `StarFx.beginDark` (`SRC_ALPHA, ONE_MINUS_SRC_ALPHA`),
depth mask off for effects and on for block models, no cull, fullbright effects.

### 9.1 Common `render()` values, order, textures and state

| Item | Original 1.7.3 | Port | Notes |
|---|---|---|---|
| Focus | `(0.5, 2.55 + (size-3)*0.35, 0.5)` | `CradleFx.focusY` = 2.55 / 3.25 / 3.95 | sizes 3/5/7 |
| Scale | `1.0` / `1.7` / `2.3` | `CradleFx.scaleOf` | sizes 3/5/7 |
| Class radii | COLLAPSE/BLACK_HOLE 0.7, PULSAR 0.22, RED_DWARF 0.36, YELLOW_STAR 0.55, BLUE_GIANT/SUPERNOVA 0.85, default 0.3 | `CradleFx.classRadius` | |
| Radius | IGNITING `0.04 + classRadius(target)*0.8*ease(min(since/60, ignitePermille/1000+0.05))`; SUPERNOVA `0.85*(1+0.35*min(1,since/200))` then `× (1+1.2*f²)`, `f=1-max(0,200-since)/14` in last 14 ticks; other class radius | `CradleFx.radius` | ease = `1-(1-x)^3` with clamp |
| Colour | IGNITING target colour; SUPERNOVA `mix(BLUE_GIANT, white, min(1,since/200)²)` (truncating `StarFx.mix`); other stage colour | `CradleFx.colour` | `AssemblyMath.mix` |
| Opacity | formed 1.0, unformed 0.45 | `CradleFx.stageOpacity` | |
| Order | preview (if unformed) → formed models/show → stage effect → companions (great, formed) → afterglow; beams/rings are inside formed before the stage effect, after the formation shockwave / CradleShow | same | fixed in this task (previous port drew beams/rings after afterglow) |
| Formation timeline | `renderFormed` uses `game - formedAt()` for coil ease, formation shockwave, deck ring fade, CradleShow's ease and the `ease ≥ 0.99` beams/rings gate; stage effects, companions and afterglow use `game - stageStart()` | `CradleFx.formationSince/formationEase` with `core.formedAt()` in `renderSmallFormed`/`renderGreatFormed`; `since` from `core.stageStart()` for stage effects | fixed in this task; previous port passed the stage timeline into the formation animation |
| `anim()` off | no rotation/pulse/bob/spin/flicker/afterglow; formation shockwave hidden; coil fully raised; rings fixed at 20° turn; still picture; bolt seeds frozen in port | `StarRender.anim` branches in every timeline; `CradleFx.showBoltSeedBase` returns 0 offline | `StarRender.anim()` comes from `TerminalClientConfig.starAnimations` |
| View distance | `getViewDistance() == 128` blocks | `TileEntityStellarCradle.getMaxRenderDistanceSquared() = 128²` | 1.7.10 default is 64² |
| Render bounds | inflate `(reach+7, 2, reach+7)` of block AABB; expand up `230` great, `5 + size/2` (int) small | same in `getRenderBoundingBox` | includes 220-block sky beam |
| Textures | `effect/glow`, `plasma`, `laser`, `shockwave`, `beam`, `voxel`; `environment/sky_black_hole` (256×4096, 32 frames); block atlas for models | `scc_unofficial:textures/environment/star_effect_*`, `star_black_hole` (identical copies), block atlas; `scc_gravity:textures/entity/voxel.png` for Mini Sun (identical) | namespaced copies |
| GL state | original RenderTypes save nothing themselves; port saves attribs | `glPushAttrib(ENABLE\|COLOR_BUFFER\|DEPTH_BUFFER\|LIGHTING\|FOG\|TEXTURE\|CURRENT)`, matrix, lightmap X/Y, shade model, texture binding; restores all in `finally` | Stellar Cradle and Mini Sun use the same pattern |
| Batching | original buffers by `RenderType` (one draw per texture/state) | `StarFx.beginBatch/endBatch`: all fullbright quads of one texture section in one Tessellator draw; models still per model | many cradles in sight |

### 9.2 `renderFormed` (small cradle) and `renderGreatFormed`

| Item | Original 1.7.3 | Port | Notes |
|---|---|---|---|
| Model light | `getLightColor(level, pos.above())` (y+1) | `getLightBrightnessForSkyBlocks(x, y+1, z, 0)` | was y+2 |
| Base tint | live `scale(stage not BLACK_HOLE/COLLAPSE ? colour(core,since) : 16756312, 0.85 + 0.15 sin(game*0.2))`, empty `scale(6539504, 0.6 + 0.15 sin(game*0.05))` | `CradleFx.smallBaseTint` | IGNITING uses target, SUPERNOVA the white-blended colour |
| Coils | four at `(±0.75 or 1.75, 0.6875, ±0.75 or 1.75)` (corner coords -1→-0.75, +1→1.75); `scale(1, ease, 1)`, `ease = 1-(1-clamp((game-formedAt)/24))³`; spin `(game*(live?2.5:0.4)+corner*90)%360` | `CradleFx.coilFootX/Z`, `formationEase`, `coilSpinDegrees`; `CradleModel.drawLit` | 3143fa04 fixed foot/height; this task fixed formedAt timeline/lighting |
| Small formation shockwave | anim && `0 ≤ game-formedAt < 18`: 2 rings `t=(since-k*5)/13`, flat at `(0.5,0.25,0.5)`, radius `0.4+2.4*ease(t)`, colour 9429247, alpha `0.9*(1-t)` | `CradleFx.smallShockwave*` | batches both flats |
| Great formation shockwave | anim && `0 ≤ game-formedAt < 30`: 2 rings `t=(since-k*7)/18`, y 0.45, radius `0.4+(reach+0.9)*ease(t)`, colour 9429247, alpha `0.9*(1-t)` | `CradleFx.greatShockwave*` | |
| Deck rings | `reach` flat SHOCKWAVE rings at y `0.415+0.012*i`, radius `1 + (reach-0.2)*(i+1)/reach*0.92`; alpha `(live?0.5:0.3)*ease` (formation ease from `formedAt`); alternate 16762414 / base tint; yaw radians `game*speed*(i even?1:-1.3)+i*40`; speed EMPTY .25, COLLAPSE/BLACK_HOLE 1.5, PULSAR/SUPERNOVA/IGNITING 2.4, other .7 | `renderGreatFormed` | batched |
| Great base tint | live `colour(core,since)` (or 16756312 hole/collapse), empty 6539504 (no scaling) | `CradleFx.greatBaseTint` | |
| Great show | `CradleShow.render(tile, time, stage, focus, light, max(0.3, radiusScaled), ease)` where `ease` is the formation ease from `formedAt` | `renderShow` | next table |
| Beams/rings condition | only after formation ease ≥ 0.99 (`!(var17 < 0.99)`) | same | |
| Model rendering | `StarForgeRenderer.drawPart` (`StarParts`, entityCutoutNoCull, tint only `tintindex`, `neoforge_data` fullbright) | `CradleModel.drawLit` with GL lighting/colour material, tint only `tintindex`, fullbright pass 0xF000F0 | ring light 0xF000F0, white tint |

### 9.3 `CradleShow` (great cradle show)

| Effect | Original 1.7.3 | Port | Notes |
|---|---|---|---|
| `var21` show colour | hole/collapse 16756312; pulsar 12576511; live `colour(core,since)`; empty 6539504 | `CradleFx.showColour` | |
| `var22` glow colour | BLACK_HOLE 11563263 else `mix(var21, white, 0.2)` | `CradleFx.showGlowColour` | |
| LOD | camera distance to block centre; near `<40`; dust if near or `<70`; constellation if near or `<60` | `CradleFx.showLodNear/Dust/Constellation`, `cameraDistanceToCenter` | 1.7.10 camera local to tile origin |
| Shockwave rings | 3 (size 5) / 5 (size 7); base radius `reach+1.1` / `reach+1.3`; ring i radius `base*(1-0.12i)+(i%2)*0.3`; direction `+1/-1.4`; speed `(live ? (PULSAR/SUPERNOVA ? 0.045 : 0.014) : 0.004)*(1+0.25i)`; pose yaw degrees `360i/n` + anim `wrap(game)*0.1*dir`; flat yaw radians `anim ? wrap(game)*speed*dir+i : i` (second flat `-1.6×`); tilt `24+(26i)%70` + anim&&live `4 sin(game*0.02+i)`; colours SHOCKWAVE 16762414 / `var22`; alpha `0.55*liveFactor*ease`; near second flat at local y 0.03, radius ×0.93, alpha `0.3*liveFactor*ease`, where `liveFactor = live?1:0.35` | `CradleFx.showShock*`, `renderShow` | GL translates/rotates focus then Java flat yaw; exact order |
| Plasma discs | live && (size 7 or BLACK_HOLE): 2 PLASMA flats at focus; radius 3.3 small / 4.4 big / 5.2 big hole; colour 16751164 hole/collapse else `var22`; alpha `(hole?0.75:0.4)*ease`; layer 0/1 tiltX `12` hole or `6+3i`; tiltZ `8` hole; y layer ×0.04, radius ×0.75; yaw radians `anim ? wrap(game)*(0.08+0.05i)*(i==0?1:-1):0` | `CradleFx.showPlasma*`, `renderShow` | |
| Crystal positions | `tipOf` + lift 2.2 (size 5) / 3.2 (size 7): great tip `(corner*reach+0.5, pillarHeight(size)+1.02, ...)` | `CradleFx.crystalX/Y/Z` | |
| Crystal flats | 4 corners × 2 SHOCKWAVE flats; layer 0 tilt 0°, layer 1 tilt 70°; radius `0.75/0.55` - 0.1 layer; colour 16762414; alpha `0.55*liveFactor*ease`; yaw radians `(anim ? game*0.04*(corner even?1:-1) : 0)*(layer==0?1:-1.5)` | `CradleFx.showCrystal*`, `renderShow` | batched |
| Crystal glow/octahedron | GLOW billboard at `y + anim*0.12 sin(game*0.06+corner*1.6)`, radius 1.0/0.75, colour `var22`, alpha `(live?0.45:0.2)*ease`; octahedron size 0.34/0.26, y radius 1.6×, Y rotation `anim ? wrap(game)*0.07+corner : corner` rad, colour live `var22` / empty 9429247, alpha `(live?0.95:0.6)*ease`, all 8 triangles UV 0.5 | `CradleFx.showOcta*`, `octahedron` | vertices rotated in Java to allow one batch |
| Focus glow | live && not hole: two GLOW billboards at focus, radii `showRadius*3.6*pulse` and `*5.8*pulse`, pulse `anim ? 1+0.07 sin(game*.11)+0.04 sin(game*.37) : 1`, colour `var21`, alpha `0.22*ease` / `0.1*ease`; empty: radius 1.4/1.0, colour 6539504, alpha `0.18*ease*(0.7+0.3*pulse)` | `CradleFx.showCrystalPulse`, `renderShow` | `showRadius = max(0.3, radiusScaled)` |
| Star dust | live & (near or <70): count near 90/44, far 36/18; speed 0.0045 PULSAR else 0.0022; `frac = ((anim ? game*speed : 0.3)+i/count)%1`; orbit `(reach+1.2+0.6(i%3))*(1-frac²)+showRadius*0.6*frac²`; angle `i*2.399963+frac*7.5+(i%2)*π`; y `0.7+(focusY-0.7)*frac^0.65+sin(i*3.7)*0.35*(1-frac)`; alpha `sin(π min(1,frac*1.05))*0.9*ease` (×0.7 hole); half `0.07+0.05(i%3)`; colour white if i%4==0 else `var22` | `CradleFx.showDust*`, `renderShow` | batched with GLOW |
| Constellation | near or <60 (drawn even when stage is not live; alpha uses `liveFactor`): 12/22 nodes, seed 3331/7771, radius reach+0.35, unit square x/z, push node x by ±1 when both abs(x),abs(z) < 0.7; y 0.45; segments width 0.03, pulse `sin(game*0.06-i*0.7)*0.5+0.5` (anim), alpha `(0.28+0.45pulse)*(liveFactor*ease)`, colour `var21`; stars half `0.1+0.08(i%3)+0.05*starPulse`, alpha `(0.6+0.4*starPulse)*(liveFactor*ease)`, white every 4th, y 0.46 | `CradleFx.showConstellation*` (`nodes` cached per size), `constellation` | |
| Solar rays | live && not hole: 16/26 LASER ribbons from `focus+dir*showRadius*0.9` to `focus+dir*(showRadius+length)`; dir sphere Fibonacci `tilt=1-2(i+0.5)/n`, `angle=i*2.399963+(anim?game*.012:0)`; factor RED 1.4, YELLOW 2.0, SUPERNOVA 3.6, PULSAR 1.2, else 2.8; flicker `anim ? .55+.45 sin(game*.15+i*1.9) : .8`; length `showRadius*(1+factor*(.5+.5*flicker)*(i%3==0?1:.6))`; width start `0.3*showRadius+0.15`, end 0.02; colours `var21`/`var22`, alpha `0.9*ease` → 0 | `CradleFx.showRay*`, `renderShow` | batched LASER |
| Crystal beams | 4 LASER ribbons tip→crystal, width 0.2→0.1, alpha `(live?.75:.35)*ease` → `(live?.9:.5)*ease`, colour `var22`, scroll `anim ? -wrap(game)*.05 : 0`, V 0→3; live second ribbon crystal→`y + (5/3)+2`, width .14→.02, alpha `.55*ease`→0, scroll `-wrap*.06`, V 0→2 | `renderShow` | first ribbon drawn even when stage not live |
| Bolts | live: (2 size 7 / 1 size 5) LASER jagged `bolt` from crystal toward focus, 7 segments, wobble `0.07*length*sin(πk/7)*2`, end at `0.8*showRadius`, seed `(long)(game/2)+corner*7+sub*13`, width .09, colour `var22`, alpha `0.9*ease`, random seed `seed*1103515245+12345`; visible when `time==0` (anim off) or `sin(t*.31+s)+sin(t*.13+2s) >= -0.2` or SUPERNOVA; near neighbour bolt crystal→next crystal when near and (size 7 or `(seedBase+corner)%2==0`), seed `base+corner*31`, width .06, colour 16767088, alpha `0.6*ease`, V .3→.7 | `CradleFx.showBolt*`, `bolt`, `boltTo` | anim off freezes `seedBase=0` (still image) |
| Sky beam | live && not COLLAPSE: start `focus + (0, 0.6*showRadius)`, end y `focus+220`; width `(2.4 size7 / 1.5 size5) * (SUPERNOVA?1.6:1)`; 3 LASER/GLOW ribbons: LASER width w→.55w alpha `.5*ease`→.05 V scroll `-wrap*.04`→+40; LASER .35w→.2w white `.7*ease`→`var22` 0 V 2×; GLOW start→y focus+120, width 3.2w→2w alpha `.12*ease`→0 | `CradleFx.showSkyBeam*`, `skyBeam`, `renderShow` | 1.7.10 view bounds +230 |
| Pulsar jets (prominences) | stage PULSAR && anim: 2 LASER ribbons focus→`dir * ±(12 size7 / 8 size5)`, `dir=(cos(game*.25)*.55+.15, .83, sin(game*.25)*.55)` normalized; width 0.5→0.06, white alpha `.5*ease`→`var22` 0, V scroll `-wrap(game)*.1`→+3 | `CradleFx.showPulsarJet*`, `renderShow` | |

### 9.4 `renderStar`, `renderPulsar`, `renderHole`, collapse, companions and afterglow

| Method | Original 1.7.3 | Port | Notes |
|---|---|---|---|
| `renderStar` billboards | GLOW radius `r*3.0`, alpha `.35*alpha`; PLASMA `r*1.4`, `.95*alpha`, rotation `wrap(game)*.03`; PLASMA `r*1.15`, mix 40 % white, `.8*alpha`, rotation `-1.7×`; GLOW white `r*0.9`, `.9*alpha`; `r = radiusScaled * (anim ? 1+.04 sin(game*.07) : 1)`; dying && not supernova && anim alpha `×(.75+.25\|sin(.9g) sin(.37g)\|)` | same in `renderStar`, 4 batches | |
| `renderStar` supernova barrier | low if `barrier/1000 < min(1, since/160)`; ring colour 16738906 low else 9429247; pulse `anim ? .8+.2 sin(1.3g) : 1`; SHOCKWAVE billboard radius 2.1 alpha `(.15+.5b)*pulse`, yaw rad `wrap(game)*.05`; flat radius 2.0 alpha `.3*b*pulse`, yaw `wrap*.08`, tilt .35 | `CradleFx.supernova*` | `b=barrierPermille/1000` |
| `renderPulsar` | `wave = anim ? (phase<.5 ? (1-2phase)^1.5 : 0) : .5`, phase `game%40/40`; r=`0.22*scale`; GLOW `r*3 + wave*1.6*scale` alpha `(.3+.5wave)*opacity`; PLASMA `r*1.3` colour 15135999 alpha `.95*opacity` rotation `wrap*.2`; GLOW white `r` alpha opacity; axis `angle=anim?game*.25:.8`, tilt 35°, `(cos angle sin tilt + .15, cos tilt, sin angle sin tilt)` normalized; 2 LASER ribbons focus→±axis*2.6scale width .22→.05 white alpha `(.8+.2wave)*opacity`→colour 0 V `-wrap*.1`→+1; 2 GLOW ribbons width .6→.2 colour `.35*opacity`→0 | same in `renderPulsar` | |
| `renderHole` | radius `(1.55+.45 lifePermille/1000)*(merged?1.2:1)*(1+(scale-1)*.75)`; GLOW billboard `1.9r` colour 16756312 alpha `(feedRate>0?.45:.2)*spriteOpacity`; dull alpha `spriteOpacity * (dying&&anim ? .7+.3\|sin(.6g)\| : 1)`; frame rotation `anim ? game*.35 : 0`, 32-frame sprite `StarFx.BLACK_HOLE` halfWidth `r`, halfHeight `r/2`, rotation .14 rad, UV `frame/32..(frame+1)/32`, plus next frame alpha×fraction if >.01, dark alpha blend; no extra discs | same in `renderHole`/`drawHoleSprite`; shader mesh path not ported (uses original sprite fallback) | frame 0 still when anim off |
| Collapse | `remaining = max(0,1-since/72)`, `played=1-remaining`; GLOW flash `0.9*flash+0.1` colour PULSAR, alpha `.6*flash`, `flash=max(0,1-1.4*played)`; GLOW `0.9+0.5*played` HOLE_DARK alpha `.35*played`; sprite radius `played<.85 ? .35+.75*played : .99*(1-(played-.85)/.15)`, skip `<.02`; `animTime = anim ? (played*32)*.1 + (played*32)²/32 : 0`; frame=floor mod 32; alpha `min(1,2.5*played)`; frame blend next frame | uses shared `ForgeAssembly.collapse*` helpers + `drawHoleSprite` | same formulas as original `StarForgeRenderer.renderCollapse` |
| Companions | great & formed: `mult()-1` (2/5) at `focus + (cos a * orbit, sin(a+i)*.35, sin a * orbit)`, orbit `reach+.9` (COLLAPSE `×(.35+.65 max(0,1-since/72))`), `a = anim ? game*(PULSAR?.05:.022) : .5` + `i*2π/count`; not live GLOW 0.14 colour 9429247 alpha .45; BLACK_HOLE GLOW `0.32*3.2` alpha `.5*opacity` + dark GLOW `0.32*1.5` colour 328458 alpha `.95*opacity`; other base `max(0.2, classRadius(stage)*.5)` (unscaled), colour PULSAR/COLLAPSE/`colour(core,since)`, GLOW `r*3` `.35*opacity`, PLASMA `r*1.5` `.95*opacity` rotation `anim?wrap*.04+i:0`, GLOW white `r*.8` `.9*opacity` | `CradleFx.companion*`, `renderCompanions` | fixed unscaled radius and 0.45 alpha |
| Afterglow | active `anim && 0 ≤ elapsed ≤ 40`; colour: kind 1 `mix(stage.colour, white, .5)`, 4 16742986, 5/6/7 16756312, other 15135999; flash `elapsed<12`: radius `(big?5:1.8)*(.6+.4*(1-elapsed/12))`, alpha `1-elapsed/12` (no formed-opacity factor); shock `frac=elapsed/40`, radius `.5+(big?9:5)*sqrt(frac)`, alpha `(1-frac)^1.5`; big (kind 3/4): SHOCKWAVE flat y `focusY-.5` alpha, colour, billboard `0.6*radius` white `.5*alpha`; kind 5/6/7: dark SHOCKWAVE flat y-.5 radius colour 656658 alpha `.8*alpha`, glow SHOCKWAVE flat y-.48 `1.02*radius` HOLE_DARK `.5*alpha` | `CradleFx.afterglow*`, `renderAfterglow` | no opacity multiply (fixed) |

### 9.5 `renderBeams`, `renderRings`, `renderPreview`

| Method | Original 1.7.3 | Port | Notes |
|---|---|---|---|
| Beam tips | small `coilFoot + (0,1.84375,0)` = y 2.53125; great `(corner*reach+0.5, pillarHeight(size)+1.02, ...)` | `CradleFx.tip*` | |
| Beam colour | BLACK_HOLE 11563263 else `mix(colour(core,since), white, .35)` | `CradleFx.beamColour` | SUPERNOVA uses blended colour; IGNITING target |
| Beam scroll/width | active (IGNITING/SUPERNOVA/COLLAPSE) `-wrap(game)*.3` else `-.08`, anim only; width .12 active else .05 | `CradleFx.beamScroll/Width` | |
| Beam ribbons | anim && live: all 4 LASER ribbons tip→`max(.1, len - radiusScaled*.8)` first, width w→.7w, colour alpha `.85*pulse`→white `.7*pulse`, V scroll→+2; then per corner GLOW ribbon w*5→w*4 colour `.18*pulse`→`.25*pulse` V 0→1 and GLOW billboard radius `.34/.2` alpha `.8*pulse` | `renderBeams` two batches preserve order | pulse `anim ? .8+.2 sin(1.7g+2.1i) : 1` |
| Beam unformed/anim off | not live: GLOW billboard .16 colour 9429247 alpha `.4*pulse`; live & anim off: billboard only, no ribbons | same | still picture |
| Rings | radius live `max(.55s, min(1.1s, radiusScaled+.3))`; PULSAR `.7s`; hole/collapse `1.8*(1+(s-1)*.3)`; empty .4; speed .3 / 1.2 / 2.5 / 4.0 by stage; turn `anim ? game*speed%360 : 20`; 3 `stellar_cradle/ring` models scale `radius/.75 * {1,.92,.84}`, y focusY, i=2 Z 45°, Y `turn*{1,-1.35,.8}+i*60`, X `{18,72}+anim 5 sin(.03g+i)`, light 0xF000F0 white | `CradleFx.ring*`, `renderRings` | fixed radius for IGNITING/SUPERNOVA uses actual radiusScaled |
| Preview small | held StarForge Frame or Confinement Coil, distance² ≤ 256 (16 blocks); frames at ring `(dx,dz) != (0,0)` where block not frame & replaceable; coil at corners where frame below & above replaceable; alpha `0.32+0.14 sin(game*.15)`, coil ×0.8; `StarRender.ghost` RGB (0.6,0.95,1.0), scale .96, fullbright, line box inflate .002 alpha `min(1, α*2.2)` | `StructureGhosts` + `StructureKind.CRADLE` | same items/distance/support |
| Preview great | held Cradle Deck or Cradle Obelisk, distance² ≤ 576 (24 blocks); decks on ring where not deck & replaceable; obelisks at corners dy 1..2 where not obelisk & replaceable (no deck-below requirement), alpha ×0.9; no ghosts when formed; no unloaded chunk queries | same, `StructureKind` obelisk support removed | fixed support rule |

### 9.6 `CradleBlockRenderer` and `CradleModel`

| Item | Original 1.7.3 | Port | Notes |
|---|---|---|---|
| Blockstates | small core unformed `stellar_cradle`, formed hidden; great core unformed `core_big_off`/`core_huge_off`, formed `core_big`+`_glow` / `core_huge`+`_glow`; coil unformed `confinement_coil`, formed hidden; deck unformed `deck_unformed`, formed spot model + `_glow` + link ports; obelisk unformed `obelisk_unformed`, formed part model + `_glow` (single has no grand/glow suffix beyond single) | `CradleBlockRenderer` emits same model names, `CradleModel` splits `neoforge_data` fullbright quads | |
| Rotation | blockstate `y` 0/90/180/270 clockwise around Y | `CradleDeckRules.rotateX/Z/rotateNormal*`, clockwise; `CradleBlockRenderer` link quarters 0/1/2/3 N/E/S/W | was counter-clockwise and links inverted |
| Icons | `stellar_cradle/winding`, `stellar_cradle/top_c`, `cradle/*`, `star_forge/*` | `CradleModel.iconFor` checks `stellar_cradle/` before `cradle/`; icons cached per `CradleBlockIcons.generation` | winding/top_c faces were dropped before |
| Shading | world model face shade up 1.0, down .5, z .8, x .6; TESR assembled parts directional via entity lighting | `CradleModel.emitWorld` same shade; `CradleModel.drawLit` GL two lights + colour material for base/coil/ring, `draw` for ghosts | TESR base/coils/rings were flat before |
| Links | deck multipart link_north/east/south/west/up toward network node not core (`withLinks` for formed deck) | `emitLinks` checks formed deck, `BlockStarForgeFrame.hasPortTo` (network blocks, not core/sky/crafter) and emits `frame_port`/`frame_port_up` | no chunk load (`blockExists`) |
| Inventory | item models: stellar_cradle, core_big_off, core_huge_off, confinement_coil, deck_unformed, obelisk_unformed | `renderInventoryBlock` same model names, no AO, fullbright/white | |

### 9.7 Mini Sun block, entity and item

| Item | Original 1.7.3 | Port | Notes |
|---|---|---|---|
| Time | `(level.getGameTime() % 24000) + partialTicks` | `MiniSunFx.timeOfDay(totalWorldTime, partial)` | was missing `% 24000` |
| Sun voxels | sphere radius 3.1, unit 0.08; `mix(16770138,16742928,(.5-y/6)*1.1)`, hash >.9 → 16774856, hash <.12 → 15751692; off mix to 5913122 60 %; 136 cubes / 192 faces; shade .55/1/.82/.82/.68/.68; texture `entity/voxel.png`, entityCutoutNoCull fullbright | `MiniSunFx.sunColour/sunFaces`, `MiniSunRenderer.drawFaces` | exact builder/hash/mix/face order |
| Ring voxels | 56 points radius 7.2, unit 0.064; colours i%7==0 16775382, i even 16762414, else 12087820; translate `(-0.032,-0.032,-0.032)`; 40 cubes / 192 faces | `MiniSunFx.ringColour/ringFaces` | |
| Transforms/glow | sun Y `time*.8`°, X 12°; ring Z 22°, Y `-time*1.6`°; bob `sin(time*.05)*.03`; lit GLOW billboards radius `.95+.08p` alpha `.55+.15p` rotation `time*.01` rad and radius .5 alpha .9 rotation `-time*.015`; block bbox inflate .5; default view distance 64 | same in `MiniSunRenderer`; `TileEntityMiniSun.getRenderBoundingBox` inflate .5 | GL state restored |
| Entity | `ThrownItemRenderer(item, 1.2F, true)`: item sprite, camera-facing, scale 1.2, fullbright 15728880 | `MiniSunEntityRenderer`: same item stack icon, camera-facing, scale 0.6 (0.5 × 1.2), fullbright 0xF000F0, alpha cutout, flat shade | was `RenderSnowball` world-lit |
| Item | stack 1, rare, generated flat sprite `scc:item/mini_sun`, energy bar colour 16762414 | `MiniSunItem` icon `scc_unofficial:textures/items/mini_sun.png` (identical original), same bar/rarity | |
| Block form | invisible (`RenderShape.INVISIBLE`), shape 4..12, no collision, particle texture `scc:item/mini_sun` | `BlockMiniSun` renderType -1, bounds .25..75, no collision, block icon/particle `textures/blocks/mini_sun.png` identical to item | particle texture was gl_altar |

### 9.8 Window star (`GuiStellarCradle.drawStar`)

| Item | Original 1.7.3 | Port | Notes |
|---|---|---|---|
| Viewport | `StarFx.stage(...,44,48,frameRgb,pos.asLong())`; background gradient `blend(0xFF05070D, tint, .05)`→`blend(0xFF0B1220, tint, .16)`; starfield `max(6, w*h/160)` with seed `BlockPos.asLong` (x<<38 \| y<<26 \| z) | `CradleFx.blockSeed`, corrected stage constants | present-day port used XOR seed and wrong dark colours |
| Markers | formed marker `-7347969` (`0xFF8FE0FF`), unformed `-14012096` (`0xFF2A3140`), 3×3 at `(4,4),(37,4),(4,41),(37,41)+1`; glow radius 4 colour 9429247 `.8` when formed; beam 9429247 `.55` speed `.02` when formed & non-empty | `CradleFx.windowCornerColour`, `StarFx.beam` | port had 0xFF8F9FB0/0xFF2A303C and a different dashed beam |
| EMPTY | `StarForgeScreen.disc` radius `1.5 + sin(ms/300)*.3`, colour 1620041983 | `windowEmptyRadius`, `windowEmptyColour`, `discExact` | disc function was floor-sqrt `StarFx.disc` before |
| BLACK_HOLE/COLLAPSE | discs 13 `1090498136`, 10.5 `-1056985512`, 8 `-16448758`; band `(cx-17,cy-1)-(cx+18,cy+1)` `-520108416`; disc 6.5 `-16448758` | `windowHole*Colour`, `discExact` | port colours/radii were wrong |
| PULSAR | burst `level.getGameTime()%40<20`; spiral r=3..19 angle `ms/400`, `dx=round(cos*r)`, `dy=round(sin*r*.7)`, pixels at ± with `-1058605825`; disc 7/4.5 `1356393206`; white disc 3 | `windowPulsarBurst`, `windowSpiralColour`, `windowPulsarColour` | burst used wall clock, colours wrong |
| Other stages | shown colour (IGNITING target), radius 6/9/13; IGNITING `1.5+radius*ignitePermille/1000`; SUPERNOVA colour 15135999 radius `15+pulse*1.5` + disc 19 alpha `(int)(32+96*barrier/1000)<<24\|9429247`; glow radius `round(radius)+8` `.8`; two arcs radius `round(radius)+3` turn `time*.01%1` spans `.3/.5` alpha `.8/.5`; discs `radius+4`/`radius+2`/`radius+pulse*.5` with `0x30/0x70/0xFF` tint; white `radius*.45` | `windowStarColour/Radius/BarrierColour/GlowRadius/RingRadius/DiscColour` | exact `StarForgeScreen.disc` shape |

### 9.9 Tests of the numbers

`CradleFxTest` checks focus/scale/class radius, IGNITING growth with `ignitePermille`, SUPERNOVA white mix
and spike, barrier low/colours, pulsar wave/axis, hole radius/frame/alpha, collapse remaining, every
afterglow kind, formedAt `formationSince/formationEase` versus coil ease/foot/spin, base tints, beam colour/scroll/pulse/width/stop, ring radius/speed/turn,
companions, all CradleShow shockwave/plasma/crystal/dust/constellation/ray/sky/jet formulas and LOD
thresholds, window star radii/colours and `BlockPos.asLong` seed. `MiniSunFxTest` checks voxel counts/face counts, hash,
gradient/highlight/low/sun-off colours, ring colours, time `% 24000`, bob/rotations, glow values and the
block particle texture. `CradleRenderRulesTest` checks clockwise blockstate quarter turns, preview support,
render bounds and view distances; `CradleStructureTest` checks the shared structure definition and
reviewer notes.

## 10. Reviewer guide (in-game, step by step)

Build a flat test world (creative or survival with cheats) with GTNH + this port and no optional
mods required; run on a dedicated server once to confirm it starts.

1. **Creative tab and recipes**: open the SCC tab: after `Focus Pylon` see `Stellar Cradle`,
   `Confinement Coil`, `Cradle Deck`, `Cradle Obelisk`, `Big Stellar Cradle`, `Huge Stellar
   Cradle`; after `Gravity Grenade` see `Mini Sun`; `Chronon` is present. In JEI/NEI check the
   crafting recipes for `Stellar Cradle`, `Confinement Coil`, `Cradle Deck`, `Cradle Obelisk`,
   `Mini Sun`, and the Star Forge pages for `Big Stellar Cradle` (2,000,000 FE, 8 Neutronium)
   and `Huge Stellar Cradle` (8,000,000 FE, 4 Dark Matter), and the Chronon page.
2. **Ghosts and build**: place a Stellar Cradle core alone. Hold a Star Forge Frame: 8 frame
   ghosts appear within 16 blocks; with no frames no coil ghosts. Place the 8 frames, still
   holding a frame → only 4 coil ghosts appear above the corners, dimmer. Place the 4 coils →
   structure forms, plays charge/complete sounds and the electric/spark burst; window opens on
   right-clicking the core or any formed frame/coil. Break one frame → formation clears, ghosts
   return; replace. Repeat with Big (5×5, 24 decks + 8 obelisks) and Huge (7×7, 48 decks + 8
   obelisks; holding a deck or obelisk item, 24-block range); check wrong solid blocks block the
   ghost and unloaded chunks are not queried/loaded.
3. **Window layout**: at GUI scale 2/3 verify 176×238, star viewport animated, 3 slots at
   (8,70)/(30,70)/(52,70), 9 filter slots at (8,130), 3×9 inventory + hotbar, 4 rail buttons
   (feeding, keep, order food, redstone indicator), texts fit and tooltips wrap, no game pause,
   light/depth restored (open over a bright/dark scene and next to item slots).
4. **Red Dwarf**: give a Red Dwarf Seed (Star Forge: Protostar Shell + 4 Red Dwarf Ember);
   insert one, watch the network charge 20,000 FE at up to 250k/t for 60 ticks, star ignites
   (sound/burst), produces 80 FE/t into storage/controller and the rate line shows 80 FE/t.
   Check feeding with power off in `/scc power off` → free ignition, barrier and charge; back on.
   Let it burn out or use `/scc cradleSpeed 10000` to speed time; it dies quietly and returns to
   EMPTY; redstone output turns on during the last 10 % (lamp on the core).
5. **Yellow Star**: forge Yellow Star Seed; verify 200,000 FE ignition, 500 FE/t, +25 % daytime
   (`/time set 6000` vs 18000), and inserting a Sun Core stack adds 30 min per item (× mult)
   without exceeding the base 10 h. Break the core with a seed in slot, a fuel stack and an
   output stack: all drop once; while IGNITING breaking drops the consumed seed; restart the
   server during charging → state and progress resume.
6. **Blue Giant / Supernova**: forge Blue Giant Seed; verify 1,000,000 FE ignition, 2,500 FE/t,
   Neutronium ages it by 30 min/piece and 6 pieces trigger supernova immediately. During
   SUPERNOVA watch the barrier charge at `max(1, barrierNeed/150)` FE/t for 200 ticks (2M × mult);
   with enough stored power it holds: 2×mult Neutronium appear in slot 2 (or drop if full), a
   Pulsar spins up; with power cut it fails: coils/obelisks are destroyed with drops, no
   Neutronium, no crater by default; set `/scc cradleBlast on` and repeat to see a radius-4
   explosion.
7. **Pulsar → Black hole**: verify 10,000 FE/t average in 2 s bursts (first half of 40 ticks),
   spin 150 %→50 % over 6 h scaled by cradleSpeed, full moon ×1.25, Neutronium +20 min spin
   (count ≥ mult), 4×mult Dark Matter collapse over 72 ticks. Black hole: set a diet filter
   (e.g. cobblestone and water bucket); watch it eat only those from network storage into a
   pool, output up to 40,000 FE/t (new moon ×1.25), status/hunger and evaporation after 30 min
   (speed with cradleSpeed), Chronon every 40 items/buckets delivered to network (or output
   slot/memory), merged with a second hole within 64 blocks (older absorbs younger, +10k cap,
   event; `/scc cradleHoleMerges 0` stops), interference between nearby/same-network cradles
   (100/50/25 %), and redstone while starving (<10 % hunger).
8. **Keep burning / order food**: cycle keep red→yellow→blue in the window while a network with
   storage/controller exists; confirm it pulls seeds/fuel from network or autocrafts, notes
   pulled/ordered/missing/barrier, and never orders Dark Matter. For a black hole with order food
   on and an empty diet stock, check it orders one stack (10 s cooldown, no fluids).
9. **Network and safety**: cable to a formed frame/coil/deck/obelisk or under the core; check
   draw order (storage before controller), output goes into storage then controller, leftover
   waits in buffer and leaves through an adjacent RF machine (if present). Break chunks/unload
   while a star burns, restart the server: age/lifespan/spin/hunger/pool/merges/buffer/filter/
   Chronon memory restore; items never duplicate (count before/after inventory + storage + drops).
10. **Chronon features**: with a black hole producing Chronon, check the Singularity Breaking
    Calculator's Chronon Overdrive rail switch appears and speeds up while Chronon is in the
    network, and a Singularity Stellar Blade Time Stop costs 1 Chronon (inventory or linked
    network); Craft an Event Horizon Prism with it.
11. **Mini Sun**: craft it; right-click a block places it (keeps energy, owner); right-click air
    throws it, it floats up where it lands, places with sound/particles or drops if blocked.
    Right-click toggles with the `scc.sun.*` message; redstone turns it off. While lit: light 15
    around (invisible light blocks appear and disappear), no natural monsters spawn within 16
    blocks, crops below grow faster, it consumes 10 FE/t (250k buffer) and recharges from an SCC
    cable, an RF cable or the Stellar Distributor; check the item energy bar/tooltips and that
    it never loses or duplicates energy or items on break/restart.
12. **Settings and translations**: `/scc <cradleSpeed|cradleRange|cradleHoleMerges|cradleHoleMergeBonus|cradleFoodPerChronon|cradleBlast>`, `/scc help`, `/scc help settings` show help in English and Portuguese; switch language and verify every window/tooltip/message.
