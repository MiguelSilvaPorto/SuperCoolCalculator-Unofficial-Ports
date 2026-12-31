# Super Cool Calculator 1.7.3 — meteors, observatory, sky sensor, planetarium, chrono dial, star logbook

Study for the 1.7.10 port, based only on Super Cool Calculator 1.7.3 (MIT, XxRonaldxX):
`de/scc/calculator/cosmos/*`, `network/{Observatory*,ChronoDial*,Constellation*,StarLog*,StarStats*}.java`,
`gear/{ConstellationPedestal*,ConstellationExpansionItem,Orbit*,Planetarium*,GadgetLights,LittleStar*}.java`,
the matching `client/` screens/renderers, `SccServerConfig.java`, `SccCommands.java`,
`x/data/scc/{recipe,loot_table,tags}/...` and `x/assets/scc/lang/{en_us,pt_br}.json`.
Paths below are relative to `fonte-1.7.3/de/scc/calculator/` and `x/` for resources.
`GUESS` marks an inference. No game or server was started for this study.

The port already has (from earlier tasks): `SkyObject`, `Conjunctions`, `SkyHarvester*`, `StarQuarry*`,
`StarChartItem`, `LensItem`, `GravityLift`/`LittleStar`/gadgets (`gravity` package), the starlight
lamp/glass/path blocks (`deco` package), the Star Forge/Anvil, and `ControllerMapView` (adapted
`ConstellationView`). This task builds on those and does not copy them.

## 1. Meteors, crater and meteorite

### 1.1 Blocks and items (`cosmos/Cosmos.java`, `MeteoriteBlock.java`)

| Id | Kind | Properties |
|---|---|---|
| `meteorite` | block | strength 4.0 / 9.0, ancient-debris sound, requires correct tool, light 12 while `HOT=true`, else 3. Shape full cube. |
| `star_shard` | item | stack 64, rarity UNCOMMON. Tooltip `scc.star_shard.tip` (`Found in meteorites. Nine make a Red Dwarf Ember.`). Already an item in the port (`ForgeMaterials.STAR_SHARD`) and in `red_dwarf_ember_from_star_shards`; no source existed before this task. |
| `meteor` | entity | misc, 1×1, no save, fire immune, no summon, tracking 16, update 10. `noPhysics`. |

Meteorite `HOT` cools after `COOL_TICKS = 1200` (60 s): scheduled tick turns `HOT=false`, plays
`FIRE_EXTINGUISH` 0.6/0.7, 12 large-smoke particles. A living entity stepping on a hot meteorite
without sneaking takes 1.0 fire/hot-floor damage. Cold meteorites emit END_ROD particles 1/6 chance;
hot ones smoke (1/2), lava (1/4), small flame (1/3) and light 12.

Drops (`MeteoriteBlock.getDrops` + `MeteorLoot`):
- Silk Touch: the meteorite block itself only (no shards/ores; the loot table has an inverted
  silk-touch condition on the other pools).
- Otherwise: 1..3 `star_shard` (uniform 1..3), 2..3 rolls of `meteorite/ores`, plus a 35 % chance
  (`BONUS_CHANCE = 0.35`) of `MeteorLoot.bonus` (1 item, count 1..2) from the `c:raw_materials` and
  `c:ores` item tags, filtered by `allowed`: not empty, not in `scc:meteorite_excluded`, rarity
  COMMON (not UNCOMMON/RARE/EPIC), not fire resistant, and namespace != `scc`.
- If the block's own item is in the normal drops (i.e. not silk touch? actually the check is
  `anyMatch(is(this.asItem()))`; with silk touch so no bonus is added), the bonus is skipped.

`meteorite/ores` loot table (rolls uniform 2..3, one pool, weights, counts):
`raw_iron` w30 1..3, `raw_copper` w22 2..4, `raw_gold` w14 1..2, `redstone` w12 2..5,
`lapis_lazuli` w10 2..4, `quartz` w8 1..3, `amethyst_shard` w8 1..3, `emerald` w3 1,
`diamond` w3 1.

Tags: `scc:meteor_replaceable` (dirt/stone/sand/terracotta/ores/flowers list, see
`x/data/scc/tags/block/meteor_replaceable.json`), `scc:meteorite_excluded` (ancient debris,
netherite scrap, allthemodium/vibranium/unobtainium, draconium, inferium, prosperity, soulium).

### 1.2 Crater (`Crater.java`)

- `depth(radius, distance) = max(1, round((radius + 0.5 - distance) * 0.9))`.
- `soft(block)`: air, OR (not fluid AND (replaceable OR flowers OR replaceable-by-trees OR sapling)).
- `natural(block)`: `soft(block)` OR (block in `meteor_replaceable` AND not fluid).
- `fits(world, ground, radius)` — all must hold, otherwise sets `lastReason`:
  `ground != null` ("no ground"); `canSeeSky(ground.above())` ("no sky");
  `isAreaLoaded(ground, radius+10)` ("not loaded") — never loads a chunk;
  for offsets dx,dz in `-(radius+2)..(radius+2)` with distance ≤ radius+1.5, dy in
  `-depth(radius,0)-1 .. 3`: no fluid ("fluid"), no block entity ("block entity"), above ground
  (`dy > 0`) must be `soft`, below (`dy <= 0`) must be `natural`;
  within `(radius+2)+8` blocks in chunks that are already loaded: no block entity within the box
  (abs dx/dz ≤ radius+10, abs dy ≤ 10) ("base nearby", "chunk missing" if chunk not loaded).
- `dig(world, ground, radius, random)`:
  - Crater bowl: for distance ≤ radius+0.3, depth `d`, set natural blocks from `-d+1 .. 3` to air;
    at `-d` set natural block to `lining(random, distance/radius)`.
  - `lining`: distance < 0.4 OR (distance < 0.7 AND rand<0.45) → magma block; else 55 % blackstone,
    35 % basalt, 10 % smooth basalt.
  - Rim: for distance in `(radius+0.3, radius+1.3]` and dy `-depth(radius,0)..0`, natural
    non-magma/blackstone/basalt/smooth-basalt blocks exposed to the crater air become
    `rim`: 65 % blackstone, 35 % basalt.
  - Scorched ring: distance in `(radius+0.3, radius+1.8]` and within radius+4: find surface
    (scan 3 above to 3 below for first solid non-fluid non-soft block without BE); if
    `replaceable`: clear soft block above, and if distance < radius+1.3 set rim; else 65 % chance
    scorched `coarse_dirt` (70 %) / `rooted_dirt` (30 %). Also for distance in `[radius+0.6,
    radius+1.2)` 22 % chance place blackstone slab above.
  - 4 debris spots at random angle, distance `radius+2.5 .. radius+5.5`: replaceable surface →
    clear soft above, set coarse dirt; 40 % blackstone slab above.
  - Centre: at `ground - depth(radius,0)` set magma block, one above it `meteorite[HOT=true]`.
  - Returns the meteorite position.

### 1.3 Meteor flight, catching and impact (`MeteorEntity`, `Meteors`)

- `MIN_DISTANCE=24`, `MAX_DISTANCE=48`, `CATCH_FE=10000`, `CRATER_REACH=6`,
  check every 200 ticks, 50 checks per night, `FLIGHT_TICKS=90`.
- Natural meteors: every 200 server ticks, for each sky world (`SkyWorld`), if night
  (`dayTime % 24000` in `[13000,23000)`), for each non-spectator player:
  - normal night: `LAST_NIGHT` is per player per day; chance per check
    `meteorChance / 100 / 50` (default 12 → ~12 % per night, max one per night per player).
  - shower night (`MeteorShowers.active(day)` and `meteorShowerMeteors > 0`):
    `SHOWER_COUNT` per player per day, while `dayTime % 24000 < 22000`:
    `slotsLeft=(22000-t)/200`, `p=min(1, (limit-count)/slotsLeft * 1.3)`, on success launch
    and increment count with `day*64` packing.
- `launch(world, player, target)` returns `byte`: 0 impact, 1 catch, 2 burn/fizzle.
  Radius `2 + rand(2)` (2 or 3).
  - With target: `groundAt(x,z)` (heightmap top non-soft block; chunk must already be loaded) and
    `Crater.fits`; if fits use it.
  - Without target (player): up to 16 attempts: random angle, distance 24..48, `groundAt`;
    valid spot needs `Crater.fits`, `farFromPlayers` (distance² ≥ 576 from non-spectator players),
    and `allowed` (protection).
  - Catch target: nearest formed Sky Harvester within `catchRange(lens tier)`:
    `64 + tier.ordinal() * 64 / 5` (64, 76, 89, 102, 115, 128 for BASIC..SINGULARITY), using the
    lens tier (`BASIC` if null lens? The lens is required: only harvesters with a lens are
    considered), same loaded chunks only, not removed, ready: formed, sky world, can see sky at
    `skyCheck`, and if power on network online with 10,000 FE available (simulated draw). Nearest
    distance wins. Catch arrival point is harvester `(x+0.5, y+lensY+0.6, z+0.5)`.
  - If no catcher and spot fits + allowed: impact at `ground.above()`.
    Else: burn at `target center + (0, 32..47, 0)` (target = ground or given pos).
  - Flight start: `end.y = min(end.y + 150, worldMaxHeight + 40)`, angle random, horizontal
    distance `55..70`; up to 24 tries rotate angle +45° (every 8 tries distance *= 0.6) until the
    start position is in an entity-ticking chunk (`isPositionEntityTicking`); in 1.7.10 the
    equivalent is a loaded chunk (`World.blockExists`/chunk provider loaded) — never load a chunk.
    Flight 90 ticks, interpolation `t^1.3` (impact) or `1-(1-t)^1.6` (catch).
  - Flyby sound `meteor_flyby` played for players within 192 blocks (36864 sq) at a point 12
    blocks from the player toward start, ambient, volume 1.6, pitch 0.9..1.1.
  - Client trail (`MeteorClient`/`MeteorRenderer`): flame particles behind, large smoke, lava;
    catch mode adds END_ROD when progress > 0.55. Renderer draws two additive ribbons (28 and
    16.8 half-length, widths 2.6/1.1 scaled by distance/25), two halos (4/2 radius), and a thin
    catch beam after 50 % progress; the hot meteorite block is drawn rotating 1.8 scale.
- Arrival:
  - impact: re-check loaded + fits + allowed; if not, fizzle. Else dig crater, impact effects
    (EXPLOSION_EMITTER 1, LAVA 30, LARGE_SMOKE 40, FLAME 40, sound `meteor_impact` 4.0/0.9),
    damage LivingEntity within `radius+1.5` horizontal, 2.5 vertical by 4.0 fire damage + push
    away 0.9 and up 0.5, hurtMarked. Tell players within 96 blocks:
    `scc.meteor.impact.where` with rounded distance and compass (`scc.compass.<e|ne|n|nw|w|sw|s|se>`);
    actionbar title `scc.meteor.impact`.
  - catch: harvester present, deliver loot (`MeteorLoot.caught`):
    `meteorite/ores` rolls + bonus(35 %) + matter:
    `STAR_MATTER.get(lensTier)` if present (1..3), else `star_shard` 2..4 (BASIC lens/null lens).
    Insert into network first, then drop remaining at harvester north face; burst particles at
    lens (FLASH 1, END_ROD 50, FIREWORK 30), sound `meteor_catch` 2.0/1.0 at y+3,
    actionbar `scc.meteor.caught` within 96 blocks, StarLog `meteor` +2? (awardNear 96),
    StarStats `meteors` +1 near 96.
  - burn/fizzle: FIREWORK 40, LARGE_SMOKE 20, FLAME 20, firework twinkle sound 3.0/0.6; burn
    tells `scc.meteor.burned` (title) to players within 96 blocks.
- Protection `allowed(world, pos, radius)` (only when `meteorsAvoidClaims` true): fake player
  `[SCC Meteor]` at ground+1; `SccProtection.mayPlace` at `above`; for chunks within radius+6:
  claim mods FTB Chunks (`FTBChunksAPI`) and Open Parties and Claims; plus `BreakEvent` for the
  representative position of each chunk (port: use ServerUtilities claims/protection and the
  port's protection checks — see §9). Any exception → not allowed.
- Commands: `/scc meteor [x y z]` (OP only). Console without target → error message. Message:
  `Meteor launched - caught by a Sky Harvester.` / `will burn up (protected or no room).` /
  `will strike.` Target must be a loaded chunk position; relative coordinates allowed.

### 1.4 Meteor showers (`MeteorShowers`)

- Constants `SUNSET=12000`, `NIGHT_START=13000`, `NIGHT_END=23000`.
- `showerDay(day)`: enabled = `meteors && meteorShowers`; requires `floorMod(day, 8) == 4` and
  `floorMod(floorDiv(day, 8), max(1, meteorShowerEvery)) == 0`. (New moon nights, every n-th.)
- `active(dayTime)`: `dayTime % 24000` in `[13000,23000)` and `showerDay(floorDiv(dayTime,24000))`.
- `tonight(dayTime)`: `dayTime % 24000` in `[12000,23000)` and `showerDay(day)`.
- `nextShowerDay(dayTime)`: -1 when disabled; search next 808 days starting today (or tomorrow if
  `dayTime%24000 >= 23000`).
- Server tick every 20 ticks when `tickCount % 20 == 7` and enabled: overworld day time; when
  tonight: first time that night when active → award all players in sky worlds `meteor_shower` +
  StarStats `showers` +1; when tonight and not announced yet → broadcast `scc.msg.meteor_shower.tonight`
  with a Star Shard icon (port: chat message), log, and notify listeners.
- Commands: `/scc sky shower` (all) reports off/now/next time using clock format
  (`Conjunctions.clock`); `/scc sky shower jump` (OP) sets every world's dayTime to
  `max(now, nextDay*24000 + 12000 - 200)`.
- Client shooting stars (`ShootingStars`): visible in sky world and `MeteorShowers.active` and not
  raining, star brightness *2 > 0.05. Draws streaks in sky: for time slot `floor(time/6)` and 6
  previous slots, 55 % chance a streak exists; random start position in upper hemisphere, arc
  length 14..27 ticks, 4 tint colours, additive ribbon + bright head; 10× sky dome distance,
  scale 0.14. (Port approximation on client sky renderer/HUD.)

## 2. Sky Sensor (`SkySensorBlock`, `SkySensorBlockEntity`, `SkySensorMenu`, `SkySensorScreen`)

- Block: texture blue top/side; strength 1.5 / 6.0 (1.7.10 resistance 10), metal sound,
  requires correct tool, light 7 when powered else 0. Shape `0..16 × 0..8 × 0..16` (half slab).
  Signal source and comparator source. Has tile entity ticking every 10 ticks offset by
  `(gameTime + pos.asLong()) % 10 == 0`.
- Tooltips `scc.sky_sensor.tip.1`, `.tip.2`.
- Modes (`Mode`, each `usesStar`): CONJUNCTION(false), STAR_ABOVE(true), STAR_PEAK(true),
  METEOR(false), SHOWER(false), NIGHT(false), DAY(false), NEW_MOON(false), HARVEST(true).
  Defaults: mode CONJUNCTION, star YELLOW_STAR, threshold 45 (0..90), invert false.
- Evaluation per update (zeros `{0,0,0}` outside sky world):
  `turn = SkyObject.turn(dayTime, 0)`, `alt = star.altitude(turn)`,
  `altTenths = round(alt*10)`, `analogStar = clamp(round(max(0,alt)/90*15),0,15)`,
  `night = dayTime%24000 in [13000,23000)`.
  - CONJUNCTION: for each active conjunction, `closeness = 1 - |dayTime-peak|/6000`,
    `analog = max(1+round(clamp(closeness,0,1)*14))`; signal 15 if >0 else 0; analog=that, alt.
  - STAR_ABOVE: signal 15 if `alt >= threshold` else 0; analog=analogStar.
  - STAR_PEAK: `peakAlt = 45 + star.polarDistance`; signal 15 if `alt >= peakAlt - 3`.
  - METEOR: count live MeteorEntity within 128 horizontal blocks and y in `[minY-64, maxY+256]`;
    signal 15 if >0; analog = min(15, count*5).
  - SHOWER: signal 15 if `MeteorShowers.active(dayTime)`; analog 15 if active, 7 if
    `MeteorShowers.tonight(dayTime)`, else 0.
  - NIGHT: signal/analog 15 if night else 0. DAY: 15 if not night else 0.
  - NEW_MOON: signal 15 if `moonPhase==4`; analog `round(|4 - moonPhase|/4*15)`.
  - HARVEST: `harvestFactor = heightFactor(turn) * bonus(world) * Conjunctions.factor(star, dayTime)`;
    signal = analog = clamp(round(factor*5),0,15).
  - Invert: unless mode HARVEST, signal = signal>0 ? 0 : 15 (analog not inverted).
  - Updates block state `POWER` (0..15) when changed; if only analog/altitude changed, notifies
    neighbour comparator; always syncs BE update packet on setting change.
- NBT: `SensorMode`, `SensorStar`, `SensorThreshold`, `SensorInvert`, `SensorAnalog`, `SensorAlt`.
- Menu buttons: 0 mode prev, 1 next, 2 star prev, 3 next, 4 threshold -5, 5 +5, 6 invert.
  Threshold clamped 0..90.
- Screen 236×206: header; rows from y=23 step 18: mode (always), star (if usesStar), above (only
  STAR_ABOVE), invert (unless HARVEST); stage 224×... with star arc/altitude marker, conjunction
  two discs, meteor/shower streaks, moon/sun; bottom at y=148: description (wrapped 2 lines),
  "now" line (altitude `%s at %s° (peak %s°)`, harvest factor `%.2f`, conjunction label/next,
  shower now/next), output dot + `Redstone %s - comparator %s`, `scc.sky_sensor.nosky` warning if
  not sky world. Buttons: `<`/`>` 14×14 at x=54 and width-22; threshold `-5`/`+5` 22×14; invert
  full-width; hidden according to mode. Tooltip keys above.
- Recipe `sky_sensor`: `GSG / QDQ / IRI` → G=glass, S=star_shard, Q=quartz, D=daylight_detector,
  I=iron_ingot, R=redstone. Cross-ref: item `scc:sky_sensor`.

## 3. Chrono Dial (`ChronoDialBlock`, `ChronoDialBlockEntity`, `ChronoDialMenu`, `ChronoDialScreen`, `ChronoDialRenderer`)

- Registered `chrono_dial`, panelProps, light level 5. Shape: `1..15 × 0..3 × 1..15` plus
  `3..13 × 3..6 × 3..13` plus `6..10 × 6..9 × 6..10`. Waterlogged in 1.21; 1.7.10 has no
  waterlog (always dry, document deviation).
- On placement records owner UUID/name; if another dial leads this dimension (leader within 40
  ticks), sends owner `scc.chrono.other.placed` (gold) in chat. Right-click opens menu after
  `SccSecurity` BUILD right; menu title `block.scc.chrono_dial`.
- Constants: TIME_OFF=0, DAY=1, NIGHT=2, FIXED=3; WEATHER_OFF=0, CLEAR=1, RAIN=2, THUNDER=3;
  statuses IDLE=0, SKIPPING=1, NO_CHRONON=2, NO_NETWORK=3, NO_SKY=4, PAUSED=5, OTHER=6,
  HOLDING=7. `SKIP_TICKS=60`; night skip window `NIGHT_FROM=12600`, `NIGHT_TO=23400`,
  `NIGHT_TARGET=14000`. One leader per dimension stored in memory with last tick seen.
- Tick (`serverTick`): if skipping, `stepSkip`; else evaluate status, sync changes, every 40 ticks
  recount Chronon stock (sync if changed), mark working if status SKIPPING or HOLDING.
- Evaluate:
  - both modes OFF → IDLE.
  - not own sky (`hasSkyLight && !hasFixedTime` and not derived world data) → NO_SKY.
  - redstone signal → PAUSED.
  - network has no storages → NO_NETWORK.
  - not leader (other dial active within 40 ticks) → OTHER (and sync `otherPos`/`otherOwner`).
  - `timeOfDay = dayTime % 24000`:
    - DAY: if `12600 <= t < 23400`, pay `chronoSkipCost`; start skip from now to
      `now + (24000 - t)`, `skips++`, return SKIPPING (if can't pay NO_CHRONON).
    - NIGHT: if `t < 12600 || t >= 23400`, pay `chronoSkipCost`; skip to
      `now + floorMod(14000 - t, 24000)`; `skips++`; SKIPPING.
    - FIXED: target `ticksOfHour(hour) = floorMod(hour*1000 - 6000, 24000)`;
      delta = `floorMod(t - target, 24000)`; if delta > 40: pay `chronoHoldCost`, heldTicks=0,
      skip from now to target, `skips++`, SKIPPING. Else every 24000 held ticks pay
      `chronoHoldCost` (if fail held=24000 → NO_CHRONON); if delta > 0 set `world dayTime = now -
      delta`; status HOLDING.
  - Weather: every 20 ticks check `isRaining`/`isThundering` against desired (clear = false/false,
    rain = true/false, thunder = true/true (rain + thunder)); if different pay `chronoWeatherCost`;
    if paid set weather (`setWeatherParameters(0, 24000, rain, thunder)` for rain/thunder;
    `(24000, 0, false, false)` for clear), `weatherChanges++`; else flag `weatherBroke`,
    return NO_CHRONON if broke; else `coolStart` result.
- `pay` takes `chronoSkipCost/HoldCost/WeatherCost` (default 1; 0 = free) Chronon items from the
  network `extractFree` (simulate first, then real; if partial, give back and fail); increments
  `chrononUsed` and lowers cached `stock`.
- Skip animation: 60 ticks (or `slowSkip` for tests) with smoothstep `t^2*(3-2t)` between from
  and to; sets world day time every tick, broadcasts S03 time packet to that dimension, marks
  working; after last tick status resets to IDLE/HOLD.
- Stats/NBT saved: `time`, `weather`, `hour`, `status`, `skipLeft`, `skipFrom`, `skipTo`, `held`,
  `stock`, `skips`, `weatherChanges`, `chrononUsed`, `owner` UUID, `ownerName`, `otherPos`,
  `otherOwner`. `hour` default 12, clamps 0..23; modes 0..3; skipLeft 0..60.
- Menu actions: 100..123 set hour (`setHour`), 20..23 set weather mode, 10..13 set time mode.
  Window 176×180: time row y=80, fixed hour row y=100, weather row y=120, status y=142, usage
  y=154; stage y=18..74 with armillary sphere, sun/moon orbit based on day time, weather cloud and
  rain/lightning; 4 toggle buttons per row (24×18 at x=64+26*i) + hour `-`/`+` (14×14) and shift
  adds 6 hours. Status label rows: `off`, `skipping` (`Turning the sky ...`), `holding`,
  `no_chronon`, `no_network`, `no_sky`, `paused`, `other` (`scc.gui.chrono.other.at` with other
  owner/pos), and stats line `Skips %s · weather %s · Chronon used %s`.
- Renderer `ChronoDialRenderer`: armillary sphere at block center `(0.5, 1.0, 0.5)`, 3 rings
  (colours from "earth" voxel mesh, gold ring, dark), spinning faster when skipping (×9);
  earth, sun (gold at ±7.4 px/0.0625 orbit according to day time), moon opposite; weather cloud
  above if weather mode != OFF (light/dark by rain), rain particles and random lightning arcs;
  render bounding box inflate 0.5, height 1.5. Item renderer draws block at 0.62 scale plus
  sphere.
- Recipe `chrono_dial`: `CKC / GBG / III` → C=chronon, K=clock, G=gold_ingot, B=cable,
  I=iron_ingot.

## 4. Star Logbook, StarLog and StarStats (`StarLog`, `StarLogbookItem`, `StarStats`, screens)

- `star_logbook` item: stack 1, tooltip `scc.starlog.item.tip`; right-click opens screen
  (client); no container; works from inventory/hotbar.
- Milestones (`StarLog.ALL`, id → icon → kind → arg):
  `network`=`scc:terminal` ADV `terminal`; `order`=`scc:calculation_crafter` ADV `autocraft`;
  `chain`=`scc:processing_calculator` ADV `multistep`; `wireless`=`scc:wireless_terminal` ADV
  `wireless`; `bridge`=`scc:wireless_transmitter` ADV `bridge`; `upgrade`=`scc:item_storage_red_dwarf`
  ADV `upgrade`; `lens`=`scc:lens_basic` ITEM; `sky`=`scc:sky_harvester` ADV `sky_harvester`;
  `matter_red_dwarf` ITEM `scc:red_dwarf_ember`; `matter_yellow_star` ITEM `scc:sun_core`;
  `matter_blue_giant` ITEM `scc:blue_plasma`; `matter_neutron_star` ITEM `scc:neutronium`;
  `matter_singularity` ITEM `scc:dark_matter`; `meteor`=`scc:meteorite` EVENT;
  `meteor_shower`=`scc:star_shard` EVENT; `sky_sensor`=`scc:sky_sensor` ITEM; `forge`=`scc:star_forge`
  ADV `star_forge`; `quarry`=`scc:star_quarry` EVENT; `cradle`=`scc:stellar_cradle` ADV `cradle`;
  `supernova`=`scc:blue_giant_seed` ADV `supernova`; `pulsar`=`scc:pulsar_prism` ADV `pulsar`;
  `singularity`=`scc:star_core_singularity` ADV `singularity`; `chronon`=`scc:chronon` ITEM;
  `wormhole`=`scc:wormhole_gate` ADV `wormhole`; `gear`=`scc:stellar_drill` GEAR `0`;
  `gear_red_dwarf`=`scc:star_core_red_dwarf` GEAR `1`; ... `gear_singularity` GEAR `5`;
  `little_star`=`scc:little_star` ITEM; `pocket`=`scc:stellar_pocket` ITEM;
  `exo_flight`=`scc:stellar_exo_chestplate` FLIGHT.
- Data: per-player map id→day int; attached/copy-on-death; preserved restart. `today(world)` =
  `overworld dayTime / 24000 + 1` capped int. `award(player,id)` records if known and not set,
  with day; sends sync with fresh id. `awardNear(world, pos, radius, id)` for players within.
  Login: backfill ADV milestones from advancement progress (day 0 = "before the logbook"), scan
  inventory, sync. Every 40 ticks (offset by player id): scan inventory for ITEM milestones
  (item in inventory), GEAR (highest StellarGear tier in inventory), FLIGHT (full singularity
  Exo set), awarding with current day; set data dirty. `record` syncs only on new entry.
- Advancements with namespace `scc` map via path (`terminal`, `autocraft`, `multistep`,
  `wireless`, `bridge`, `upgrade`, `sky_harvester`, `star_forge`, `cradle`, `supernova`, `pulsar`,
  `singularity`, `wormhole`) to milestone ids.
- Stats (`StarStats.ALL`): `stored` (terminal icon), `orders` (calculation_crafter), `crafted`
  (crafting_table), `quarry` (star_quarry), `wormhole` (wormhole_gate), `meteors` (meteorite),
  `showers` (star_shard), `forged` (star_forge). Stored in world SavedData
  `scc_star_stats` (UUID → map id → long, overflow saturated), sync on request. Hook locations
  listed in source: storage insert (stored), finished orders (orders/crafted), quarry completion
  (quarry), wormhole jump (wormhole), meteor catch/impact (meteors), shower start (showers),
  Star Forge finish (forged).
- Packet `StarLogPayload(log, fresh)` (utf8 ≤ 8192 / 64) and `StarStatsPayload` (request/answer
  raw comma-separated `id:value`). Client cache + toast: 160×32 panel, 5000 ms, icon 16×16 at
  (8,8), header `Star Logbook` at x=30 y=7 warn colour, title at 30,18, count `n / total` right
  aligned, top/bottom warn borders.
- Screen: panel max 300×280 (min(width-16), min(height-16)), left/top centered; header 20;
  title left + count right (warn); progress bar y=39..42 (warn fill); two tabs Milestones /
  Statistics (13 high, `tabStyle`, selected); list y=48, height = panelH-74; 24 px rows;
  milestone row: icon 16×16 at x+6,y+4 (grey veil if missing), name x+28 (TEXT if earned else
  MUTED), right day text (`Day %s` / `before the logbook`, warn; 0 shown muted), missing shows
  hint in dark grey below; hover row highlight; earned accent bar 2 px at x+1; scrollbar;
  tooltip name + day/hint. Stats rows: icon, name, value right-aligned (`...` while stats not
  loaded; `-1` = loading), hover tooltip name + hint. Footer text (not stats: `Kept by itself,
  book or not.`; stats: `Counted by the server, for you alone.`); buttons Done 80×16, tabs.
  Mouse wheel scrolls by 48 px. `isPauseScreen=false`. Remember last tab.
- Recipe `star_logbook`: shapeless book + glowstone_dust + gold_nugget → 1.

## 5. Stellar Observatory and factory recording (`Observatory*`, `FactoryLog`, `FactoryReport`, `ObservatoryScreen/Renderer`)

- Block `stellar_observatory`: panel properties with strength 3.0/6.0 (1.7.10 resistance 10),
  light 9 when `ACTIVE` else 3. Shape: `0..16 × 0..6 × 0..16` + `2..14 × 6..12 × 2..14` +
  `4..12 × 12..15 × 4..12`. Texture atlas `observatory_*`. Network block, joins cables; right
  click checks `SccSecurity.Right.TAKE` and sends `ObservatoryPayload.OPEN` (mode 0).
- BlockEntity extends NetworkBlockEntity: power group `"terminals"`; every 100 ticks
  (`(gameTime + pos.asLong()) % 100 == 0`) refreshes `summary` = `FactoryReport.summary(view)`,
  marks working if network online, syncs when summary changes; update tag includes `Obs` compound;
  NBT loads `Obs`. Render box: x-1.5..x+2.5, y..y+3.5, z-1.5..z+2.5.
- `ObservatoryPayload`: pos, mode (0 open, 1 report, 2 ask), window (0 hour, 1 day, 2 month),
  data CompoundTag. Server answer (`ask`): checks reach (SccSecurity.inReach) and entity at pos;
  rate-limits per player: 20 ticks normally, 5 ticks when window changed; prunes map > 256
  entries; checks TAKE right; builds `FactoryReport.report(network, window, level)` plus `name`
  from BE label. Open also allowed with last time set.
- FactoryLog (original) records every loaded network with a controller every few ticks/samples:
  ring buffers per network for 12×5 min, 24×1 h, 30×1 d; per machine type/group and per machine
  (16 states: work, wait (ingredients), wait (output), wait (power/no machine), block, idle,
  offline...); stores power in/out/draw, jobs finished, lead time, order queue times, failure
  reasons, storage fill, power group flows, map of sites (max 6000), per-machine live state,
  item icons/names, group utilization, suggestions/bottlenecks. Settings `factoryLog` (default
  true) turns recording off; data persists in world SavedData `scc_factory_log`.
- FactoryReport summary keys: `on` (-1 no network, 0 offline, 1 online), `m` machine count,
  `u` util permille (0..1000), `w` blocked count, `tg` top group icon, `tu` top util permille,
  `j` orders/hour, `fi`/`fo` FE in/out percent, `h` int[12] util series, `s` suggestion count.
  Report window keys: `win`, `online`, `nodes`, `ok` (1 ready, 0 recording, -1 no controller),
  `slotTicks`, `covered`, `since`, `now`, `m` list of machine tags {k key, g group, i icon,
  l label, t type, p pos long, s long[10] state counts (work, wait, block, idle, offline,
  reason counters...), lk live key, ls live state, li live item}, `util`, `tot` long[10],
  `g` groups {g,i,n,s,behind,at}, `jobs`, `lead`, `leadMax`, `active10`, `offline`, `blk` blockers
  list, `jobTicks`, `feIn`, `feOut`, `fill`, `grp` power groups, `hj/hi/ho/hb/hl/hu` history
  arrays, `map` sites. `util` is per-mille (percent = (u+5)/10).
- Observatory screen: panel max 430×290, body at (left+6, top+40), body size panel-12 × panel-64;
  header 16: `netcheck` glyph, title + ` - label`, window buttons 1 h / 24 h / 30 d at top right
  (selected); tabs at y=top+20, 6 equal tabs: overview, machines, bottlenecks, energy, history,
  map with glyphs `layout, gear, flame, bolt, history, pin` and tooltips `scc.obs.tab.<id>.tip`;
  footer `scc.obs.covered` (data duration) + updated seconds; buttons Refresh (64×15, icon cycle)
  and Close (60×15, icon close); asks server every 5 s while open; `isPauseScreen=false`.
  - overview: four tiles (38 high): Load (util %, sub waiting % · blocked %), Orders done (count,
    per hour), Lead time (time, sub longest), Power balance (value, sub in · out); top machine
    types list (top 6 by util, icon/name/count/bar) and hints list (suggestion cache tag `sugs`).
  - machines: sort buttons util/stuck/energy/name, 22 px rows, time bar per machine (4 states),
    live status line, hover tooltip counts/percent/time/reasons; click marks block in world
    (port: uses existing locate/waypoint mechanism or message).
  - bottlenecks: machine types by load with bars and details; suggestions below with gain and
    reasoning (`scc.obs.s.*`, `scc.obs.why.*`).
  - energy: 4 tiles generation/use/balance/storage; use by group; biggest consumers.
  - history: chart selector util/jobs/energy/blocked/lead; 12/24/30 bars; y labels and min/max;
    window toggle.
  - map: uses Constellation-style site map (top/iso, fit, drag, zoom, click mark), shows network
    nodes (cable/storage/controller/terminal/machine/other/observatory colours and legend
    `scc.obs.map.l.*`), live machine states pulse, tooltips.
- Hologram (`ObservatoryRenderer`): quad billboard 150×64 texture units at scale 0.0105 per px,
  hovers at y ≈ 1.62 (+0.03 sin time); faces the camera around Y; translucent dark backing quad
  `#030645` alpha 0.72, glowing frame colour by status (cyan `0x5FD97F`-ish `6281471`, warn
  `16761418`, bad `16734810`), corner brackets white 0.5, scan line; herds text by distance
  (within 12 blocks full content, further big load % + status); header
  `FACTORY · LAST HOUR`, load %, `machines N`, top machine type, `orders/h FE/t`, blocked or
  hints or `All running smoothly`; mini history bars; and big view: load %, status text, blocked
  count, top type or fine/waiting/nonet/offline. Visible up to ~32 blocks with fade.
- Recipe `stellar_observatory`: `GEG / STS / ICI` → G=glass, E=spyglass, S=star_shard,
  T=terminal, I=gold_ingot, C=comparator.

## 6. Constellation / network map

- `Constellation` builds a star-map payload from a network view: nodes with dimension index,
  position, block id palette, kind (0 cable, 1 controller, 2 storage, 3 terminal, 4 machine,
  5 wireless, 6 star machine, 7 gate, 8 cable bus), tier ordinal, state (0 idle, 1 working,
  2 full (≥95 % storage), 3 error, 4 shed, 5 offline), label (64), reason (128), used/capacity
  longs, subparts; links between adjacent loaded network nodes, `joins()` check (cable connects,
  etc.), wireless links from transmitters to receivers; cable node with exactly 2 collinear links
  is hidden and its neighbours joined (corner smoothing); max 2000 stars; parts split in 24576
  byte chunks; per-player 10 tick rate limit; nearest network within 12 blocks if no target;
  cached per view+start for 20 ticks; checks `SccSecurity.Right.TAKE`. Client data parser
  (`ConstellationData`) reassembles parts, then `ConstellationScreen` shows full map (title
  `scc.constellation.title`, Fit/Top/Legend buttons, summary `<stars> stars, <lines> lines`,
  truncated line, offline line, legend kinds/states, tooltips with name/kind/position/tier/
  energy/fill/state/reasons/click hints). Open from controller rail button or Network Tool
  "Constellation" button; also opens by click on site (normal click opens its window; shift
  marks). **In this port** `ControllerMapView` already provides the same map inside the
  controller window (adapted from this view); Observatory reuses it for its map tab. No second
  map screen is added.

## 7. Orbit Formation, satellites, pedestal, orbit light, planetarium

### 7.1 Formation and roles (`OrbitFormationItem`, `OrbitRole`, `OrbitSatelliteItem`)

- `orbit_formation` item (stack 1, rare, fire resistant): NBT list `orbit_satellites` ints
  (role ordinals, list length 4..6; missing entries -1); NBT `off` bit 1 disables. `ring(stack)`
  returns 4..6 ints (validated); `on(stack)` = `(off & 1) == 0`; `count` non-negative roles.
  Right-click toggles on/off: actionbar `scc.orbit.on`/`scc.orbit.off`, sound beacon
  activate/deactivate 0.4/1.6. Sneak + right-click on a network block tries `GearLink` binding
  (port: `GearLink` existing); tooltip lists state, energy line (250,000 FE), roles with `+35%`
  per same neighbour and combo tag, full formation `+20%`, combo lines, linked pos
  `scc.orbit.linked`, tip lines 1..3. Foil when on and count > 0.
- `orbit_satellite_<role>` items (stack 16, uncommon, role desc tooltip + tip).
- `OrbitRole` ids/colours: collect `6019178`, shoot `15753290`, heal `16095944`, light `16767334`,
  shield `6200319`, repair `16751164`, comet `15266047`, magic `12160255`.
  - `power(ring)`: per role sum over each satellite `1 + 0.35 * sameNeighbours` (same role left
    and/or right, max 2); if full formation (≥4 satellites, all roles distinct) multiply all by
    1.2. `sameNeighbours(ring, index)` = count of adjacent (circular) entries with same role
    (0..2). `partner`: shoot↔light, heal↔shield; `combo(ring, a, b)` true if adjacent circularly;
    `inCombo(ring, i)`.
  - formulas: `collectRadius = min(16, 4 + 2*p)`; `shootInterval = max(8, round(30/p))` ticks;
    `shootRange = min(16, 8+p)`; `shootTargets = p>=2 ? 2 : 1`; `healInterval = max(20,
    round(60/p))`; heal cleanses at p>=2, absorbs at p>=3; `lightLevel = min(15, 10 + round(p))`;
    `glowRadius = min(27, 1.5*(6+2p))`; `spawnRadius = min(32, 2*glowRadius)`; `shieldCooldown =
    max(20, round(160/p * (comboHealShield ? 0.6 : 1)))`; shield absorbs at p>=2;
    `repairInterval = max(5, round(40/p))`; `cometSpeed = min(0.4, 0.08*p)`; `cometStep = p>0 ?
    0.5 : 0`; `magicResist = clamp(orbitMagicResistPerStrength * p, 0, orbitMagicResistCap)`
    (defaults 15 % per strength, cap 60 %).
- Ticker (`OrbitTicker`, server player tick): finds first `on` formation in inventory, offhand
  (port: no Curios; inventory+offhand); syncs role list packed int to tracking clients when
  changed (and on start tracking / dimension change). If no active ring clears effects.
  - COLLECT every 5 ticks: pull items within `collectRadius` (not PreventRemoteMovement; not
    owner's item with age < 100) and XP orbs; cost 2 FE each (or 20 FE to insert into linked
    network first; remaining stack stays); linked network via GearLink link; item pickup delay
    respected for network insert; particles every 20 ticks if something moved.
  - SHOOT every `shootInterval`: nearest foe within range with line of sight (`BladeAbilities.isFoe`
    / port equivalent); cost 150 FE; spawn `StarBoltEntity` from offset position toward target
    (`4.0` damage, +50 % undead, pierces 2nd target when p>=2, combo shoot+light: target glows
    and bolts deal +25 % to glowing); sound amethyst chime 0.6/1.8.
  - HEAL every `healInterval`: if damaged and pay 400 FE heal 1.0; cleanse at p>=2: every 20
    ticks, every 600 ticks remove one harmful effect if pay 1000 FE, particles + amethyst
    resonate sound; absorption cap = 4 per healAbsorbs + 4 per shieldAbsorbs; refill 1 absorption
    per tick cycle (every 20 ticks, or 12 ticks with combo) cost 150 FE.
  - LIGHT: every 10 ticks, at `eye position` block: if air and block light < level and pay 10 FE
    → place `orbit_light` with level `lightLevel(p)` (respect `SccProtection.mayPlace`); if
    existing orbit light update level; mark player lighting. Every 40 ticks: hostile mobs within
    glowRadius get glowing 60 ticks (cost 5 each). Prevents monster spawns (natural/chunk
    generation/patrol) within spawnRadius. Light blocks tracked so `OrbitLightBlock` is removed
    when no longer lit.
  - SHIELD: cooldown 160/p ticks (combo factor 0.6); on hostile projectile hit (port:
    `LivingAttackEvent` source entity is projectile) cancel, pay 300 FE, set cooldown, particles
    electric spark 12 + end rod 4, shield block + amethyst chime sound, discard projectile.
  - REPAIR every `repairInterval`: for each equipment slot with damageable damaged item (excluding
    the formation), pay 40 FE and repair 1 durability; only up to 1 per cycle? original loops all
    slots and pays per item; particles when something repaired.
  - COMET every 20 ticks: if p>0 and pay 20 FE add movement speed `cometSpeed` (multiplied base
    in 1.21; in 1.7.10 add `speedBase * factor` via attribute modifier or direct) and step assist
    0.5 (1.7.10: implement step-up in tick); star trail while sprinting (client).
  - MAGIC: on incoming magic damage (`isMagic`: vanila magic, indirect_magic, wither? tags; with
    mods extra), if state.magic>0 and p>0 and pay 60 FE → reduce by `magicResist%`. Glowing
    targets hit by a player with active light role take +15 % damage.
  - State map per player: shield, shieldCombo, shieldReady tick, magic, light, shootCombo,
    lastCleanse, absorbCap; cleared on logout/respawn.
  - Debug command `state`? Not user-facing in original (only internal).

### 7.2 Orbit light and Little Star (`OrbitLightBlock`, `GadgetLights`, `LittleStarEntity`)

- `orbit_light` block: replaceable, no collision, no loot table, instabreak, push reaction
  DESTROY, light level = metadata/stored level, no render shape, no shape, propagates skylight.
  On place schedules tick 20; tick removes itself if no `OrbitTicker.lightsHere` and no
  `GadgetLights.lightsHere` (active sun/flash/little star); else reschedules. No item in creative
  tab. Light level default 12, property LEVEL 0..15 (1.7.10 metadata 0..15).
- `GadgetLights`: static sets of mini sun positions per dimension; `flash(world, pos, ticks,
  level)` sets/updates an orbit light at air low-light position and tracks expiry; `lightsHere`
  true if unexpired flash at pos, sun within 9 blocks, or glowing alive LittleStarEntity within
  1.5 blocks. Cleared on server stop.
- LittleStar setting `littleStarLightBlocks` (default false): when on, the Little Star places
  invisible light blocks in dark places; otherwise client-only glow. In port the LittleStar class
  is in gravity; hook from cosmos tick or extend it (small change) so setting works.

### 7.3 Constellation Pedestal (`ConstellationPedestalBlock/Menu/Screen`, expansion items)

- Block: shape `1..15 × 0..3 × 1..15` + `4..12 × 3..11 × 4..12` + `0..16 × 11..14 × 0..16`;
  property `SLOTS` 4..6 (default 4, metadata in 1.7.10); strength 3.5/6, metal sound, requires
  correct tool, no occlusion, light 6. Drops itself copying `slots` (needs TileEntity or item
  drop with metadata). `slots(world,pos)` reads block metadata.
- Right-click with `ConstellationExpansionItem`: if slots >= item.slots() actionbar
  `scc.pedestal.expansion.already`; else if slots < item.slots()-1 actionbar
  `scc.pedestal.expansion.need_i` (I needed first for II); else set slots, consume item (unless
  creative), sound amethyst resonate + beacon select, 20 END_ROD particles, actionbar
  `scc.pedestal.expansion.done %s` (gold). Expansion I item (slots 5, stack 16, uncommon); II
  (slots 6, stack 16, rare, foil). Tooltips `scc.pedestal.expansion.tip` (slots) and
  `.tip_i`/`.tip_ii`.
- Right-click otherwise opens menu (title `block.scc.constellation_pedestal`), 236×214:
  formation slot center at (42,54) (1 stack, only OrbitFormationItem), 6 satellite slots on ring
  radius 30 around (42,54) for `slot<open`: angle `-π/2 + i*2π/n`, rounded; inactive slots placed
  at center and disabled; `mayPlace` satellites only if slot active and formation non-empty;
  player inventory at (37,132) 9×3 and hotbar (37,190). Ring positions `ringPos(n)`.
  - Formation change (server): if formation stack identity changed, rebuild satellite slots from
    `OrbitFormationItem.ring(formation)` (item placeholders for roles or empty); satellites are
    placeholders, not stored items.
  - Satellite change: writes `ring()` = placeholder roles + extra roles beyond `open` (trim
    trailing -1) into formation NBT list `orbit_satellites`.
  - Closing (`removed`): if formation present, drop formation (satellites remain in NBT); if not,
    drop satellite slots. In port use a tile entity/saved container so items survive chunk unload,
    block break and restart exactly once.
  - Quick move: shift-click moves formation/satellites back to inventory or from inventory to
    matching slots.
  - Screen: stage 92×106 at (6,18) with ring, center formation glow, slot boxes at ring
    positions + center `slotAround`; lines of effects on right at x=104 (wrapped to width 124-ish,
    autoshrink from scale 0.75 to >0.5 if >98 px high): empty text `scc.pedestal.empty`
    (slots), locked hints for <6; if formation: each role line `● detail(...)` in role colour,
    full formation (gold), combos (purple), extra count (yellow), bonus line (dark grey). Detail
    lines `scc.orbit.detail.*` use values from role formulas (2 decimals trimmed). Slots 5/6
    hovered empty show tooltip `scc.pedestal.slot.formation`/`.satellite`. Combo glowing line and
    same-role line colours on ring; orbiting dots on ring; combo outline (`-3703297` ~ purple).
- Recipes: `constellation_expansion_i`: `AEA/SCS/AEA` (A=amethyst_shard, E=red_dwarf_ember,
  S=stellar_steel_ingot, C=ender_eye); `constellation_expansion_ii`: same with E=blue_plasma,
  C=end_crystal; `constellation_pedestal`: `GAG/QEQ/QQQ` (G=gold_ingot, A=amethyst_shard,
  E=ender_eye, Q=quartz_block). Expansion II conditional? no conditions. (amethyst_shard has no
  1.7.10 vanilla; use OreDict gemAmethyst fallback quartz — see §9.)

### 7.4 Planetarium (`PlanetariumBlock/Entity/Menu/Screen/Renderer/Projection`)

- Block: shape `0..16 × 0..5 × 0..16` + `1..15 × 5..15 × 1..15`; strength 3.5/6, metal sound,
  requires correct tool, no occlusion, light 7. On placed records owner UUID+name. Right-click:
  if not owner and not OP (permission 2) → actionbar `scc.planetarium.notyours %s` (grey), no
  menu. Sneak+right-click toggles projection on/off (`scc.planetarium.projection.on/off`, gold,
  amethyst chime 0.7 pitch 1.5/0.8) and syncs; otherwise opens menu (title `block.scc.planetarium`).
  Neighbour/place updates `powered = hasNeighborSignal`; `projecting = projection && !powered`.
  NBT `PlanetOwner` UUID, `PlanetOwnerName`, `PlanetProjection` (default true), `PlanetPowered`.
  Tooltips `scc.gadget.planetarium.tip1..3`.
- Menu (no slots, hidden 41 dummy slots at -2000,-2000, active false, cannot pick up) 256×214:
  `PLANETARIUM_MENU.SLOTS=41`, `ACT_FORMATION=60`, `STAR_SIT=5000`, `STAR_CALL=5001`,
  `STAR_RANGE=128`. `entries(player)`: index order hands/armour/offhand/hotbar first
  (`{39,38,37,36,40,selected}`, unique) then main inventory 0..35, filtered by `shows(stack)` =
  `StellarGear.isGear(stack) || StarGadgets.isPowered(stack)` (port powered: gravity gauntlet,
  star lasso, orbit formation, mini sun if ported: port has Gauntlet/Lasso/Bubble/Grenade; show
  gear, gauntlet, lasso, formation). `stars(player)`: alive `LittleStarEntity` within 128 owned by
  player. Button action encoding: `index*64 + action` for gear panels / formation toggle
  (action 60 toggles `off` bit of OrbitFormationItem); `StellarGear.apply(stack, action)` for
  gear; plays UI click 0.4/1.6 on success; sets inventory changed. Star actions 5000/5001:
  if no stars → actionbar `scc.planetarium.nostar` (grey); 5001 recall all (`recall(player)`)
  and actionbar `scc.planetarium.called %s` (gold); 5000 if any not sitting → set all sitting
  true else false; actionbar `scc.star.sit` / `scc.star.follow` (gold). (Port LittleStarEntity
  needs methods `sitting()/setSitting()/recall()` — check gravity; sitting exists package-private;
  add public methods/recall if missing.)
- Screen 256×214: left list at (6,32) 112 wide, 7 rows of 22 px, scroll; item icon, name,
  charge bar (86×(energy/capacity), colour tier or `-14802`; red when 0), footer `x-y / n` when
  scrollable; summary line y=19: `%s items - charge %s / %s FE`; empty text wrapped.
  Right panel: orrery stage 33 high at (124,32): sun/ring, selected item icon and energy arc,
  two orbiting planets (colours 7316223, 16738894); item name/tier or `Gadget`/energy line;
  if gear → `GearPanel` controls; if OrbitFormation → `Satellites in the ring:` and role rows
  colour dot + title, or `No satellites yet`; else `Nothing to switch - this gadget only shows
  its charge.`; formation on/off button 30×13 at right (selected state, tooltip
  `scc.planetarium.formation.tip`). Bottom: Little Stars line `Little Stars: %s (%s following,
  %s sitting)` or `No Little Star of yours nearby`, and buttons Sit/Follow + Call (hidden when no
  stars) with tooltips. `total` line uses `StellarGear.fe`. Mouse wheel scroll; click list
  selects. Right-clicking formation toggling goes through server menu action. Screen does not
  pause game.
- Projection (`PlanetariumProjection`): range 12, dome 7, 48 orbit dots per sky object, 40 random
  background stars, refresh fixed geometry every 200 ticks, sky objects every 10 ticks. Only when
  `planetariumProjection` client config on and `entity.projecting()`. Intensity = clamp((12 -
  rawLight(above))/6, 0, 1), rawLight = max(block light, skylight - daylight reduction) where
  daylight factor from time of day and rain/thunder (exact formula in source lines 38-57).
  Raycast from `(0.5, 0.62, 0.5)` in each sky object direction (only y >= -0.05) up to 12 blocks;
  hits become wall/ceiling spots with face, misses are projected on dome radius 7 as billboard.
  Draws orbit dots pulsing (alpha 0.25..0.55 * intensity * (face?1:0.6)), background stars
  (0.45*intensity, colour 14543103, pulsing), sky objects glow (size*2.2) + core (size*0.025 +
  size*0.12) in object colour/white mix 55 %. Renderer also draws physical orrery at y 0.59375:
  golden sun (scale 0.05625) rotating, 3 orbits radii 2.9/4.3/5.6 px? (values in 1/16 blocks:
  0.0625*[2.9,4.3,5.6]) with tilt 8/-6/4 deg (values [2.9,2.4,8.0,0.0], [4.3,1.5,-6.0,2.1],
  [5.6,0.9,4.0,4.2]) and 20 dots each, 3 planets (sun colours 7316223, 16738894, 16762414) with
  phases and rotations; bounding box 13 blocks inflate when projecting else 0.25. Need VoxelMesh
  / StarVoxels equivalence: port uses StarModel/StarRender; we can approximate with small
  billboard/box models matching colours/sizes (document simplification).
- Recipe `planetarium`: `GGG / SES / QQQ` → G=glass, S=stellar_steel_ingot, E=ender_eye,
  Q=quartz_block.

### 7.5 Orbit recipes

- `orbit_formation`: `GAG / ASA / GAG` (G=gold_ingot, A=amethyst_shard, S=stellar_steel_ingot).
- Satellite pattern for all: ` A / IXI / R ` (A=amethyst_shard, I=iron_ingot, R=redstone), X:
  collect=hopper, comet=feather, heal=glistering_melon_slice, light=glowstone, magic=lapis_block
  (conditional on a magic mod in 1.21; **in 1.7.10 no optional magic mod required → register
  unconditionally**, note deviation), repair=anvil, shield=shield (1.7.10 has no shield item;
  fallback: iron ingot? see §9), shoot=dispenser.

## 8. Registration, creative tab, textures, sounds, recipes, NEI, lang

- Creative tab order (original `SccTab`/`SccRegistry`): `meteorite` before `star_shard`;
  `sky_sensor` after `gravity_lift`; `chrono_dial` between `item_collector` and `toggle_bus`;
  `stellar_observatory` after `toggle_bus` (job_accelerator absent in port); `orbit_formation`,
  8 satellites, expansions, pedestal before `star_shield`; `planetarium` after `little_star`;
  `star_logbook` after `portable_scanner` before `design_brush`. `orbit_light` has no item.
- Textures (copied from `x/assets/scc/textures/block|item`):
  `meteorite.png`, `meteorite_hot.png` (+mcmeta), `sky_sensor_side/top` (+`_on`),
  `constellation_pedestal_bottom/side/top`, `planetarium_bottom/frame/side/top`,
  `observatory_bottom/brass/dome/dome_top/drum/drum_active/lens/lens_active/side/side_active`
  (+mcmeta for side_active), `star_shard.png` (already in port? add if missing),
  `constellation_expansion_i/ii.png`, `orbit_formation.png`, `orbit_satellite_*.png` (8),
  `star_logbook.png`, `chrono_dial` uses no own block texture in original assets (model from
  block model; port can use `scc_unofficial:star_forge/plate` or added `chrono_dial` texture).
  `orbit_light` has no texture (invisible).
- Sounds: copy `x/assets/scc/sounds/{meteor_catch,meteor_flyby,meteor_impact}.ogg` into local
  sound domain; register in `sounds.json` with subtitles `subtitles.scc.meteor_catch/flyby/impact`.
  Gravity lift sound already ported.
- Recipes: §1.5 (meteorite has no recipe), sky_sensor, chrono_dial, star_logbook,
  stellar_observatory, constellation_pedestal, expansions I/II, planetarium, orbit_formation,
  8 satellites. All in the recipe config category (`recipes` toggle) and NEI.
- NEI: new crafting recipes appear automatically in NEI; `NeiRecipePages` `NO_WAY_EXCEPTIONS`
  currently lists `star_shard`, `chronon`, `starlight`; after meteors exist, `star_shard` is
  obtainable and must be removed from that set (the test must still explain `chronon` until a
  Stellar Cradle source exists). Add pages for star shard / meteorite loot? At least show
  recipes; optional custom NEI page for observatory/logbook not needed.
- Server settings (`SccServerConfig`): `factoryLog` bool true, `meteors` bool true,
  `meteorChance` int 12 (0..100), `meteorsAvoidClaims` bool true, `meteorShowers` bool true,
  `meteorShowerEvery` int 1 (1..100), `meteorShowerMeteors` int 4 (0..20),
  `littleStarLightBlocks` bool false, `chronoSkipCost` int 1 (0..64; 0 free),
  `chronoHoldCost` int 1 (0..64), `chronoWeatherCost` int 1 (0..64),
  `orbitMagicResistPerStrength` int 15 (0..100), `orbitMagicResistCap` int 60 (0..100),
  `orbitVisualsEnabled` bool true (also `/scc orbitvisuals [status|on|off]`).
  Clamps: meteorShowerEvery 1..100; meteorShowerMeteors 0..20; orbitMagic* 0..100;
  negative chrono costs default to 1.
- Commands: `/scc meteor [x y z]` (OP), `/scc sky shower`, `/scc sky shower jump` (OP),
  `/scc orbitvisuals [status|on|off]` (OP). `/scc sky` and `/scc sky conjunction` are from the
  sky task; do not duplicate if already handled by Conjunctions.
- Client settings mentioned in `SccConfig`/F7 (not server): `shootingStars`, `planetariumProjection`,
  `orbitOwn` (always/third/never), `orbitHideFromOthers`, `orbitSize` (small/normal/large),
  `orbitStyle` (classic/constellation/halo), `orbitTrail`, `littleStarGlow`. Port reuses
  `TerminalPreferences.starAnimations` and adds a small `cosmos` client config where useful.
- Language: all keys in §1–7; `en_us.json` and `pt_br.json` of the original are the authority;
  port stores them in `assets/scc_cosmos/lang/en_US.lang` and `pt_BR.lang` plus any needed keys in
  existing domains (settings help keys `scc.help.setting.<name>` in `scc_unofficial`).
- Messages: `scc.meteor.burned/caught/impact/impact.where`, compass keys,
  `scc.msg.meteor_shower.*`, `scc.pickup`-style no; `scc.chrono.other.placed`,
  `scc.gui.chrono.*`, `scc.sky_sensor.*`, `scc.starlog.*`, `scc.obs.*`, `scc.orbit.*`,
  `scc.pedestal.*`, `scc.planetarium.*`, `scc.star.sit/follow`, item tooltips.

## 9. What 1.7.10 / GTNH cannot do and what takes its place

| Original (1.21.1) | 1.7.10 / GTNH stand-in |
|---|---|
| `raw_iron`, `raw_copper`, `raw_gold` in meteorite loot | OreDictionary/material entries fitting GTNH early game: GT crushed ores (`crushedIron`, `crushedCopper`, `crushedGold`) / `dustIron`? Use ore dictionary `crushedIron`/`crushedCopper`/`crushedGold` first, else ingots/nuggets? The port chooses: `oreCrushedIron` (or item from `gregtech`), `crushedCopper`, `crushedGold`; fallback `dustIron`/`dustCopper`/`dustGold` or vanilla iron/gold ingot + copper GT item. Document mapping in code table. Amounts keep weights/counts (1..3, 2..4, 1..2). `redstone` stays `dustRedstone`/redstone, `lapis_lazuli` stays `gemLapis`, `quartz` stays `gemQuartz`, `amethyst_shard` stays ore `gemAmethyst` fallback quartz, emerald/diamond stay gems. |
| `c:raw_materials` / `c:ores` bonus candidates | OreDictionary entries containing `ore`/`crushed`/`dust`/`ingot`? Original candidates are raw ore items + ore blocks. Port scans OreDictionary ore names (`ore*`) and raw/crushed names, transforms to the ore item (for `ore*` names whose value is an ore block, add block; for crushed/dust entries add that item), filters: not in `meteorite_excluded` names (ancient debris/netherite/allthemodium/vibranium/unobtainium/draconium/inferium/prosperity/soulium by registry name or ore prefix), rarity != COMMON (port checks `EnumRarity` via `item.getRarity(stack)` for non-COMMON), not fire resistant (1.7.10 has no fire-resistant item flag; check item is not `Items.blaze_rod`/netherite/ancient debris names), namespace != our mod. Never returns endgame ores (blacklist by ore/name regex: ancient, netherite, allthemodium, vibranium, unobtainium, draconium, awakened, inferium, prosperity, soulium, neutronium, dark, singularity, infinity, cosmic, awakened, chaotic, endgame). Bonus count 1..2, chance 0.35, 1 pick. |
| blackstone, basalt, smooth basalt, magma block, coarse dirt, rooted dirt, blackstone slab | Use vanilla 1.7.10 closest: `Blocks.obsidian`? Better check OreDictionary/registry names for GTNH/Et Futurum equivalents at runtime (`etfuturum:blackstone` etc.) and fallback: blackstone→`Blocks.obsidian` (dark), basalt→`Blocks.stone`? (grey), smooth basalt→`Blocks.stone`, magma block→`Blocks.netherrack` (hot red) or `Blocks.lava` never, coarse dirt→`Blocks.dirt` (1,0), rooted dirt→`Blocks.dirt` (1,1?) use `Blocks.dirt` meta 0 or 1, blackstone slab→`Blocks.stone_slab` (stone brick slab meta 5 or cobble slab). Prefer resolving common GTNH blocks by registry id if present, fallback vanilla. This only affects appearance, not crater rules. |
| `minecraft:amethyst_shard` | OreDictionary `gemAmethyst`; fallback quartz (matches existing forge recipes). |
| `minecraft:amethyst_block`? none in our recipes | n/a |
| `minecraft:spyglass` in observatory recipe | No 1.7.10 spyglass. Use `lens_basic` (existing item) or 2 copper ingots + gemAmethyst as docs suggest; prefer `lens_basic`? It is thematically a spyglass lens and obtainable. Document. |
| `minecraft:ender_eye`, `end_crystal`, `quartz_block`, `daylight_detector`, `comparator`, `clock`, `hopper`, `anvil`, `dispenser`, `glowstone`, `feather`, `glistering_melon_slice`, `lapis_block`, `book`, `glowstone_dust`, `gold_nugget` | All exist in 1.7.10 vanilla. |
| `minecraft:shield` (shield satellite recipe) | No 1.7.10 vanilla shield; use `star_shield` if available? Port has `star_shield` item registered (Gear.SHIELD) — use it (thematic and existing). If null fallback iron block. Document. |
| `scc:terminal` in observatory recipe | Port block is `scc_unofficial:storage_terminal`; use that item. |
| `scc:cable` in chrono recipe | Port block is `scc_unofficial:cable`; use that item. |
| `orbit_satellite_magic` conditional on magic mod | No required mod; register unconditionally (docs note GTNH has magic mods but no requirement). |
| `Curios` charm slot for formation | 1.7.10 has no Curios; search main inventory + offhand (port has `PlayerItems`/`OffhandCompat` helpers); adding Curios compat is optional mod code, not needed. |
| `DataComponents` (off bit, ring list, link GlobalPos) | Use NBT tags on ItemStack (`StellarGear.tag`; `off`, `orbit_satellites`, `link` — port `GearLink` already stores link in NBT). |
| `DataComponents.FIRE_RESISTANT`, item tags `c:is_magic` damage type | No item fire-resistant flag; no damage type tags; check vanilla damage source names (`magic`, `indirectMagic`, `wither`) and optional mod names if present. |
| `StatusEffect ABSORPTION` attribute `MAX_ABSORPTION`, `STEP_HEIGHT` attribute | 1.7.10 has absorption amount (`EntityLivingBase.getAbsorptionAmount/setAbsorptionAmount`, verify) but no max absorption attribute: track cap in per-player state and clamp manually. Step assist: 1.7.10 has no step height attribute; implement in player tick by detecting horizontal collision with a 1-block step and shifting up (or use `player.stepHeight = 1.0F` temporarily? `EntityLivingBase.stepHeight` exists in 1.7.10!). Set stepHeight 1.0 while comet active and restore when off; document. |
| `Attributes.MOVEMENT_SPEED` modifier | 1.7.10 has movementSpeed attribute (`SharedMonsterAttributes.movementSpeed`); add/remove transient modifier like original, or multiply base via `getEntityAttribute(...).applyModifier` with UUID. |
| `DamageSource.is(tag)` | Check `damageType` string / `Source` and known names. |
| `ServerPlayer`/`ServerLevel` | Use `EntityPlayerMP`/`WorldServer`; world time via `worldObj.getWorldInfo().getWorldTime()`, `setWorldTime`, `worldObj.setRainStrength` / `WorldInfo` flags, S03 packet `S03PacketTimeUpdate` or `worldObj.setWorldTime` (sends to clients? In 1.7.10 `World.setWorldTime` on server sets total world time? check API; may need send `S03PacketTimeUpdate` to all players in dimension). |
| WorldSavedData in 1.21 SavedData | `WorldSavedData` + `MapStorage` (see `OrderChoicesData` pattern in port). |
| `NeoForge` payloads | 1.7.10 FML `SimpleNetworkWrapper` messages (as existing `SkyNetwork`, `ForgeNetwork`, `ToolsNetwork`), with side registration; server-bound only validated on server thread. |
| `RenderType`, `VoxelMesh`, shaders, `GuiGraphics` | 1.7.10 `Tessellator`, `GL11`, `Gui`/`GuiContainer`, `FontRenderer`, `SccContainerScreen`/`SccGui`/`StarFx`; approximate 3D shapes with models/billboards and copy colours/sizes. |
| Modern sky renderer events / `Minecraft.getToasts()` | Forge 1.7.10 client tick HUD overlay for toasts; sky renderer hook in `StarSkyRenderer` (already custom IRenderHandler in port) for shooting stars; meteor entity renderer via `RenderingRegistry.registerEntityRenderingHandler`. |
| `FTB Chunks` / `Open Parties and Claims` APIs | 1.7.10 GTNH uses **ServerUtilities claims** (`serverutilities` / FTBUtilities?) plus the port's own `SccProtection`/security. Implement claim check via `SccProtection` (and optional reflection for FTBUtilities/ServerUtilities if present), plus `BreakEvent`/block break protection. Default `meteorsAvoidClaims=true` avoids all protected areas. Never load/generate chunks; only operate when `world.blockExists` and chunk is loaded. |
| Waterlogged chrono dial | Always dry; shape and behaviour same. |
| `place`/`break` events with fake player | 1.7.10 Forge `BlockEvent.BreakEvent` exists (with FakePlayer from `FakePlayerFactory.get(world, profile)`); use it for protection. `SccProtection.mayPlace` port equivalent inspect. |
| `StarLog` advancements | Port has no `scc` advancements; award milestones directly at the port's events/hooks and keep the same milestone ids/hints; ADV kind entries fall back to direct hooks (document). Unknown icons fall back to barrier only if missing. |
| `FactoryLog` full 30-day analytics of 1.21 | Port implements a faithful lightweight tracker on the server: samples networks with a Calculator Controller (loaded chunks only) every 5 s from controller tick/global tick, stores per-network ring history (12×5 min, 24×1 h, 30×1 d), machine live states (processing calculator work/idle, star forge phase/status, quarry running/progress, harvester status, calculators/terminals/storage, controller energy/rates via `usedLastSecond`, `fedLastSecondValue`, `ratePerTick`, `stored`, `capacity`), storage fill, groups, blocking reasons where exposed; export the same report keys used by the ported Observatory screen/hologram where available (others 0/omitted and documented). It does not record when no controller exists (`ok=2`/no controller message), matching original. |
| `OrbitRole` magic mods / Curios / Iron's Spellbooks attribute | Only vanilla magic damage sources; no spell_resist integration; note. |
| `Planetarium` projection ray trace and 3D voxel meshes | 1.7.10 `World.rayTraceBlocks` + Tessellator billboards/discs; orrery drawn as textured/colored boxes/billboards at same positions/colours; no shaders. |
| `littleStarLightBlocks` | Port LittleStarEntity already exists; add hook so setting false = no world light blocks, true = place orbit light blocks in dark spots near the star. |
| `scc:star_shard` | Already exists in `ForgeMaterials`; now obtainable from meteorites and harvester catches. Remove from NEI no-way list. |
| `scc:chronon` | Remains not obtainable until the Stellar Cradle task; Chrono Dial recipe and Star Logbook entry exist and are documented as waiting for that source. Do not fake a source. |

## 10. Verification notes (for the reviewer)

Everything in the study is a reading of the 1.7.3 source; shapes, colours, sizes and formulas
are copied numerically. The port cannot be proven by unit tests alone: the final report lists
what to look at in the real game (meteor flight/catch/impact/crater, sensor modes and window,
chrono dial time/weather skip animation and Chronon cost, logbook toast/screen, observatory
hologram/window/map, pedestal install/remove/slots, planetarium list/panel/projection, orbit
satellites/sounds/light, dedicated server with no optional mods, item counts before/after).

## 11. Port implementation notes and reviewer checklist

### 11.1 Where the port lives

- New package `io.github.miguelsilvaporto.sccport.cosmos` (common) and `...cosmos.client` (`@SideOnly(Side.CLIENT)`), registered by its own `@Mod(modid = "scc_cosmos")` (`CosmosMod`). Shared port changes are limited to: settings in `ControllerConfig`/`ControllerCommandLogic`, `CommandNetwork` hooks, `SccTab.ORDER` (18 new entries), `NetworkBlocks` (Chrono Dial + Observatory), `ProcessingOrders`/`TileEntityStarForge` milestone hooks, `LittleStarEntity` public sit/recall, `NeiRecipePages.NO_WAY_EXCEPTIONS` (now `chronon`, `starlight`) and tests.
- Commands: `/scc meteor [x y z]`, `/scc sky [conjunction]`, `/scc sky shower [jump]`, `/scc orbitvisuals [status|on|off]`; all new server settings are in `ControllerConfig` and `config/scc_unofficial-server.json` (or the port's normal config file) with `scc.help.setting.<name>` in en_US/pt_BR.
- Resources: `assets/scc_cosmos/lang/en_US.lang` + `pt_BR.lang`, block textures under `textures/blocks`, item textures under `textures/items`, `meteors` sounds and `sounds.json` copied from the 1.7.3 resources, licence recorded in `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`.

### 11.2 Deviations from the 1.21.1 original (all intentional and documented)

| Area | Port behaviour |
|---|---|
| Stepped block shapes | Chrono Dial / Constellation Pedestal / Observatory / Planetarium use one 1.7.10 bounding box (`setBlockBounds`) instead of three boxes; Chrono Dial, Observatory and Planetarium draw their 3D parts in a TESR. Icons use the original copied textures. |
| Meteor entity / loot | `MeteorEntity` uses the data watcher for start/end/duration/mode and `CosmosMeteorRenderer` (Tessellator trail/halo + hot block icon). Loot uses GTNH OreDictionary candidates (`ORE` weights unchanged), GT crushed/dust/ingot fallbacks; the original excluded ordnance/endgame names are filtered. Bonuses are 35% per meteorite with a 1..2 count, same as 1.7.3. |
| Meteor showers | Day arithmetic (`day % 8 == 4`, `meteorShowerEvery`, 13000..23000 active, 12000..23000 "tonight") is exact. Shooting stars are a small client Tessellator overlay (`ShootingStars`). |
| Sky Sensor | All nine modes and comparator values use `SkySensorRules`; window and block are full ports. Meteors are counted within 128 blocks via `getEntitiesWithinAABB`. Mode, star, threshold and invert travel in the block item (`BlockSettings`) and restore on placement. |
| Chrono Dial | Chronon is taken with `NetworkView.extract` (simulate then take; shortfall returned). Time skip is a 60-tick smoothstep animation with `S03PacketTimeUpdate`; holding/fixed time uses `World.setWorldTime`. Weather sets `WorldInfo` flags and rain/thunder strength and broadcasts `S2BPacketChangeGameState` (1/2/7/8). Armillary sphere is Tessellator rings/boxes in `CosmosChronoRenderer`. Time mode, weather mode and hour travel in the block item; the placer becomes the owner on placement. |
| Star Logbook | Stored in a per-world `WorldSavedData` (`scc_cosmos_starlog`); toast is a HUD overlay (`StarLogToast`), not a vanilla toast. `StarLog` scans inventory and nearby loaded tiles directly; order/forge hooks and inventory checks award the original ids. Features that do not exist in the port yet (`cradle`, `wormhole`, Chronon source) stay unreachable and grey, never faked. |
| Observatory | Live scan of the connected `NetworkView` plus persisted per-observatory history rings (12 x 5 min, 24 x 1 h, 30 x 1 d) in the tile's NBT. Report keeps the original key names where 1.7.10 has the data (`win`, `online`, `ok`, `nodes`, `m`, `g`, `util`, `tot`, `jobs`, `lead`, `feIn`, `feOut`, `fill`, history arrays, `map`, `summary` keys `on/m/u/w/tg/tu/j/fi/fo/h/s`); 1.7.10 has no NBT long arrays, so state/history counts are int arrays. Bottlenecks/suggestions are basic (load, blocked, offline). The map tab draws the real report sites with kind colours; drag/zoom/mark highlighting and the full multi-tab chart controls of 1.21 are simplified. Hologram is a Tessellator billboard with status/load/mini-bars, visible to ~36 blocks. Its `Obs` history tag travels in the block item (`BlockSettings`) across break/re-place. |
| Observatory factory log | Recording runs on each Observatories' 100-tick refresh; there is no separate global FactoryLog collector. `factoryLog=false` stops history sampling and shows `ok=0`. All data stays in world save via the tile NBT. |
| Orbit Formation | Inventory scan only (no Curios). Formation NBT keeps `orbit_satellites` (now an int array on the same key) and `off`; own 250,000 FE buffer, then worn Stellar Exo chestplate. |
| Star bolts | No custom projectile entity: the Gunner fires a real range/LOS check, pays 150 FE, deals 4 damage (+50% undead, +25% glowing combo), supports the strength-2 second target, and plays the original particle/sound feedback. This avoids a new entity id and is documented for the reviewer. |
| Orbit light | Invisible block with metadata light 1..15, side/lookup safe, zero drops/collision, updated every 20 ticks by `OrbitLights` (expiry) and the Little Star setting. No creative-tab item. |
| Constellation Pedestal | Formation is a real tile slot; the six satellite slots are virtual placeholders generated from the formation's ring NBT. Clicking/taking clears the role and gives the matching satellite item; placing consumes one item and writes the role. Closing/breaking never duplicates or loses the formation or placeholders. Pedestal item NBT stores `PedestalSlots` so expansions survive breaking. |
| Planetarium | Menu has 41 hidden slots matching the original count: 40 real player-inventory slots (36 main + 4 armour; 1.7.10 has no offhand) to keep item charge/NBT synced plus one non-interactive dummy slot, all at (-2000,-2000). Gear switches reuse the port's `GearPanel`; formation toggles via action 60; Little Stars use public `sitting()/setSitting()/recall()`. Projection is a client TESR with raycast/dome points and glow (no VoxelMesh/shaders); orrery is Tessellator rings + planets. The projection toggle travels in the block item; the placer becomes the owner on placement. |
| Recipes | `amethyst_shard` uses OreDictionary `gemAmethyst` with quartz fallback; spyglass uses the Basic lens (`Sky.LENSES[0]`); terminal uses the port storage terminal; shield satellite uses `star_shield` (fallback iron block); `end_crystal` uses the registered item if present, else Nether Star; Magic Ward is unconditional. Obsidian/blackstone/basalt/magma/coarse dirt/rooted dirt fall back as documented in §9 and resolve `etfuturum:*` blocks when present. |
| StarStats hooks | Hooked: meteors caught, shower nights, completed orders, items crafted by orders, Star Forge runs. The joiner hooks are `StarStats.stored(player, amount)`, `StarStats.quarry(player, amount)`, `StarStats.wormhole(player, amount)`, `StarStats.cradle(player)` and `StarStats.chronon(player)` (the last two award their logbook milestones). `stored`/`quarry`/`wormhole` remain counters until those systems call them; no fake totals are recorded. |

### 11.3 Canonical orbit package and the Stellar Cradle joiner

The merged `agent/omp/orbit-satellites` implementation is canonical under `io.github.miguelsilvaporto.sccport.orbit`
(mod id `scc_orbit`). The duplicated Cosmos copy of Orbit Formation, satellites, expansions, Constellation
Pedestal, Orbit Light, their window/recipes/textures/texts/commands/settings/tab entries/sounds and orbit-only
tests were removed from `sccport.cosmos`. Registry names stay as the orbit task registered them:
`scc_orbit:orbit_formation`, `scc_orbit:orbit_satellite_<role>`, `scc_orbit:constellation_expansion_i/ii`,
`scc_orbit:constellation_pedestal`, `scc_orbit:orbit_light` (no item). Planetarium, Star Logbook, statistics,
`/scc` commands and the gear panel now point at `orbit` classes (`OrbitFormationItem`, `OrbitRole`,
`ContainerConstellationPedestal`, `OrbitLightSupport`, `OrbitContent`).

| Area | Cosmos copy (removed) | Canonical orbit implementation |
|---|---|---|
| Ring representation | `int[]` ring in `OrbitRole` | `List<Integer>` ring with container `extra()` trimming; `OrbitRole.detail(ring, role)` made public for the planetarium window (same formulas/texts as the old private GUI copy). |
| Formation toggle | `ItemOrbitFormation.toggle` root NBT | `OrbitFormationItem.toggle(stack)` flips `StellarGear` `off` bit and returns `on(stack)`; NBT stays in the `StellarGear` sub-tag (`orbit_satellites` int array, `off`, energy default 0, matching the original and the orbit study). |
| Pedestal | Block item NBT `PedestalSlots`, drops through `getDrops`/pending map, no tile inventory | Tile-backed 7-slot pedestal (`TileEntityConstellationPedestal`), block metadata 0..2 for expansion slots, one-item guard, real formation stack and virtual satellite placeholders, `breakBlock` drops formation/satellites once and closes viewers with `viewer.closeScreen()` (never `closeContainer`). |
| Orbit ticker/effects | Shield only removed arrows, glow ignored expiry, light/owner gaps | Timed `OrbitGlow`, full projectile/absorption/ward handling, Little Star protection/owner checks, light metadata, config/hide/sync packets and optional Baubles lookup. |
| Orbit Light | `cosmos.BlockOrbitLight`, no owner/protection, light default 12/min 1 | `OrbitLightBlock` with metadata light 1..15 (`light(0) == 12`), invisible/replaceable/no drops, 20-tick check through `OrbitLightSupport.lightsHere`, owner/protection checks, and the new shared keeper hook below. |
| Textures/lang/recipes | Cosmos copies | Textures and recipes live under `scc_orbit`; the 14 `scc.guide.stellar_gear.orbit*` keys moved to `assets/scc_orbit/lang/{en_US,pt_BR}.lang`; `scc_cosmos` no longer duplicates orbit keys. |

**Stellar Cradle joiner (do not merge `agent/omp/stellar-cradle`; follow these steps):**
1. Remove `cradle/BlockOrbitLight.java` and its `GameRegistry.registerBlock(ORBIT_LIGHT, null, "orbit_light")` registration. Do not register a second `orbit_light` block or item.
2. Use the canonical block `OrbitContent.ORBIT_LIGHT` (`scc_orbit:orbit_light`, `OrbitLightBlock`) everywhere the cradle placed or checked `Cradle.ORBIT_LIGHT` (`TileEntityMiniSun`, `SunLights`, etc.); check `block instanceof OrbitLightBlock` if a type test is needed. Mini Sun places metadata 15, which `OrbitLightBlock.light(15)` returns as 15; `OrbitLightBlock.updateTick` removes the block when no keeper reports a light at that position.
3. In the cradle's initialization (after orbit's `OrbitContent` fields exist at runtime), register the Mini Sun as a keeper instead of editing `OrbitLightSupport`:
   ```java
   OrbitLightSupport.registerKeeper(new OrbitLightSupport.LightKeeper() {
       @Override
       public boolean lightsHere(World world, int x, int y, int z) {
           return SunLights.lightsHere(world, x, y, z);
       }
   });
   ```
   (A lambda `OrbitLightSupport.registerKeeper((world, x, y, z) -> SunLights.lightsHere(world, x, y, z));` is equivalent.) `OrbitLightSupport.lightsHere` checks `OrbitTicker.lightsHere` first, then every keeper (exceptions ignored), then the Little Star option, so both Lantern/Little Star and Mini Sun keep the same block alive.
4. Keep `SunLights` for its spawn guard, reach-9 lookup, `count` and `clear` on server stop; remove any duplicate block registration, textures or lang keys for a second orbit light. No Orbit Light item is registered (creative tab has none).
5. Wire the logbook/statistics joiner hooks with one call each: `StarStats.cradle(player)` when a cradle is completed, `StarStats.chronon(player)` when Chronon is produced, and `StarStats.stored/quarry/wormhole(player, amount)` from those systems. The calls are idempotent for milestones and accumulate counters without loss.

### 11.4 Reviewer checklist (in-game, no server needed to be started during development)

1. Creative tab: 18 new entries appear at the original positions (`meteorite` before `star_shard`, `sky_sensor` after `gravity_lift`, `chrono_dial` between `item_collector` and `toggle_bus`, `stellar_observatory` after `toggle_bus`, orbit formation/satellites/expansions/pedestal after `gravity_grenade` before `star_shield`, `planetarium` after `little_star`, `star_logbook` before `design_brush`). No Orbit Light item.
2. Meteor: `/scc meteor` as OP at night near a player; watch the trail, hear flyby, find the crater (magma/obsidian/stone fallbacks), mine the hot Meteorite (light 12 cooling after 60 s, step damage, silk keeps the block, normal drops ores + 1..3 star shards, occasional bonus). Repeat near a formed Sky Harvester with power (catch message, 10,000 FE, no crater, loot in network, nearby players get Star Logbook milestone/stat). Protected/claimed area or no sky should fizzle with `scc.meteor.burned`. `/scc sky shower` and `/scc sky shower jump`; observe shower streak overlay and 4 meteors per player.
3. Sky Sensor: place, open window; cycle all modes, star, threshold; check comparator output and redstone signal/invert; test NIGHT/DAY/NEW_MOON/SHOWER/METEOR/CONJUNCTION/HARVEST; break/replace keeps settings; no sky dimension stays off.
4. Chrono Dial: craft/place; place a second nearby and read the other-owner message; connect network with Chronon in storage and a controller; set always day/night, fixed hour +/-, weather clear/rain/thunder; verify 60-tick sky turn animation, S03 sync to clients, Chronon count decreases by configured costs, redstone pauses, no network/no chronon/no sky statuses, leader handoff after breaking the active dial. Check weather persists and turns off when mode is normal.
5. Star Logbook: craft book + glowstone dust + gold nugget; right-click opens 300x280 window; milestones stats tabs, scroll wheel, tooltips, progress bar; reaching a milestone shows HUD toast once; relog keeps data; check `/scc` help settings keys in en_US/pt_BR.
6. Stellar Observatory: connect to a network with controller + machines; right-click opens six tabs, window buttons 1h/24h/30d, refresh/close; verify live load/machine list/energy/history from real network; break/relog persists history; `factoryLog=false` stops recording; hologram above block shows load/status/mini bars within ~32 blocks; disconnect cable -> no network state; security TAKE right blocks non-permitted players.
7. Constellation Pedestal: place formation in center; add satellites in ring slots (consumed from stack, placeholder appears); take satellite out (item returned, placeholder gone); shift-click; expand with Expansion I then II (wrong order messages), break/re-place keeps slots and formation; check effect lines, colors, combo/full lines; no duplication after close/relog.
8. Orbit Formation in inventory: right-click toggles on/off (chat message/sound), HUD satellites orbit when enabled; test each role: collector pulls items/XP and inserts into linked network (sneak+right-click a network block), gunner shoots foes (incl. undead/second target), healer heals/cleanses/absorbs, lantern lights dark air and stops monster spawns, shield blocks a skeleton arrow with cooldown, repair mends armor/tool, comet speeds up/steps up, magic ward lowers magic damage; check FE drains from formation then chestplate; logout/respawn clears effects; `/scc orbitvisuals on|off|status` hides/shows animation for all clients.
9. Planetarium: only owner opens; sneak+right-click toggles projection; comparator/redstone style power disables projection; window lists gear/gadgets, charge bars, GearPanel switches, formation toggle, Little Star sit/follow/call; wait for dark and see projection dots/raycast glow and orrery rings; break/re-place owner NBT.
10. Dedicated server smoke: load with no client-only classes referenced from common (ServerSideTest), no missing texture/model errors, no NPE in server tick, `/scc sky`, `/scc orbitvisuals`, `/scc meteor`, config save/load across restart.
