# Stellar Gear (SCC 1.7.3 → 1.7.10 Forge)

Study of the Stellar Gear of Super Cool Calculator **1.7.3** (MIT, XxRonaldxX) and
how the 1.7.10 port maps it. Only 1.7.3 sources and assets were read
(`de/scc/calculator/gear/`, `client/gear/`, `client/guide/Guide.java`,
`x/assets/scc/`, `x/data/scc/recipe/`, `x/data/scc/tags/`, `relatos/relatos.md`).
The guide's `stellar_gear` chapter (tier table, drill/blade/bow/Exo/module pages)
uses the same tables and texts. All numbers below are copied from 1.7.3; where
1.7.10 forces a different mechanism the difference is written down and marked
**MAPPING**; anything not verified in the original is marked **GUESS**.

## 1. Threads (what is in 1.7.3)

Threads in the source: **energy**, **drill**, **blade**, **bow + star arrow**,
**Exo armour**, **simple modules**; then **gadgets**, **flight/Star Wings**,
**Time Stop/gravity boots**, **network links** and **inventory/GUI windows**.
This task builds the first six and studies the rest (section 7). The shield,
Star Anvil, painting brush, little star, constellation pedestal, planetarium,
gravity gauntlet/lasso/bubble/grenade/formation/satellites, mini sun and
gravitational items are studied, not built.

Items of 1.7.3: `stellar_drill`, `stellar_blade`, `stellar_bow`,
`stellar_exo_helmet/chestplate/leggings/boots`, 20 `stellar_module_*`,
`stellar_steel_ingot` and the gadget items. Tiers apply to the drill, blade,
bow and the four Exo pieces; modules are items installed into gear NBT.

## 2. Fixed tables (StellarGear.java)

Tiers 0..5 (`TIER_IDS`): `base` (Netherite Base), `red_dwarf`, `yellow_star`,
`blue_giant`, `neutron_star`, `singularity`. `MAX_TIER = 5`. `FE` is stored on
the item (1.7.3 data component; 1.7.10 NBT `SccGear.energy`); 1 FE = 1 RF.

| Tier | capacity FE | charge/call | drill speed | blade dmg | hull % | FE/hull pt | bow draw ticks | bow dmg | Exo toughness | solar FE/t |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 0 base (lang key `basic`) | 250,000 | 2,000 | 9.0 | 8 | 15 | 250 | 16 | 2.0 | 3.0 | 0 |
| 1 red_dwarf | 500,000 | 4,000 | 10.0 | 10 | 30 | 500 | 15 | 2.2 | 3.5 | 0 |
| 2 yellow_star | 1,000,000 | 8,000 | 11.0 | 13 | 45 | 1,000 | 14 | 2.4 | 4.0 | 20 |
| 3 blue_giant | 2,000,000 | 16,000 | 12.5 | 17 | 60 | 2,000 | 13 | 2.6 | 4.5 | 25 |
| 4 neutron_star | 4,000,000 | 32,000 | 14.0 | 22 | 75 | 4,000 | 12 | 2.8 | 5.0 | 30 |
| 5 singularity | 8,000,000 | 64,000 | 16.0 | 30 | 100 | 8,000 | 11 | 3.1 | 5.5 | 40 |

Other constants: `VEIN_MAX=64` blocks (63 after the origin); `EXO_DEFENSE={3,8,6,3}`
(helmet, chest, legs, boots); `RESONANCE_DAMAGE=1.0` per resonance point;
`EXO_KNOCKBACK=0.1` (not used by the 1.7.10 attribute path, see §6).

Energy (`StellarGear.use/feCost`, `GearEnergy`):
- Creative players pay nothing and `use` returns true.
- `feCost(cost) = (cost + unbreakingLevel) / (unbreakingLevel + 1)` for
  `unbreakingLevel > 0`, otherwise `cost`.
- `use` fails when stored energy < effective cost; otherwise subtracts and
  clamps 0..capacity. `GearEnergy.receiveEnergy` accepts up to
  `min(maxReceive, CHARGE_RATE[tier]*10, room)`; only stacks of count 1;
  `extractEnergy` is 0; `GearEnergy.wirelessPerPass = CHARGE_RATE*5/4`.
- 1.7.10 has no CoFH API on the compile classpath (verified), so `GearEnergy`
  exposes the same methods statically/instance and the items do not implement
  `IEnergyContainerItem`. **MAPPING**.

Charge bar: always shown; 1.7.3 width = `13*energy/capacity` and colour
`tierColor(tier)`. 1.7.10 uses `showDurabilityBar=true` and
`getDurabilityForDisplay = 1 - energy/capacity`; 1.7.10 has no per-item bar
colour hook, so the engine's green→red bar is used. **MAPPING**.

Modes stored in item NBT (`mode`):
`MODE_WIDE=1`, `MODE_DEEP=2`, `MODE_FORTUNE=4`, `MODE_HUGE=8`,
`MODE_BOW_ARC=16`, `MODE_BOW_TARGET_SHIFT=5`, `MODE_BOW_TARGET_MASK=96`,
`TARGET_HOSTILE=0`, `TARGET_PASSIVE=1`, `TARGET_ALL=2`, `TARGET_OFF=3`,
`MODE_WINGS=128`, `MODE_WINGS_ELYTRA=256`, `MODE_WINGS_BOOST_SHIFT=9`,
`MODE_WINGS_BOOST_MASK=1536`, `MODE_OMNI=2048`.

Fixed effects (`GearEffect.java`, enum ordinal = bit in `off`):

| Ordinal | id | kind | tier | toggle | FE/behaviour |
|---:|---|---|---:|---|---|
| 0 | ember | DRILL | 1 | yes | +25 FE autosmelt |
| 1 | hammer | DRILL | 2 | yes | 3×3/5×5/7×7 area, depth 1/3 |
| 2 | sunpower | DRILL | 2 | yes | speed ×2 sunny |
| 3 | wide | DRILL | 3 | no | unlocks size/depth switches |
| 4 | silk_fortune | DRILL | 3 | yes | virtual Silk/Fortune |
| 5 | plasma_cutter | DRILL | 3 | yes | hard-block speed |
| 6 | network | DRILL | 4 | yes | +25 FE network insert |
| 7 | black_hole | DRILL | 5 | yes | vein 64, 150 FE/block |
| 8 | red_harvest | BLADE | 1 | yes | Looting +1, heal 1 HP/kill |
| 9 | sun_flash | BLADE | 2 | yes | 2,000 FE, 8 s, 8 blocks/50° |
| 10 | plasma_arc | BLADE | 3 | yes | 1,000 FE sickle, 12 t cd |
| 11 | gravity | BLADE | 4 | yes | 4,000 FE, radius 6, 120 t cd |
| 12 | time_stop | BLADE | 5 | yes | 20,000 FE + Chronon, 10 blocks/5 s |
| 13 | core_heat | EXO_LEGS | 1 | yes | fire ×0.25, 40 FE |
| 14 | solar_skin | EXO_HELMET | 2 | yes | charges gear, 20..40 FE/t |
| 15 | plasma_shield | EXO_CHEST | 3 | yes | 3 charges, 2,000 FE recharge |
| 16 | gravity_boots | EXO_BOOTS | 4 | yes | wall travel, 100 FE fall |
| 17 | event_horizon | EXO_CHEST | 5 | yes | swallow 5-block projectile, 500 FE |
| 18 | flight | EXO_CHEST | 5 | yes | full Singularity set, 50 FE/t |
| 19 | star_mirror | SHIELD | 0 | yes | reflect projectiles, 250 FE |
| 20 | ember_rim | SHIELD | 1 | yes | attacker burns 3 s, 100 FE |
| 21 | homing_mirror | SHIELD | 2 | yes | guide beam 48 blocks |
| 22 | plasma_push | SHIELD | 3 | yes | push 200 FE |
| 23 | dense_mirror | SHIELD | 4 | yes | reflected arrows ×2 |
| 24 | nova_flash | SHIELD | 5 | yes | 6-block slow, 1,000 FE |
| 25 | ember_shot | BOW | 1 | yes | +25 FE, fire, Looting +1 |
| 26 | solar_volley | BOW | 2 | yes | +150 FE, 3 arrows ±8°, side ×0.6 |
| 27 | plasma_bolt | BOW | 3 | yes | +500 FE, speed 4.5, pierce 3 |
| 28 | gravity_arrow | BOW | 4 | yes | +2,000 FE, radius 5, 6 s cd |
| 29 | seeking_star | BOW | 5 | yes | +200 FE, 48 blocks, 75° cone |
| 30 | night_vision | EXO_HELMET | 1 | yes | 1 FE/t, 20 FE check per second |

Tooltip order: `GearEffect.of(kind)` sorts only by tier (stable enum order for
equal tier), then lines: tier, energy, empty warning, effect list (◆ on / ◇
off / · locked + `(tier)`), hull for Exo, resonance for blade, module summary,
plasma shield, wings, set bonus, hammer area, drops mode, omni, design, Shift
hint and the use line. Effect tooltips only show descriptions while Shift is
held (`SHIFT` supplier; client sets it from LWJGL Shift). 1.7.3 uses
`StatCollector`/Component keys; 1.7.10 uses `StatCollector` and the same keys.

## 3. Drill (StellarDrillItem.java, GearEvents.java)

- 1.7.3 tier is netherite (harvest level 4) with pickaxe/axe/shovel mineable
  tags. 1.7.10: `ItemTool` with Forge tool classes `pickaxe`, `axe`, `shovel`
  and `getHarvestLevel=4`; Omni (`MODE_OMNI`) returns a very high level and
  harvests any tool class. **MAPPING**: `Item.canHarvestBlock` and
  `GearMining.canHarvest` implement the 3 tool classes/level 4; bedrock,
  barriers and blocks with negative hardness are never broken even with Omni.
- Speed: `DRILL_SPEED[tier]` when the block is effective/drop-correct; ×0.2
  when energy is 0; normal tool speed otherwise. Efficiency module adds
  `level*level + 1` (added before multipliers); Sunpower ×2 in daylight, no
  rain and eye can see sky; Plasma Cutter multiplies by
  `min(40, hardness/1.5)` when hardness > 1.5. **MAPPING**: 1.7.10 uses
  `getDigSpeed` + `PlayerEvent.BreakSpeed`; airborne mining is ×5 with a full
  Singularity set.
- Durability: never damaged (`onBlockDestroyed` returns true without
  `attemptDamageItem`; `setMaxDamage(0)`).
- Block cost: `FE_BLOCK=100`, or `FE_VEIN=150` inside vein mode, plus
  `10 * Efficiency module level`; if `use` fails, energy is set to 0.
- Area mining (Hammer): shift disables it; requires active Hammer, energy > 0
  and a correct tool for the origin. `areaSize`: 7 when tier 5 and `MODE_HUGE`,
  else 5 when tier ≥3 and `MODE_WIDE`, else 3. Depth 3 with active `MODE_DEEP`
  (tier ≥3), else 1. Face/order (GearEvents.area, preserved exactly):
  - repeat `layer=0..depth-1`; base = origin − oppositeFace * layer;
  - loops `i=-r..r`, `j=start..end`; horizontal face (`size>1`, not UP/DOWN)
    uses `start=-1`, `end=size-2`, otherwise `start=-r`, `end=r`;
  - coordinates: Y axis `(baseX+i, baseY, baseZ+j)`, X axis
    `(baseX, baseY+j, baseZ+i)`, Z axis `(baseX+i, baseY+j, baseZ)`;
  - origin skipped; loaded chunk required; not air/liquid/tile entity;
    hardness ≥0; drop-correct with the drill; candidate hardness
    (clamped to 50 if <0 before Plasma Cutter, then `min(h,1.5)` with cutter)
    must be ≤ base hardness (same clamp) + 1.5.
  - Every candidate is re-checked against the **currently held item** before
    breaking: must still be a drill, and (unless creative) energy ≥ 100/150 for
    the base cost. Protected/refused blocks are skipped and the rest continue;
    blocks whose owner throws are skipped without crashing the server.
- Vein mining (Black Hole, tier 5): only if origin is an ore/log (`BlockOre`,
  `BlockLog` or name contains ore/log in 1.7.10); same block as origin; BFS
  queue, offsets dx,dy,dz=-1..1 in x-y-z order, visited set, Manhattan distance
  ≤24, loaded, allowed, drop-correct, `VEIN_MAX-1 = 63` additional blocks;
  drops gather at origin in 1.7.3 (1.7.10 has no drop-entity move hook; drops
  remain at each block; documented difference).
- Drops: Ember autosmelt converts each smeltable drop via `FurnaceRecipes`
  (result count × input count capped to max stack), adds its smelting XP as an
  XP orb, and costs 25 FE once if anything smelted. Virtual Silk/Fortune when
  active and energy >0: Silk mode drops the block itself (when silk-harvestable)
  or normal drops with fortune 0; Fortune mode drops with
  `max(3, Fortune module level, real fortune)` and ignores real Silk Touch
  (`GearModules.moduleFortune` returns 0 in Silk mode). The original
  `scc:stellar_autosmelt` tag covers `#c:ores`, `#c:raw_materials`, `#c:sands`
  and `minecraft:sand`; the 1.7.10 port maps this to ore blocks (`BlockOre`)
  and `Blocks.sand` (1.7.10 has no raw-material items; modded `#c` tags are
  not available). Trash Filter removes the exact `scc:stellar_trash` tag:
  cobblestone, dirt, netherrack, gravel, and granite/diorite/andesite (stone
  metadata 1/3/5; cobbled deepslate and tuff do not exist in 1.7.10).
- Tooltip/creative: 12 stacks per tiered item (empty+full for tiers 0..5);
  modules one stack each; creative tab title `itemGroup.scc_unofficial_gear`.

## 4. Blade (StellarBladeItem.java, BladeAbilities.java)

- Damage: item attribute modifier adds `BLADE_DAMAGE[tier] + resonance*1.0`
  (1.7.3 attribute modifier replaces default sword modifier; player base 1.0
  gives 9..31). 1.7.10: `getAttributeModifiers(ItemStack)` with
  `SharedMonsterAttributes.attackDamage` modifier; `resonance` NBT is
  supported (`get/setResonance`) but the 1.7.3 Star Anvil resonance UI is not
  built.
- Hit costs 100 FE if energy >0; with 0 FE damage is halved
  (`LivingHurtEvent`). No durability; Red Harvest kills heal 1.0 HP (half a
  heart), Looting +1 (exposed as `GearModules.looting`; 1.7.10 has no
  `getEnchantmentLevel` hook, runtime loot bonus is limited — see §8).
- Attack reach: 1.7.3 has no reach attribute (1.21 default entity range 3.0).
  1.7.10's server attack packet allows farther hits, so the port cancels
  `AttackEntityEvent` for a blade when distance > 3.0 + half target width.
  **MAPPING**.
- Sun Flash: right-click with active effect, not sneaking; 2,000 FE, 8 s
  cooldown (40 ticks in creative); 8 block radius, 50° cone, line of sight;
  foes get Blindness 60 t + Slowness II 60 t (bosses Slowness I 20 t); mobs
  lose target/navigation. 1.7.10 uses `Potion.blindness`/`moveSlowdown`,
  `EntityLiving.setAttackTarget(null)` and `getNavigator().clearPathEntity()`.
- 1.7.10 has no attack cooldown meter; the 1.7.3 0.9 attack-strength gate for
  plasma arc/gravity is not present. Plasma Arc (1000 FE, 12 t), Gravity Strike
  (4000 FE, 120 t) and Time Stop (20,000 FE + Chronon, 1200 t) are studied only.
- Reach/right-click/time-stop mappings are marked **MAPPING**; the 1.7.10
  server reach check is an approximation of 1.21's 3.0 range.

## 5. Bow and Star Arrow (StellarBowItem, BowAbilities, StarArrowEntity)

- With energy >0 and at least 100 FE (including Unbreaking discount) the bow
  uses plasma draw ticks `drawTicks = max(5, BOW_DRAW[tier] - 3*QuickDrawLevel)`
  and needs no arrows; without that it falls back to vanilla `ItemBow`
  behaviour. Power formula: `c = chargeTicks/drawTicks`,
  `power = clamp((c*c + 2c)/3, 0, 1)`; full draw ≥1.0; below 0.1 no shot.
- Firing costs 100 FE first; then each active switch, in this order, if energy
  allows (each `StellarGear.use`):
  - Ember Shot: 25 FE; arrow sets fire to hit target for 100 ticks. 1.7.10
    `setFire(5)` (5 seconds = 100 ticks); vanilla Flame adds the same.
  - Plasma Bolt: only full draw, 500 FE; mode bit 1, speed 4.5, no gravity,
    inaccuracy 0, pierces up to 3 entities (target filter), vanishes when 3
    hit or on block.
  - Gravity Arrow: only full draw, 2,000 FE, 120 t cooldown (40 t creative);
    mode bit 2; first impact calls gravity pulse radius 5 (pull with
    `min(1.1, 0.35+dist*0.15)`, downward `-0.2` on ground / `-1.5` in air,
    Slowness II 30 t, bosses Slowness I 20 t).
  - Solar Volley: only full draw, 150 FE; two extra arrows at yaw ±8°, speed
    `power*3`, damage ×0.6, each with Power module cost/power.
  - Seeking Star: only full draw, 200 FE, only when target switch != 3; mode
    bit 4; 48-block lock, 75° cone, turn 0.6 (1.0 within 6 blocks), speed at
    least 1.8, target modes: 0 hostile, 1 passive, 2 all, 3 off; target types
    never players/pets (approximation in `BowAbilities.isTarget`).
- Base arrow damage = `BOW_DAMAGE[tier] * damageScale`; Power module level
  costs `20*level` FE per arrow and multiplies ×`(1+0.2*level)`. 1.7.3 sets
  critical on full draw; vanilla arrow damage is `ceil(speed*damage)` plus
  random crit bonus, 1.7.10 applies `ceil(speed*getDamage())` plus crit roll.
- Mode bit 16 (`MODE_BOW_ARC`): original default `bowStraight()` is true when
  bit 16 is clear, so plasma arrows normally fly straight; toggling bit 16
  restores gravity. Port stores `straight`/`targets` in the entity and NBT.
- StarArrowEntity 1.7.10: extends `EntityArrow` but replaces `onUpdate` with
  its own physics (base `Entity.onEntityUpdate`, block/entity ray tests,
  `canHitEntity` target filter, bolt pierce set, seek steering, ember/fire,
  gravity pulse, 30/200 tick life, vanish on impact, no pickup, trail
  particles). Tier/mode/ember are in data watcher ids 17/18/19; renderer
  `StarArrowRenderer extends RenderArrow` binds
  `scc_unofficial:textures/entity/star_arrow_<tierId>.png`.
  **MAPPING**: 1.7.10 has no `AbstractArrow` hooks, so collision/damage are
  ported explicitly; EnderDragon hit boxes/ownable pets are approximated.
- Tooltip/creative same pattern as the other tiered items.

## 6. Exo Armour (StellarExoItem, ExoEvents, GearProtection)

- Four pieces (helmet/chest/legs/boots) are `ItemArmor` with
  `ArmorMaterial.DIAMOND` in 1.7.10, which gives the **1.7.3 defence values**
  `{3,8,6,3}` for display; no durability (`setMaxDamage(0)`, `damageArmor`
  no-op). `ISpecialArmor` supplies the real protection:
  `ratio = clamp(defense - damage/(2+toughness/4), defense*0.2, 20)/25`
  using the **total worn Exo defence and toughness**; each Exo piece returns
  the same ratio and Forge's `ArmorProperties.ApplyArmor` normalises the sum
  to that ratio (max 0.8). Unblockable damage gives ratio 0. `getArmorDisplay`
  returns the piece's defence. **MAPPING/GUESS**: 1.21's toughness formula is
  approximated with 1.7.10's `ISpecialArmor`; mixing vanilla and Exo armour
  shares Forge's priority-0 normalisation, which is not identical to 1.21.
- Star Hull (in `LivingHurtEvent`, before vanilla armour): skipped for
  unblockable/void/creative-only damage and non-positive amounts. Per worn
  Exo piece with energy >0:
  `share = amount * HULL[tier] / 100 / 4`, raw cost
  `max(1, ceil(share * FE_HULL[tier]))`; if `StellarGear.use` (Unbreaking
  discounted, creative free) succeeds, add `share` to absorbed. Total absorbed
  is clamped to `[0, amount]`; remaining `amount-absorbed`; if remaining ≤
  0.001 the event is cancelled (full Singularity 4×25% = whole hit; anything
  over/negative is clamped so it can never heal or go negative). Four
  Singularity pieces absorb the whole hit; lower tiers absorb proportionally.
  The pure math is `GearProtection.planHull(...)`.
- After hull: Core Heat (legs tier ≥1, active, energy >0) on fire damage
  multiplies remaining damage ×0.25 and calls `use(40 FE)`. 1.7.10 has no
  freezing/powder-snow freeze ticks; freezing immunity is not applicable.
- Plasma Shield (chest tier ≥3, active): 3 charges. When a shieldable hit has
  amount >0, `hurtResistantTime <=10`, player not invulnerable:
  `GearProtection.shieldable` = not outOfWorld, not creative-kill, not
  unblockable, and (`isExplosion` or direct/causing entity exists); consume one
  charge, reset recharge timer, set `hurtResistantTime=20`, cancel event,
  flash particles/sound. Recharge: one counter per player; while chest active
  with <3 charges, every tick increments; at 400 tries `use(2,000 FE)`; on
  success +1 charge and timer resets. **MAPPING**: 1.7.10 `DamageSource` has
  no `BYPASSES_INVULNERABILITY` tag, so void/`canHarmInCreative` and
  `isUnblockable` are checked explicitly (matches the port rule).
- Night Vision (helmet tier ≥1, active): every player tick checks
  `hasEnergy(20)` and uses 20 FE, applies `Potion.nightVision` 400 t ambient
  when absent or ≤400 t remaining (1 FE/t = 20 FE per second check in 1.7.3;
  the port performs the check every server tick; **MAPPING**).
- Solar Skin (helmet tier ≥2, active): every tick in `GearEvents.sunny`
  (day, not raining, can see sky) computes `SOLAR_RATE[tier]*20`, splits it
  evenly among worn Exo and held gear with room until full/budget empty.
- Gravity Boots: fall >3.0 blocks with boots active and energy ≥100 uses 100 FE
  and cancels `LivingFallEvent`; full wall/ceiling rotation/walk is studied
  only (§7). Jump module falls reduce distance by `2*level`.
- Set bonus text only; full Singularity flight is studied only (§7).

## 7. Study-only parts (not built in this task)

Original files studied, values recorded, no port implementation:

- **Flight/Star Wings** (`ExoEvents.flight/wingsBoost`, mode bits 128/256/512..):
  only full Singularity set with active Flight; creative-style `mayfly/flying`
  costs 50 FE/t and checks `FE_FLIGHT`; Elytra mode requires wings item, glide
  10 FE/t, boost levels 0..3 cost `FE_WINGS_BOOST {0,60,120,200}` FE/t with
  speeds `{0,0.9,1.3,1.7}` and pull `{0,0.05,0.07,0.09}`; falling when out
  of flight gets slow fall 200 t in 1.21. 1.7.10 has no `mayfly`/fall-flying
  API; documented for a later flight task.
- **Time Stop** (`TimeStop`, `BladeAbilities.timeStop`): active tier 5;
  hold right-click 1 s (20 ticks) and release; 10 block radius, 20,000 FE,
  1 Chronon from inventory or bound network, 100 t freeze, 1,200 t cooldown;
  bosses get Slowness IV 60 t; message `scc.gear.msg.timestop`.
- **Gravity Boots full set** (`GravityBoots`, `GravityFrame`): rotate gravity
  frame to walls/ceilings, `FE_CLING=2` per tick, `FE_FALL=100`, reach and
  jump tuning constants in `GravityBoots`/`GravityFrame`; requires mixins or
  client camera rotation and is out of this task.
- **Gadgets** (`StarGadgets`, `GadgetEvents`, `ShieldEvents`,
  `PlasmaSickleEntity`, `StarBoltEntity`, `LittleStarItem`, etc.): giant list
  of values in `StarGadgets` (GAUNTLET reach 6.0, lift 500/hold 5/pull 1000 FE,
  lasso 1000 FE / hostile 5000 FE, grenade radius 5/60 ticks/10 cd, orbit
  4..6 slots, shield reflect 250 FE, ember rim 100 FE, plasma push 200 FE,
  nova flash 6 blocks/1000 FE/100 cd, mini sun buffer 250000, star light 13,
  etc.). Studied only; no gadgets are registered.
- **Network link** (`GearLink`, `GearEvents` network branch): drill drops into
  SCC storage for +25 FE/block; requires the network/security API and is not
  built in this task.
- **Windows** (`GearScreens`, `StarAnvilMenu`, `GearPanel`, `ModuleScreen`,
  `PlanetariumMenu`, `PocketMenu`, `GearActionPayload`/`GearSwingPayload`):
  tool wheel/quick menu and module/anvil/planetarium screens; no module
  window is built. **MAPPING**: modules install with sneak + right-click of a
  module item into the first compatible gear in the inventory and remove with
  right-click (returning the module to the stack); install/toggle/level API
  exists in `GearModules` and tooltips show slots/load/upkeep.
- **Shield item and Star Anvil/painting/omni upgrade**: `StarShieldItem`,
  `ShieldEvents` reflect/dense/homing/ember rim/push/nova; `StarAnvilBlock`
  upgrades tiers with Star Cores, resonance with Chronon, wings with Elytra,
  Omni with upgrade item; paint brush/design system. `GearDesign` stores the
  27 designs and colours; item icons and Exo layers have design textures, and
  the tooltip shows the design name; no brush item or anvil is built.
  Note: original `GearDesign.COLORS` puts `signal_red` and `black_white`
  twice; the later values win (12855850 and 2763310) and are the ones kept.

## 8. Modules (StellarModule, GearModules, ModuleInfo, ModuleEvents)

`StellarModule` table (`id`, max, load, forgeTier, kinds; `max=-1` means
vanilla/1.7.3 Apothic maximum, port uses vanilla cap 3):

| id | max | load | forgeTier | fits |
|---|---:|---:|---:|---|
| clarity | 1 | 2 | 2 | helmet |
| detox | 1 | 2 | 1 | helmet |
| water_breathing | 1 | 1 | 1 | helmet |
| star_sight | 3 | 2 | 3 | helmet |
| vitality | 5 | 3 | 1 | chest |
| regeneration | 4 | 3 | 2 | chest |
| speed | 4 | 2 | 1 | legs |
| jump | 3 | 2 | 1 | legs |
| step_assist | 1 | 1 | 1 | boots |
| water_walk | 1 | 1 | 2 | boots |
| sharpness | 5 | 2 | 1 | blade |
| armor_breaker | 3 | 2 | 3 | blade |
| critical | 3 | 2 | 2 | blade |
| looting | 3* | 2 | 2 | blade, bow |
| fortune | 3* | 2 | 3 | drill |
| efficiency | 5 | 1 | 1 | drill |
| trash_filter | 1 | 1 | 1 | drill |
| light | 1 | 1 | 1 | drill |
| power | 5 | 2 | 1 | bow |
| quick_draw | 3 | 2 | 2 | bow |

`*= -1 in original (Apothic max); 1.7.10 has no Apothic, cap 3.`
`cap(tier) = max(1, min(max, (max*(clamp(tier,0,5)+1)+5)/6))`. Roman numerals
0..X. `BUDGET={4,8,12,16,20,26}`, slots = tier+1. Chosen level =
`min(level, count, cap)`; load sums `chosen*load` for active entries;
`install` adds one count (turn on if budget allows); `remove` decrements
count and level; `toggle` sets level max(1,chosen) clamped to budget;
`setLevel` clamps 1..min(count,cap) and checks budget; `reachable` reports
available levels. `level` returns 0 when energy is 0 or off/not fitting.
Upkeep (`ModuleInfo`): Vitality 20*level, Speed 10*level, Star Sight 20*level,
Step Assist 5 (once), Regeneration 60*min(4,level) (when healing), all per
second check; costs per action listed in the cost table (`FE_CLARITY=100`,
`FE_DETOX=150`, `FE_BREATH=40`, `FE_STAR_SIGHT=20`, `FE_VITALITY=20`,
`FE_REGEN=60`, `FE_SPEED=10`, `FE_JUMP=20`, `FE_STEP=5`, `FE_WATER_WALK=2`,
`FE_SHARP=25`, `FE_ARMOR_BREAK=50`, `FE_CRIT=50`, `FE_EFFICIENCY=10`,
`FE_LIGHT=200`, `FE_POWER=20`).

Module effect text (`ModuleInfo.effect`): Vitality `+lev*4/2` hearts (4 HP per
level), Speed `+15%` per level, Jump height computed by the 0.42+0.1*lev
projectile loop, Star Sight ranges `{0,8,16,24}`, Sharpness `+2.5*lev`,
Armor Breaker `min(100%,25%*lev)`, Critical `min(100%,15%*lev)` chance,
Efficiency `Efficiency roman(level) (+(level²+1)/DRILL_SPEED[tier]*100%)`,
Power `+20%*lev` arrow damage, Quick Draw `max(5,BOW_DRAW-3*lev)/20s
(instead of BOW_DRAW/20s)`, Looting/Fortune roman(level). **MAPPING**:
1.7.10 vanilla caps Looting/Fortune at III and has no dynamic enchantment
query, so tooltip/table uses III; virtual Fortune mode and Efficiency/Sharpness/
Power/QuickDraw/Critical/ArmorBreaker runtime exist in `ModuleEvents`/
`GearEvents` (Armor Breaker multiplies the post-armor damage ratio as an
approximation; Critical rolls 15% per level when not already a vanilla crit and
multiplies ×1.5; no faked Looting/Fortune runtime hook beyond moduleFortune and
table). Upkeep modules: Vitality (max health attribute UUID), Speed (movement
speed modifier operation 1), Jump (jump event adds 0.1*level and safe fall
reduces distance by 2*level), Water Breathing (air reset underwater),
Regeneration (ambient Regen I..IV 60 t), Clarity removes Blindness, Detox
removes Poison/Wither/Weakness, Step Assist/Water Walk/Star Sight runtime is
limited (1.7.10 lacks step height/glow/attribute hooks; Star Sight upkeep still
paid; see §8 list). No module window: install/remove via module item as above.
Missing/limited runtime is explicitly listed in §10 so the reviewer can treat
it as a port limitation, not a completed gadget.

## 9. Recipes (assets/scc_unofficial/gear-recipes.json)

Original 1.7.3 recipes (none registered in 1.7.10; data file keeps every
ingredient, energy, tier and reason):

- Shapeless crafting: drill = netherite pickaxe + axe + shovel + 2 Stellar Steel;
  blade = netherite sword + 2 Stellar Steel; bow = bow + netherite ingot + 2
  Stellar Steel; each Exo piece = matching netherite armour + 2 Stellar Steel.
- Star Forge (`scc:star_forging`): Stellar Steel = netherite ingot + 4 Red
  Dwarf Ember, 120,000 FE, red_dwarf tier.
- 20 modules, all `scc:star_forging`, input + 2 matter:
  armor_breaker netherite_scrap + 2 blue_plasma, 400k blue_giant;
  clarity golden_carrot + 2 sun_core, 120k yellow_star;
  critical blaze_powder + 2 sun_core, 120k yellow_star;
  detox honey_bottle + 2 red_dwarf_ember, 40k red_dwarf;
  efficiency redstone + 2 red_dwarf_ember, 40k red_dwarf;
  fortune lapis_block + 2 blue_plasma, 400k blue_giant;
  jump rabbit_foot + 2 red_dwarf_ember, 40k red_dwarf;
  light glowstone_dust + 2 red_dwarf_ember, 40k red_dwarf;
  looting emerald + 2 sun_core, 120k yellow_star;
  power arrow + 2 red_dwarf_ember, 40k red_dwarf;
  quick_draw string + 2 sun_core, 120k yellow_star;
  regeneration ghast_tear + 2 sun_core, 120k yellow_star;
  sharpness quartz + 2 red_dwarf_ember, 40k red_dwarf;
  speed sugar + 2 red_dwarf_ember, 40k red_dwarf;
  star_sight spyglass + 2 blue_plasma, 400k blue_giant;
  step_assist scaffolding + 2 red_dwarf_ember, 40k red_dwarf;
  trash_filter hopper + 2 red_dwarf_ember, 40k red_dwarf;
  vitality golden_apple + 2 red_dwarf_ember, 40k red_dwarf;
  water_breathing nautilus_shell + 2 red_dwarf_ember, 40k red_dwarf;
  water_walk lily_pad + 2 sun_core, 120k yellow_star.
- Reason for no 1.7.10 registration: netherite items/ingots/scrap do not exist
  in 1.7.10; Star Forge and stellar matter (`red_dwarf_ember`, `sun_core`,
  `blue_plasma`) are not in this port task; several inputs (honey bottle,
  spyglass, scaffolding) are also newer than 1.7.10. Original recipe files are
  kept as data instead of inventing substitutes.

## 10. Bug reports and port limitations

Scanned `relatos/relatos.md` (Portuguese/English) for gear mentions:
- **#151 [closed] 2026-10-13 Star Wings**: request for Elytra-style flight and
  automatic boost for the Singularity chestplate; implemented in 1.7.3 as
  `MODE_WINGS`/`MODE_WINGS_ELYTRA`/boost modes (study only here, §7).
- **#291 [closed] 2026-11-03 Processing Calculator cannot craft Starlight
  module in Star Forge** (1.6.0): 1.7.3 has `stellar_module_light` with
  `glowstone_dust + 2 red_dwarf_ember, 40k, red_dwarf`; recipe is documented,
  no Star Forge in this task.
- No open 1.7.10 gear bug report exists in the extracted list.

1.7.10 port limitations / not done (to be honest in the final report):
- No Star Forge, Star Anvil, Planetarium, shield item, paint brush, gadgets or
  modules windows; no crafting recipes registered (data only).
- Flight/Star Wings, full Gravity Boots rotation, Time Stop, Event Horizon,
  plasma sickle/gravity strike, network link, dark/blank gadget items are
  study-only.
- Module runtime gaps: Step Assist/Water Walk/Star Sight glow have no 1.7.10
  equivalent (upkeep still defined/paid where applicable); Light module
  needs a light block (no invisible light in 1.7.10); Looting/Fortune runtime
  beyond display/`moduleFortune` is limited by 1.7.10's enchantment hooks.
- StarArrowEntity EnderDragon parts, pet/ownable filters and exact 1.21
  projectile collision are approximated; Star Bolt is not a separate entity
  (bolt mode is `StarArrowEntity` mode bit 1, matching the arrow table).
- Tooltip use lines retain the original texts for actions not present in this
  port; language keys are loaded from `assets/scc_unofficial/gear_lang/*.lang`
  through `LanguageRegistry` because the standard lang files are reserved by
  another task. **MAPPING**.
- No in-game run was made in this task (the task rules forbid starting the
  game/server); verification is by unit tests and static checks.

## 11. 1.7.10 implementation map

- `Gear.init()` (called from free `CommonProxy.preInit`, `ClientProxy` calls
  `super.preInit`): registers items, entity, event handlers, languages and
  `GearClient` renderer. `SccPort.java` and reserved lang files were not
  touched; `CommonProxy`/`ClientProxy` were free.
- `GearEnergy` (soft RF), `GearEffect`, `StellarGear` (values/NBT/tooltip),
  `GearDesign`, `GearModules`/`StellarModule`/`ModuleInfo` (module tables and
  NBT), `GearProtection` (pure Exo ratio + hull plan + shieldable), and
  `GearMining` (pure area/vein + break order + face raycast) hold testable
  logic. `Stellar*Item`, `GearCreativeTab`, `Gear`, `GearEvents`, `ExoEvents`,
  `ModuleEvents`, `BowAbilities`, `StarArrowEntity`, `GearLang`, client
  `GearClient`/`StarArrowRenderer` wire them to 1.7.10.
- Test classes in `versions/1.7.10/src/test/java/io/github/miguelsilvaporto/sccport/gear/`:
  `StellarGearTableTest` (reads `src/test/resources/stellar-gear-table.tsv`,
  every scalar, tier, effect and module row), `GearEnergyTest` (bounds, per-call
  charge, Unbreaking, 10,000 uses at zero energy, module level at zero),
  `GearMiningTest` (area order/faces/sizes/filter/plasma, vein cap/Manhattan/
  filters, break order, held-item stop, protected and foreign-throwing
  blocks, face raycast), `GearProtectionTest` (armour ratio bounds, hull
  single/partial/unpowered/Unbreaking/creative/NaN/negative, never heals,
  shieldable sources, core heat), `GearModulesTest` (caps/budget/slots/load/
  install/remove/toggle/level/designs), `GearItemsTest` (names, tool classes,
  damage attribute, bow draw/power, Exo textures/defense, creative stacks,
  mode switches), `GearLanguageAndTextureTest` (both language files and every
  key, every texture and PNG dimensions), `GearRecipesTest` (all 28 recipes
  with reasons and module energy/tier). The break-code checks were run for
  the table, energy, mining, armour, language/texture, module, item and recipe
  tests by deliberately breaking each rule, seeing the matching test fail and
  restoring it.
- Assets: 80 item textures, 60 design textures, 24 Exo armour layers and 6 star
  arrow textures copied from 1.7.3 `x/assets/scc/textures` into
  `assets/scc_unofficial/textures/{items,items/design,models/armor,entity}`;
  `gear_lang/en_US.lang` and `pt_BR.lang` contain all gear/module/design keys
  and English/Portuguese item names; license list updated in
  `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`.
