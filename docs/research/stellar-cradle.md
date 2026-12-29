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
* Renderer (`StellarCradleRenderer`, `CradleShow`):
  * star focus height `2.55 + (buildSize - 3) × 0.35` (small 2.55, big 3.25, huge 3.95);
  * scale `1.0` (size 3), `1.7` (size 5), `2.3` (size 7);
  * class radii: COLLAPSE/BLACK_HOLE 0.7, PULSAR 0.22, RED_DWARF 0.36, YELLOW_STAR 0.55,
    BLUE_GIANT/SUPERNOVA 0.85, EMPTY/IGNITING 0.3;
  * ignition radius grows from 0.04 to 0.8 × target radius; supernova radius grows +35 % over
    200 ticks and spikes ×2.2 in the last 14 ticks; colour blends blue giant→white over the
    supernova;
  * small formed: base model `star_forge/base`, four coils (`stellar_cradle/coil`) at
    `(±0.75, 0.6875, ±0.75)` rising with ease over 24 ticks and rotating, three `stellar_cradle/ring`
    models at the focus (yaw speeds depending on stage), beams from coil tips to the focus,
    coil glow billboards, ring/spin/pulsar/hole/afterglow effects;
  * great formed: flat shockwave rings on the deck (`SHOCKWAVE`, alternating colours), `CradleShow`
    shockwave rings (3 or 5, radius reach+1.1 or reach+1.3, tilt 24..50°, alpha pulse), plasma
    discs (2), four corner crystals at tip + crystal lift (2.2 small / 3.2 huge) with octahedron
    meshes, orbiting star dust (44 or 90 particles), constellation lines (12 or 22 nodes),
    laser rays, crystal beams to focus and sky beam 220 blocks up when live (not collapse), two
    pulsar jets, companions (`mult()-1` = 2 or 5 small stars orbiting at `reach + 0.9`);
  * black hole: billboard glow + voxel black hole sprite (32 frames, `StarFx.BLACK_HOLE`), radius
    `(1.55 + 0.45 × lifePermille) × (merged ? 1.2 : 1.0) × (1 + (scale - 1) × 0.75)`;
  * afterglow: 40 ticks after an event, colour depends on event kind (white/blue for supernova,
    dark purple for collapse/black hole/merge), disk shockwave 5 or 9 blocks.
  * render bounding box: reach + 7 horizontal, ±2 vertical, +230 up for great cradles; render
    distance squared 128²? (original `getViewDistance` 128, port uses 256 blocks for sky).
* The port uses fixed-function GL, `StarModel` JSON geometry and the shared `StarFx` primitives
  instead of shaders; the same colours, sizes, speeds, positions and pulse functions are used.
  The optional shader black hole is replaced by the voxel hole / sprite.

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

## 9. Reviewer guide (in-game, step by step)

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
