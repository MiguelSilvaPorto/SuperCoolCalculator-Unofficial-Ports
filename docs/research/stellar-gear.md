# Stellar Gear (SCC 1.7.3 → 1.7.10 Forge)

Study of the Stellar Gear of Super Cool Calculator **1.7.3** (MIT, XxRonaldxX) and
how the 1.7.10 port maps it. Only 1.7.3 sources and assets were read
(`de/scc/calculator/gear/`, `client/gear/`, `client/guide/Guide.java`,
`x/assets/scc/`, `x/data/scc/recipe/`, `x/data/scc/tags/`, `relatos/relatos.md`).
The guide's `stellar_gear` chapter (tier table, drill/blade/bow/Exo/module pages)
uses the same tables and texts. All numbers below are copied from 1.7.3; where
1.7.10 forces a different mechanism the difference is written down and marked
**MAPPING**; anything not verified in the original is marked **GUESS**.

The first implementation round built the tier tables, drill, blade base, bow and
star arrow, Exo armour, modules, creative tab, language and textures. The second
round finished the reviewer findings: Blade Time Stop/held Sun Flash/Plasma
Arc/Gravity, Exo flight guard and Event Horizon, the settings window with
server-checked actions, drill network drops and linking, the Light module, the
Water Walk module, the Star Shield item and its six effects, and wireless
charging from a linked network. Section 12 compares every original `gear`
package file again and records what is still different and why.

## 1. Threads (what is in 1.7.3)

Threads in the source: **energy**, **drill**, **blade**, **bow + star arrow**,
**Exo armour**, **simple modules**; then **gadgets**, **flight/Star Wings**,
**Time Stop/gravity boots**, **network links** and **inventory/GUI windows**.
The port now implements the first six threads, the settings window and gear
linking for drill/blade/gear, the Light and Water Walk modules, the Star Shield
item/effects and wireless charging. Gadgets, Star Wings/Elytra flight, full
gravity boots rotation, the Star Anvil, painting brush, little star,
constellation pedestal, planetarium, gravity gauntlet/lasso/bubble/grenade/
formation/satellites, mini sun and the remaining gravitational items are still
studied, not built (section 7 and section 12).

Items of 1.7.3: `stellar_drill`, `stellar_blade`, `stellar_bow`,
`stellar_exo_helmet/chestplate/leggings/boots`, 20 `stellar_module_*`,
`stellar_steel_ingot`, `star_shield` and the gadget items. Tiers apply to the
drill, blade, bow and the four Exo pieces; modules are items installed into gear
NBT.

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
  `IEnergyContainerItem`; there is no Forge Energy capability either.
  **MAPPING**.
- Wireless charging (finding 7): original used `GearEnergy.wirelessPerPass` from a
  linked wireless terminal/restock path. 1.7.10 has no wireless terminal, so
  `GearWirelessEvents` uses any linked gear in the player's inventory as the
  access point, every 5 player ticks, and charges armour plus inventory gear in
  batches of 6 candidates (`GearWirelessCharging.PASS_EVERY=5`,
  `ITEMS_PER_PASS=6`). Per item it charges at most
  `min(wirelessPerPass(stack), capacity-energy)`. Energy is drawn from
  `GearNetworkEnergy`: first `ControllerEnergy.spareEnergy` (10% reserve) of
  controller sites in `NetworkView`, then explicit `ControllerHooks.batteries`
  through `BatteryPool`; a shortfall is returned (`giveBack`) and no energy is
  created when the draw is zero. **MAPPING**; no antenna/security layer.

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

Settings window (findings 3): `GearScreens.OPEN_TOOL` is installed by
`GearClient.init` and opens `StellarGearScreen`; `GearPanel.layout` adds
`SccButton`s with role `act_<action>`, covering effect toggles 0..31, size 40,
depth 41, drops 42, unlink 43, bow flight 44, bow targets 45, wings mode 46
and wings boost 47. Sneak + right-click on every Stellar tool and Exo piece
opens the window (main-hand slot 0; 1.7.10 has no off-hand so slot 1 is
invalid). The client applies the action locally for immediate feedback and
sends `GearActionMessage(where, action)`; the server re-checks `GearScreens`
slot validity and that the stack is gear before calling `StellarGear.apply`.
Wings mode/boost actions exist for parity and persist NBT, but the wings
flight itself is not implemented (section 7). `GearActionMessage` and
`GearSwingMessage` replace 1.7.3 `GearActionPayload`/`GearSwingPayload`.

## 3. Drill (StellarDrillItem.java, GearEvents.java)

- 1.7.3 tier is netherite (harvest level 4) with pickaxe/axe/shovel mineable
  tags. 1.7.10: `ItemTool` with Forge tool classes `pickaxe`, `axe`, `shovel`
  and `getHarvestLevel=4`; Omni (`MODE_OMNI`) returns a very high level and
  harvests any tool class. **MAPPING**: `Item.canHarvestBlock`,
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
- Network drops (finding 4): with active Network, energy ≥25 and the drill
  linked to a terminal/controller (`GearLink`), `GearEvents.onHarvestDrops`
  copies the drops into `GearNetworkDrops.insertInto`, inserts as many as fit
  into the linked `NetworkView` item store, pays 25 FE only for a non-zero
  inserted amount, and keeps any remainder in the world/player drop list.
  `GearLink.tryLink` binds the clicked terminal/controller while sneaking is
  false on right-click (drill and blade); the link is `SccGear.link`
  `{dim,x,y,z}`, same dimension, 32-block range; no antenna/security layer.
  **MAPPING**.
- Starlight module (`LIGHT`): every 10 ticks on the server, a held drill with
  the module on/energy and a dark spot (block light <7) found by
  `GearLight.find` in the player's feet column places `Gear.STARLIGHT`
  (`BlockStarlight`, light 13, non-colliding, invisible, replaceable, no
  drops, hardness -1) for 200 FE. 1.7.10 has no invisible light block, so the
  custom block is the mapping. **MAPPING**.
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
- Sun Flash: instant on right-click with active effect, not sneaking (or
  released before 20 ticks while holding Time Stop and Sun Flash both active
  in the original): 2,000 FE, 8 s cooldown (40 ticks in creative); 8 block
  radius, 50° cone, line of sight; foes get Blindness 60 t + Slowness II 60 t
  (bosses Slowness I 20 t); mobs lose target/navigation. 1.7.10 uses
  `Potion.blindness`/`moveSlowdown`, `EntityLiving.setAttackTarget(null)` and
  `getNavigator().clearPathEntity()`. `BladeAbilities.flash` and its pure
  ready/charge helpers are unit-tested.
- Hold-to-charge Time Stop (finding 1): holding right-click starts item use
  only when Time Stop is active; `onUsingTick` plays the chime on the client at
  exactly 20 held ticks (`BladeAbilities.chargeChime(held)`, mapped to
  `random.orb` 1.0/0.6); releasing at ≥20 held ticks calls
  `BladeAbilities.timeStop`, releasing earlier calls Sun Flash if active.
  `BladeAbilities.releaseAction(held)` encodes the 20-tick threshold and is
  unit-tested. Time Stop costs 20,000 FE and uses one Chronon from the
  inventory or linked network when an item with registry name `scc:chronon` or
  `scc_unofficial:chronon` exists; this port registers no Chronon item, so
  without one it works with 20,000 FE only. **MAPPING**. It freezes non-player
  living entities within 10 blocks for 100 ticks (1.7.3 5 s), gives bosses
  Slowness IV 60 t, sets 1,200 t cooldown (40 t creative) and sends
  `scc.gear.msg.timestop`. `TimeStop` stores entity expiry in a WeakHashMap,
  cancels `LivingUpdateEvent` at HIGHEST, decrements hurt timers and emits
  particles; 1.7.3 cancelled all non-player entity ticks (including projectiles
  and item entities); 1.7.10 only cancels `LivingEvent.LivingUpdateEvent` for
  frozen living entities. **MAPPING**.
- Plasma Arc (finding 1): active tier 3 effect, 1,000 FE, 12 t cooldown
  (40 t creative). Left-clicking air sends `GearSwingMessage`; server validates
  the held blade and calls `BladeAbilities.sickle`. `PlasmaSickleEntity` flies
  up to 14 ticks at speed 1.8, bounces once (0.15), searches 9 blocks, cuts up
  to 5 valid targets (`BladeAbilities.isSickleTarget`), loses 15% damage per
  bounce, and uses the blade damage formula (including Sharpness module) ×
  `SICKLE_DAMAGE_FACTOR`. Player self, non-foes, pets/teams, named mobs,
  villagers and golems are excluded. Rendered by `PlasmaSickleRenderer` binding
  `scc_unofficial:textures/entity/plasma_sickle.png`. **MAPPING**: 1.7.10 has
  no attack cooldown gate (1.7.3 required attack strength ≥0.9), so the
  strike/sickle can trigger on each click when off cooldown.
- Gravity Strike (finding 1): active tier 4 effect, 4,000 FE, 120 t cooldown
  (40 t creative), radius 6; attack event pulls nearby living targets toward
  the struck point (`BladeAbilities.gravityPull` with downward bias on the
  ground, Slowness II 30 t; bosses Slowness I 20 t) and gives the player a
  short downward impulse. `gravityPull` is pure and unit-tested.
- Reach/right-click/time-stop mappings are marked **MAPPING**; the 1.7.10
  server reach check is an approximation of 1.21's 3.0 range. 1.7.10 has no
  attack cooldown meter, so the original 0.9 attack-strength gate is absent.

## 5. Bow and Star Arrow (StellarBowItem, BowAbilities, StarArrowEntity)

- With energy >0 and at least 100 FE (including Unbreaking discount) the bow
  uses plasma draw ticks `drawTicks = max(5, BOW_DRAW[tier] - 3*QuickDrawLevel)`
  and needs no arrows; without that it falls back to vanilla `ItemBow`
  behaviour. Power formula: `c = chargeTicks/drawTicks`,
  `power = clamp((c*c + 2c)/3, 0, 1)`; full draw ≥1.0; below 0.1 no shot.
  `onUsingTick` plays `random.orb` 0.5/1.6 on the client when elapsed equals
  `drawTicks` (`StellarBowItem.isDrawChime`, parity with 1.7.3's full-draw
  chime).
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
    never players/pets. `BowAbilities.isPassive` now follows 1.7.3 exactly:
    not a foe, `BladeAbilities.isSickleTarget` true and not an `EntityGolem`
    (so villagers, named mobs, pets, teams and golems are excluded).
- Base arrow damage = `BOW_DAMAGE[tier] * damageScale`; Power module level
  costs `20*level` FE per arrow and multiplies ×`(1+0.2*level)` (creative
  bypass enabled through the player-aware module level). 1.7.3 sets critical
  on full draw; vanilla arrow damage is `ceil(speed*damage)` plus random crit
  bonus, 1.7.10 applies `ceil(speed*getDamage())` plus crit roll.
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

## 6. Exo Armour (StellarExoItem, ExoEvents, GearProtection, ExoFlight)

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
- Night Vision (helmet tier ≥1, active): every 20 player ticks checks
  `hasEnergy(20)` and uses 20 FE, applies `Potion.nightVision` 400 t ambient
  when absent or ≤400 t remaining (1 FE/t = 20 FE per second check in 1.7.3).
  Unlike 1.7.3, the port does not track/remove a Night Vision it granted when
  the helmet is removed or depleted; the 400 t ambient effect simply expires.
  **MAPPING**.
- Solar Skin (helmet tier ≥2, active): every 20 player ticks in
  `GearEvents.sunny` (day, not raining, can see sky) computes
  `SOLAR_RATE[tier]*20`, splits it evenly among worn Exo and held gear with
  room until full/budget empty. 1.7.10 has no offhand/curios slots, so only
  armour + held item are charged.
- Gravity Boots: fall >3.0 blocks with boots active and energy ≥100 uses 100 FE
  and cancels `LivingFallEvent`; full wall/ceiling rotation/walk is studied
  only (§7). Jump module falls reduce distance by `2*level`.
- Flight (finding 2): only a full Singularity Exo set with active Flight (and
  `ExoFlight.canFly(fullSet, active, energy≥50)`) grants creative-style
  flight at 50 FE/t. `ExoFlight.plan(...)` decides whether to grant/revoke
  `capabilities.allowFlying`; the port stores its own persistent flag
  `scc_exo_flight` in the player's Forge entity data and records the last
  flight state. It never revokes flight it did not grant (creative mode or
  another mod's flight), never turns off creative flight, clears the flag on
  logout/login, dimension change, respawn, death and clone, and clears
  `flying/allowFlying` when the set is broken, energy runs out or the flag is
  ours and conditions fail. `sendAbilities` syncs the capability to the
  client through `PlayerCapabilities` (1.7.10 has no separate packet).
  **MAPPING**: 1.7.10 has no `mayFly` capability API or slow-fall potion, so
  losing flight while airborne has no 200 t Slow Falling; creative/foreign
  flight is protected by the flag.
- Event Horizon (finding 2): active chest tier 5. Every server tick scans
  projectiles in a 5-block box (`EventHorizon.approaching` checks position and
  velocity toward the player); hostile projectiles (not the player's own,
  pets of the player, or same scoreboard team per `EventHorizon.hostile`) are
  removed/swallowed for 500 FE, and foes within range are slowed every 10
  ticks. `onHurt` also swallows an incoming projectile when the damage source
  is a projectile. Pure predicates in `EventHorizon` are unit-tested.
  **MAPPING**: 1.7.10 projectile classes (arrows, throwables, fireballs) are
  enumerated instead of a common `Projectile` tag; no `GadgetLights` effect.
- Set bonus text only; Star Wings/Elytra glide and boost are not implemented
  (§7). `ExoEvents` still persists `MODE_WINGS`/boost NBT and the settings
  panel exposes the rows, but there is no 1.7.10 Elytra item or flight tick.

## 7. Study-only parts (not built in this task)

Original files studied, values recorded, no port implementation:

- **Star Wings/Elytra** (`ExoEvents.flight/wingsBoost`, mode bits
  128/256/512.., `StarWingsClient`, `StarWingsClient`): requires a wings item
  and Elytra mode, glide 10 FE/t, boost levels 0..3 costing
  `FE_WINGS_BOOST {0,60,120,200}` FE/t with speeds `{0,0.9,1.3,1.7}` and pull
  `{0,0.05,0.07,0.09}`. 1.7.10 has no Elytra item/fall-flying API; documented
  for a later task. The settings window still writes mode/boost bits for
  forward compatibility, but they have no world effect.
- **Gravity Boots full set** (`GravityBoots`, `GravityFrame`, `GravityClient`):
  rotate gravity frame to walls/ceilings, `FE_CLING=2` per tick, `FE_FALL=100`,
  reach and jump tuning constants; requires mixins or client camera rotation.
  Only the fall catch is implemented in `ExoEvents.onFall`.
- **Gadgets** (`StarGadgets`, `GadgetEvents`, `GadgetLights`, `Gauntlet`,
  `GravityGauntletItem`, `GravityGrenadeItem/Entity`, `GravityHolder`,
  `StarBubbleItem`, `StarLassoItem`, `StarBoltEntity`, `LittleStar*`,
  `MiniSun*`, `Orbit*`, `Constellation*`, `Planetarium*`, `Pocket*`,
  `StellarPocket*`): giant list of values in `StarGadgets` (GAUNTLET reach 6.0,
  lift 500/hold 5/pull 1000 FE, lasso 1000 FE / hostile 5000 FE, grenade
  radius 5/60 ticks/10 cd, orbit 4..6 slots, shield reflect 250 FE, ember rim
  100 FE, plasma push 200 FE, nova flash 6 blocks/1000 FE/100 cd, mini sun
  buffer 250000, star light 13, etc.). Studied only; no gadgets are
  registered. `StarBoltEntity` is not a separate entity: the bolt mode is
  `StarArrowEntity` mode bit 1 (3 targets) in this port.
- **Star Anvil/painting/omni upgrade/Star Core** (`StarAnvilBlock/Menu`,
  `StarCoreItem`, `OmniMiningUpgradeItem`, `GearDesign` paint brush): tiers
  upgrade with Star Cores, resonance with Chronon, wings with Elytra, Omni with
  an upgrade item; paint brush/design system. `GearDesign` stores the 27
  designs and colours; item icons and Exo layers have design textures and the
  tooltip shows the design name; no brush item, Star Core item, Omni upgrade
  item or Star Anvil block/menu is built. `StellarGear.installOmni` and
  `MODE_OMNI` exist for API/tests only. Note: original `GearDesign.COLORS` puts
  `signal_red` and `black_white` twice; the later values win (12855850 and
  2763310) and are the ones kept.
- **Module window/HUD** (`ModuleActionPayload`, `ModuleStockPayload`,
  `ModuleScreen`, `ModuleQuickScreen`, `ModuleHud`, `ModuleSounds`): no module
  window, quick screen or HUD is built. **MAPPING**: modules install with sneak
  + right-click of a module item into the first compatible gear in the
  inventory and remove with right-click (returning the module to the stack);
  install/toggle/level API exists in `GearModules` and tooltips show
  slots/load/upkeep. The settings window (`GearPanel`,
  `StellarGearScreen`) is for gear effects/modes/link, not module slots.
- **Armour/gear client extras** (`ExoClient`, `ExoScreen`, `ExoArmorModel`,
  `ExoModelClient`, `ExoFx`, `GearChargeWarning`, `GearHologram`, `GearLook`,
  `HammerPreview`, `StarShieldRenderer`, `StarSightClient`, `StarVoxels`,
  `VoxelMesh`, `GadgetClient`, `OrbitLook`, `PlanetariumRenderer/Screen`,
  `ConstellationPedestalScreen`, `PocketScreen`, `PocketWheelScreen`,
  `StarAnvilScreen`, `LittleStarLight`, `LittleStarRenderer`,
  `MiniSunRenderer`, `ChronoDial*`): no 3D gear models, shield renderer,
  hammer preview, wireframe/look renderers, gadget HUDs or screens. 1.7.10
  uses vanilla item icons, vanilla armour layer textures and simple renderers
  (`GearClient`, `StarArrowRenderer`, `PlasmaSickleRenderer`, and the
  `StellarGearScreen`/`GearPanel` settings window).
- **Network link extras** (`GearLink` antenna/security/wireless terminal):
  basic gear linking, 25 FE network drops and wireless charging from a linked
  gear are built; antenna range upgrades, security permissions, wireless
  terminal item and module stock sync are not.
- **Star Shield renderer and recipe**: the item/effects are built; the 3D
  shield renderer and recipe registration are not. `star_shield` uses the
  copied item icon `textures/items/star_shield.png`.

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
available levels. `level` returns 0 when energy is 0 or off/not fitting,
except the original creative bypass: `GearModules.level(stack, module, player)`
(or `(..., boolean creative)`) ignores energy for creative players; all
runtime call sites with a player use this overload. Upkeep (`ModuleInfo`):
Vitality 20*level, Speed 10*level, Star Sight 20*level, Step Assist 5 (once),
Regeneration 60*min(4,level) (when healing), all per second check; costs per
action listed in the cost table (`FE_CLARITY=100`, `FE_DETOX=150`,
`FE_BREATH=40`, `FE_STAR_SIGHT=20`, `FE_VITALITY=20`, `FE_REGEN=60`,
`FE_SPEED=10`, `FE_JUMP=20`, `FE_STEP=5`, `FE_WATER_WALK=40` per check/2 per
tick, `FE_WATER_BREATHING=40`, `FE_LIGHT=200`, `FE_SHARP=25`,
`FE_ARMOR_BREAK=50`, `FE_CRIT=50`, `FE_EFFICIENCY=10`, `FE_POWER=20`).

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
removes Poison/Wither/Weakness. **Water Walk (finding 5)** is implemented in
`WaterWalk.step` and `ModuleEvents.onPlayerTickStart` (and server pay):
standing on water stops fall/snaps to the surface (<0.3), sets onGround and
standing; falling from above water gets a 0.12 upward bob; sneaking, flying,
riding or eye-in-water disables it; server pays 40 FE every 20 ticks and zeroes
energy on failure. `WaterWalkTest` covers the step decisions and pay tick.
**Light (finding 4)** is implemented in `ModuleEvents.light` + `GearLight.
find` + `BlockStarlight` (see §3). Step Assist upkeep is still paid but has
no 1.7.10 runtime effect (1.7.10 player step height is server-zeroed and
needs client movement hooks; original used an attribute); Star Sight upkeep is
paid but there is no glow effect (1.7.10 has no Glowing potion or entity glow
hook). No module window: install/remove via module item as above.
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
- The Star Shield recipe (1.7.3) also depends on 1.7.3 items (Star Steel/Star
  Core and a shield item that does not exist in 1.7.10); `star_shield` is
  registered and obtainable in the creative tab, but no recipe is registered.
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
  `glowstone_dust + 2 red_dwarf_ember, 40k, red_dwarf`; the Light module and
  its effect now exist, but the Star Forge recipe is still documented only.
- No open 1.7.10 gear bug report exists in the extracted list.

Reviewer finding fixes and audit bug findings:
- Blade Time Stop/held Sun Flash/Plasma Arc/Gravity and the empty
  `StellarBladeItem.hitEntity` branch are fixed (commit "Add Blade Time Stop,
  held Sun Flash, Plasma Arc and Gravity strike").
- Exo flight guard + Event Horizon are fixed (commit "Implement Exo flight
  guard and Event Horizon").
- Settings window/server validation, network links + Light module, Water Walk
  module, Star Shield six effects and wireless charging are fixed (commits
  "Add Stellar Gear settings window...", "Add drill network link drops and
  Starlight module", "Add Water Walk module movement and upkeep", "Add Star
  Shield item with six effects...", "Charge linked Stellar Gear wirelessly...").
- Audit fixes in the final pass: `BowAbilities.isPassive` now excludes
  golems/villagers/named/pets like 1.7.3; `StellarBowItem.onUsingTick` restores
  the full-draw chime; `GearModules.level(..., player/creative)` restores the
  creative bypass at zero energy.
- The library test `GearUsageTest` scans the main sources (comments/strings
  stripped) and fails if any `GearEffect` or `StellarModule` constant is not
  referenced outside its declaration enum; it passes after wiring all effects/
  modules.

1.7.10 port limitations / not done (to be honest in the final report):
- No Star Forge, Star Anvil, Planetarium, paint brush, gadgets, Star Core/Omni
  upgrade items, module window/HUD or crafting recipes registered (data only).
  Star Shield item/effects are built, but its recipe and 3D renderer are not.
- Star Wings/Elytra glide/boost, full Gravity Boots rotation, gadget items
  (gauntlet/lasso/bubble/grenade/orbits/little star/mini sun/constellation/
  pocket/planetarium) are study-only. Time Stop, Event Horizon, flight (creative
  style), Plasma Arc, Gravity Strike, settings window, network link/drop,
  Light, Water Walk, Star Shield and wireless charging are implemented with
  the mappings above.
- Module runtime gaps: Step Assist has no 1.7.10 runtime effect and Star Sight
  glow has no 1.7.10 equivalent (their upkeep is still paid where applicable);
  Looting/Fortune runtime beyond display/`moduleFortune` is limited by
  1.7.10's enchantment hooks; no Apothic max; no offhand/curios/trinket slots;
  creative bypass is implemented at runtime but tooltip/upkeep tests use the
  2-arg level where original did.
- Star Shield has no off-hand/shield class in 1.7.10; it is a main-hand
  right-click hold item using `EnumAction.block` and sword-like 50% damage
  reduction (not 100% shield cancellation), with its six effects on top.
  Nova Flash applies Slowness II only (1.7.10 has no Glowing potion);
  `GadgetLights` flashes are not placed. **MAPPING**.
- Time Stop has no Chronon item in this port; it checks registry names
  `scc:chronon`/`scc_unofficial:chronon` and otherwise costs 20,000 FE only.
  It freezes `LivingEvent.LivingUpdateEvent` entities, not every non-player
  entity tick as 1.7.3 did.
- Exo Night Vision is not removed early when the helmet is removed/depleted;
  it expires naturally. 1.7.10 has no Slow Falling on lost flight and no
  powder-snow freeze immunity.
- Network link has no antenna/security/wireless terminal; `GearLink` uses
  same-dimension terminal/controller within 32 blocks and NBT
  `SccGear.link`; network drops keep any remainder with the player/world and
  wireless charging uses any linked gear as access point, drawing controller
  reserve then explicit batteries.
- StarArrowEntity EnderDragon parts, pet/ownable filters and exact 1.21
  projectile collision are approximated; Star Bolt is not a separate entity
  (bolt mode is `StarArrowEntity` mode bit 1, matching the arrow table).
- `GearEnchants` table/book restrictions are not implemented; `GearModEvents`
  capability integration is absent (no Forge/CoFH energy capability in the
  port); `GearEnergy` is NBT + static.
- Tooltip use lines retain the original texts for actions not present in this
  port; language keys are loaded from `assets/scc_unofficial/gear_lang/*.lang`
  through `LanguageRegistry` because the standard lang files are reserved by
  another task. **MAPPING**.
- No in-game run was made in this task (the task rules forbid starting the
  game/server); verification is by unit tests and static checks.

## 11. 1.7.10 implementation map

- `Gear.init()` (called from free `CommonProxy.preInit`, `ClientProxy` calls
  `super.preInit`): registers items (`STARLIGHT`, `SHIELD`, gear, modules),
  entities (`star_arrow`, `plasma_sickle`), event handlers (`GearEvents`,
  `ModuleEvents`, `ExoEvents`, `ShieldEvents`, `GearWirelessEvents`,
  `TimeStop`), network (`GearNetwork`), languages and `GearClient` renderers.
  `SccPort.java` and reserved lang files were not touched;
  `CommonProxy`/`ClientProxy` were free.
- Pure/testable logic: `GearEnergy` (soft RF), `GearEffect`, `StellarGear`
  (values/NBT/tooltip), `GearDesign`, `GearModules`/`StellarModule`/`ModuleInfo`
  (module tables, NBT, creative-aware level), `GearProtection` (pure Exo ratio
  + hull plan + shieldable), `GearMining` (pure area/vein + break order + face
  raycast), `BladeAbilities` (charge/release, cooldowns, Sun Flash, sickle,
  gravity, Time Stop/Chronon), `TimeStop`, `ExoFlight`, `EventHorizon`,
  `GearScreens`, `GearLink`, `GearNetworkDrops`, `GearLight`, `WaterWalk`,
  `ShieldEvents` pure predicates, `GearWirelessCharging`,
  `GearNetworkEnergy.drawControllers`.
- 1.7.10 wiring: `Stellar*Item`, `StarShieldItem`, `GearCreativeTab`, `Gear`,
  `GearEvents`, `ExoEvents`, `ModuleEvents`, `ShieldEvents`,
  `BowAbilities`, `StarArrowEntity`, `PlasmaSickleEntity`,
  `GearActionMessage`, `GearSwingMessage`, `GearNetwork`, `GearWirelessEvents`,
  `BlockStarlight`, `GearLang`, client `GearClient`, `StarArrowRenderer`,
  `PlasmaSickleRenderer`, `GearPanel`, `StellarGearScreen`.
- Test classes in `versions/1.7.10/src/test/java/io/github/miguelsilvaporto/sccport/gear/`:
  `StellarGearTableTest` (reads `src/test/resources/stellar-gear-table.tsv`,
  every scalar, tier, effect and module row), `GearEnergyTest` (bounds, per-call
  charge, Unbreaking, 10,000 uses at zero energy, module level at zero),
  `GearMiningTest` (area order/faces/sizes/filter/plasma, vein cap/Manhattan/
  filters, break order, held-item stop, protected and foreign-throwing
  blocks, face raycast), `GearProtectionTest` (armour ratio bounds, hull
  single/partial/unpowered/Unbreaking/creative/NaN/negative, never heals,
  shieldable sources, core heat), `GearModulesTest` (caps/budget/slots/load/
  install/remove/toggle/level/creative bypass/designs), `GearItemsTest` (names,
  tool classes, damage attribute, bow draw/power/chime, Exo
  textures/defense, creative stacks, mode switches), `GearLanguageAndTextureTest`
  (both language files and every key, every gear texture and PNG dimensions),
  `GearRecipesTest` (all 28 recipes with reasons and module energy/tier),
  `BladeAbilitiesTest` (release threshold, chime, cooldowns, flash/sickle/
  gravity pure rules), `ExoFlightTest` (full set/energy, grant/revoke,
  creative/foreign protection), `EventHorizonTest` (hostile and approaching
  predicates), `GearSettingsTest` (slot ids, panel actions, packet round-trip,
  server apply, unlink), `GearNetworkDropsTest` (copy/remainder/full/empty),
  `GearLinkTest` (NBT/range/terminal/controller), `GearStarlightTest` (light
  scan/darkness/placement), `WaterWalkTest` (surface/fall/bob/disable/pay),
  `ShieldEventsTest` (front/reflect/dense/ember/nova/raised rules),
  `GearWirelessChargingTest` (pass amount, tier caps, six-candidate limit,
  short draw/give-back, controller reserve), and `GearUsageTest` (every
  `GearEffect`/`StellarModule` constant used outside its enum). The break-code
  checks were run for the original rules plus the second-round findings by
  deliberately breaking each rule, seeing the matching test fail and restoring
  it; details are in the task report.
- Assets: item, design, bow pulling, module, star shield item, Exo armour layer
  and star arrow/plasma sickle textures copied from 1.7.3 `x/assets/scc/textures`
  into `assets/scc_unofficial/textures/{items,items/design,models/armor,entity}`;
  `GearLanguageAndTextureTest` checks 171 gear texture paths. `gear_lang/en_US.lang`
  and `pt_BR.lang` contain all gear/module/design keys and English/Portuguese
  item names; license list updated in
  `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`.

## 12. Second round: original `gear` package file-by-file comparison

This section compares every file in the original `de/scc/calculator/gear/`
package (73 files) method by method against the 1.7.10 port. "Ported" means
the named methods/values exist in `io.github.miguelsilvaporto.sccport.gear`
and have tests where listed; differences are why a 1.7.10 mapping or omission
exists. Client `client/gear` files are compared in §12.2.

### 12.1 `de/scc/calculator/gear/`

1. **`BladeAbilities.java` — ported (`BladeAbilities.java`).** `flash`,
   `sickle`, `gravity`, `gravityPull`, `timeStop`, `isBoss`, `isFoe`,
   `isSickleTarget`, cooldown map and ready/charge helpers exist. Differences:
   1.21 `isAlliedTo` mapped to player/pet/scoreboard-team checks; blindness/
   slowness IDs mapped to `Potion.blindness`/`moveSlowdown`; navigator reset
   mapped to `setAttackTarget(null)` + `clearPathEntity()`; `sickle` uses custom
   `PlasmaSickleEntity`; `timeStop` Chronon lookup is registry-name optional
   (20,000 FE only when absent); 1.21 `EntityTickEvent` freeze mapped to
   `LivingUpdateEvent`; no attack-strength gate. Tests: `BladeAbilitiesTest`.
2. **`BladeCooldownPayload.java` — not ported.** Client cooldown notice packet
   for the blade action bar; 1.7.10 cooldowns live in
   `BladeAbilities`' server map and there is no cooldown HUD/packet. Reason:
   the settings window covers actions; no client cooldown renderer exists.
3. **`BowAbilities.java` — ported (`BowAbilities.java`).** `fire`, `shoot`,
   `isTarget`, `isPassive`, `gravityPulse`, cooldown/reset exist;
   `isSickleTarget` delegates to `BladeAbilities`. Differences: no attack
   strength gate; pet/team/ownable filters approximated via 1.7.10
   `EntityTameable`/scoreboard teams; `isPassive` now excludes golems,
   villagers, named mobs and pets exactly like the original; Looting bonus and
   dynamic enchantment query absent; projectile entities are `StarArrowEntity`
   with 1.7.10 collision. Covered by `GearItemsTest`/`BladeAbilitiesTest`-adjacent
   tests and code audit.
4. **`ConstellationExpansionItem.java` — not ported.** Constellation expansion
   gadget/UI; no constellation/planetarium system in this port. Reason:
   gadgets and planetarium are separate unbuilt threads (§7).
5. **`ConstellationPedestalBlock.java` — not ported.** Same constellation
   pedestal block/item thread; no block registered.
6. **`ConstellationPedestalMenu.java` — not ported.** 1.7.10 has no
   constellation pedestal menu; same reason as above.
7. **`ExoEvents.java` — ported (`ExoEvents.java`).** `worn`, `wornActive`,
   `onHurt` (hull/core heat/plasma shield/Event Horizon impact swallow),
   `onFall`, `onPlayerTick`, `nightVision`, `solar`, `shieldRecharge`, flight
   (`flight`, `clearFlight`, `flightFlag`), Event Horizon (`hostileShot`,
   `projectileOwner`, `isProjectile`, `swallow`, `horizon`), login/logout/
   dimension/respawn/death/clone cleanup exist. Differences: no Elytra wings/
   glide/boost or slow-fall on lost flight; night vision is not tracked for
   early removal; solar charges armor + held item (no offhand/curios); no
   powder-snow freeze immunity; 1.7.10 has no `mayFly` capability, so the port
   guards its own flag and syncs capabilities via `PlayerCapabilities`; Event
   Horizon scans 1.7.10 projectile classes in a 5-block box and swallows
   impact damage, with owner/pet/team approximation; no `GadgetLights` effects.
   Tests: `ExoFlightTest`, `EventHorizonTest`, `GearProtectionTest`.
8. **`GadgetEvents.java` — not ported.** Gadget event handlers (`Gauntlet`,
   lasso, orbit, gravity grenade, mini sun, little star, etc.); gadgets are
   §7 study-only. No gadget items are registered.
9. **`GadgetLights.java` — not ported.** Invisible gadget light helper; the
   port has `BlockStarlight` for the Light module only. Nova Flash/other gadget
   flashes do not place light blocks. Reason: no `GadgetLights` block entity/
   client light system in 1.7.10 port.
10. **`Gauntlet.java` — not ported.** Gauntlet/orbit manipulation logic; orbit
    gadgets are study-only.
11. **`GearActionPayload.java` — ported as `GearActionMessage.java`.** Same
    where/action packet; server validates slot via `GearScreens.stack` and calls
    `StellarGear.apply`. Differences: no off-hand slot 1 (1.7.10 has no
    offhand), no 1.21 `InteractionHand`; client applies locally first for
    immediate UI and packet is sent to the server. Tests: `GearSettingsTest`.
12. **`GearDesign.java` — ported.** `paintable`, `design`, `color`, `apply`,
    `textureSuffix`, 27 design colors (duplicate `signal_red`/`black_white`
    later values win). Difference: `paintable` returns true for any gear stack
    rather than the original `scc:paintable_gear` tag; no paint brush/Star
    Anvil paint UI; design textures are selected through icon arrays. Test:
    `GearModulesTest`.
13. **`GearEffect.java` — ported.** Enum order/ids/kinds/tiers/toggle bits,
    `of`, `byOrdinal`, `byId`, `title`/`description` keys match. `GearUsageTest`
    verifies every constant is used outside the enum. No behavioural difference
    in the enum table.
14. **`GearEnchants.java` — not ported.** Original data-driven enchantment
    support sets (table/book, enchantment registry provider) and Red Harvest
    Looting hooks; 1.7.10 has no data-driven enchantment provider hook and no
    `getEnchantmentLevel` override path for items. Enchantability 15 is kept;
    `GearModules.looting`/`moduleFortune` expose the values; documented in §8/
    §10.
15. **`GearEnergy.java` — ported (`GearEnergy.java`).** Bounds, per-call
    charge rate `CHARGE_RATE*10`, wireless `CHARGE_RATE*5/4`, receive/extract,
    canExtract/canReceive, non-unit stack rejection. Difference: no CoFH
    `IEnergyContainerItem`/Forge Energy capability; NBT `SccGear.energy` only;
    no `GearModEvents` capability. Tests: `GearEnergyTest`,
    `GearWirelessChargingTest`.
16. **`GearEvents.java` — ported (`GearEvents.java`).** `inVein`, `onBreak`
    (area/vein/drops/trash/network/durability), `onHarvestDrops` (ember/silk/
    fortune/network/rest), `isTrash`, `isAutosmelt`, `onBreakSpeed`, `sunny`,
    `onAttack`, `onDeath`, `onHurt`, `trySunFlash`, `isFoe` exist. Differences:
    no attack cooldown gate; 1.7.10 dropped item entities are not gathered to
    origin for vein mining; block categories use `BlockOre`/`BlockLog`/name
    checks instead of data tags; autosmelt is ore/sand only (no raw items); no
    real enchantment hooks for Silk/Fortune; network drops copy into
    `NetworkView` and keep remainder; no Hammer preview/hologram; protection
    caught per-block. Tests: `GearMiningTest`, `GearNetworkDropsTest`,
    `GearItemsTest`, `GearStarlightTest` (module light in `ModuleEvents`).
17. **`GearLink.java` — ported (`GearLink.java`).** `link`, `linked`,
    `setLink`, `unlink`, `isLinkBlock`, `inRange`, `tryLink`, `view` exist.
    Differences: original `GlobalPos` + antenna/security range; 1.7.10 stores
    NBT `SccGear.link` `{dim,x,y,z}`, same dimension, terminal/controller
    within 32 blocks; no antenna/security layer; `NetworkView` via
    `NetworkCache.view`. Link by right-clicking terminal/controller with drill/
    blade (non-sneak) and settings unlink action. Tests: `GearLinkTest`,
    `GearSettingsTest`, `GearNetworkDropsTest`, `GearWirelessChargingTest`.
18. **`GearModEvents.java` — not ported.** Original capability attachment for
    gear energy and mod-bus setup; 1.7.10 compile classpath has no Forge/CoFH
    energy capability, and gear registration/events live in `Gear.init`. Energy
    is NBT/static (`GearEnergy`), no external capability advertisement.
19. **`GearModules.java` — ported (`GearModules.java`).** All table/lookup/
    budget/level/install/remove/toggle/setLevel/reachable/apply/looting/
    moduleFortune/Entry methods exist, plus creative-aware `level` overload
    (`player`/`boolean creative`). Differences: NBT `SccGear.modules` list
    instead of data components; original Apothic max -1 capped at 3; no client
    stock sync fields/payloads; no module window sounds/install via window;
    `apply` actions 1..4 work; 2-arg level remains for callers without a player.
    Tests: `GearModulesTest`, `GearEnergyTest`.
20. **`GearScreens.java` — ported (`GearScreens.java`).** `openTool`,
    `opensSettings`, `validWhere`, `stack`; hook is `IntConsumer OPEN_TOOL`.
    Differences: 1.7.10 has no `InteractionHand`/offhand, so only main-hand 0,
    armor 2..5 and inventory 10..45 are valid; client opens
    `StellarGearScreen`; server validates in `GearActionMessage`; no Star
    Anvil/Pocket/Module screens. Tests: `GearSettingsTest`.
21. **`GearSwingPayload.java` — ported as `GearSwingMessage.java`.** Empty
    client swing packet; server requires a held `StellarBladeItem` and calls
    `BladeAbilities.sickle`; server catches errors without disconnecting.
    Difference: packet name/channel (1.7.10 simple network wrapper) and no
    action-bar cooldown payload.
22. **`GravityBoots.java` — not ported.** Full gravity frame rotation,
    `FE_CLING=2`, wall/ceiling movement; only the 100 FE fall catch is in
    `ExoEvents.onFall`. 1.7.10 requires client camera/movement mixins for a
    rotated gravity frame. Reason: §7 study-only.
23. **`GravityFrame.java` — not ported.** Gravity frame math/attachments for
    `GravityBoots`/gadgets; same reason as #22.
24. **`GravityGauntletItem.java` — not ported.** Gravity gauntlet gadget;
    gadgets study-only.
25. **`GravityGrenadeEntity.java` — not ported.** Gravity grenade projectile;
    gadgets study-only.
26. **`GravityGrenadeItem.java` — not ported.** Gravity grenade item; gadgets
    study-only.
27. **`GravityHolder.java` — not ported.** Per-entity gravity state holder used
    by boots/gadgets; no gravity frame in port.
28. **`LittleStarEntity.java` — not ported.** Little star gadget entity; study
    only.
29. **`LittleStarItem.java` — not ported.** Little star gadget item; study
    only.
30. **`MiniSunBlock.java` — not ported.** Mini sun block; study only (Light
    module uses `BlockStarlight` instead, §3).
31. **`MiniSunBlockEntity.java` — not ported.** Mini sun block entity; study
    only.
32. **`MiniSunEntity.java` — not ported.** Mini sun entity; study only.
33. **`MiniSunItem.java` — not ported.** Mini sun item; study only.
34. **`ModuleActionPayload.java` — not ported.** Module window action packet;
    port has no module window/screen; module item install/remove handled
    directly in `StellarModuleItem` using `GearModules` API.
35. **`ModuleEvents.java` — ported (`ModuleEvents.java`).** `worn`, `wornLevel`,
    `onPlayerTickStart` (`waterWalk`), `onPlayerTick` (breath, attributes/
    cleanse/light every 10, upkeep every 20, regeneration), `attributes`,
    `upkeep`, `pay`, `cleanse`, `breath`, `regeneration`, `onJump`, `onFall`,
    `onHurt`, `isVanillaCrit`, `waterWalk`, `light` exist. Differences: armour
    attributes use max health/speed modifier only; jump/fall mapped to jump
    event + fall reduction; Step Assist has no runtime effect; Star Sight has
    no glow; Light places custom `BlockStarlight` light 13 for 200 FE; Water
    Walk uses `WaterWalk` step + 40 FE/20 ticks; creative-aware module level
    used where player is available; original trinket/curios slots absent; no
    module window/HUD. Tests: `WaterWalkTest`, `GearStarlightTest`,
    `GearProtectionTest`, `GearModulesTest`.
36. **`ModuleInfo.java` — ported (`ModuleInfo.java`).** `effect`,
    `costKind`, `cost`, `costText`, `upkeep`, `jumpHeight`, `num`, `pct`,
    `CostKind` match values; descriptions use `StatCollector` (1.7.10) vs
    Component; Apothic cap 3; effect text for limited effects documented.
    Tests: `StellarGearTableTest`, `GearModulesTest`.
37. **`ModuleStockPayload.java` — not ported.** Module stock sync for the
    module window; no module window/client stock in port. `GearModules` has no
    client stock fields.
38. **`OmniMiningUpgradeItem.java` — not ported.** Star Anvil upgrade item
    that installs Omni; port exposes `StellarGear.installOmni`/`MODE_OMNI` and
    drill mining support, but no item/Star Anvil/recipe; no survival source.
39. **`OrbitFormationItem.java` — not ported.** Orbit formation gadget item;
    study-only. Note original also calls `GearLink.tryLink`; port links with
    drill/blade only.
40. **`OrbitHide.java` — not ported.** Orbit hide/visibility gadget data;
    study-only.
41. **`OrbitLightBlock.java` — not ported.** Orbit light block; study-only.
42. **`OrbitRole.java` — not ported.** Orbit role enum; study-only.
43. **`OrbitSatelliteItem.java` — not ported.** Orbit satellite gadget item;
    study-only.
44. **`OrbitSyncPayload.java` — not ported.** Orbit sync packet; study-only.
45. **`OrbitTicker.java` — not ported.** Orbit tick logic; study-only.
46. **`OrbitTogglePayload.java` — not ported.** Orbit toggle packet; study-only.
47. **`PlanetariumBlock.java` — not ported.** Planetarium block; study-only.
48. **`PlanetariumBlockEntity.java` — not ported.** Planetarium block entity;
    study-only.
49. **`PlanetariumMenu.java` — not ported.** Planetarium menu; study-only.
50. **`PlasmaSickleEntity.java` — ported (`PlasmaSickleEntity.java`).**
    Constructors, `damageWithBounces`, damage/age/hasHit, `onUpdate`,
    `nextTarget`, `strike`, `arc`, `vanish`, `trail`, collision/push/render-pass
    overrides, NBT write/read exist. Differences: extends 1.7.10 `Entity` with
    custom raycast/target scan instead of 1.21 `Projectile`; 5 hits, 14 life,
    speed 1.8, bounce 0.15, range 9, 15% bounce falloff; hit IDs not saved to
    NBT; owner resolved by name; `PlasmaSickleRenderer` uses
    `plasma_sickle.png`; particles/sound mapped. Tests:
    `BladeAbilitiesTest` (pure rules; entity collision not unit-tested).
51. **`PocketActionPayload.java` — not ported.** Pocket UI action packet;
    pocket system study-only.
52. **`PocketMenu.java` — not ported.** Pocket menu; study-only.
53. **`ShieldEvents.java` — ported (`ShieldEvents.java`).** `raised`, `inFront`,
    `reflectSpeed`, `denseDamage`, `emberApplies`, `mirrorApplies`,
    `novaApplies`, `onHurt`, `projectileOf`, `reflect`, `flash`, `onLogout`,
    `clearCooldowns` exist. Differences: no off-hand/shield class in 1.7.10,
    so the raised shield is main-hand right-click use with
    `EnumAction.block` and vanilla-like 50% sword reduction (not 100% shield
    block); Star Mirror reflects hostile projectiles from the front for 250 FE,
    cancels projectile damage, supports homing/owner within 48 and dense ×2;
    Ember Rim/Plasma Push trigger on melee blocked hits (100/200 FE); Nova
    Flash is 1,000 FE/100 t cooldown, Slowness II 60 t in a 6-block front cone,
    no Glowing potion (1.7.10 has none) and no `GadgetLights`; no
    `StarShieldRenderer`. Tests: `ShieldEventsTest`.
54. **`StarAnvilBlock.java` — not ported.** Star Anvil block (tier/resonance/
    wings/omni/paint upgrades); no Star Anvil in port. Study-only §7.
55. **`StarAnvilMenu.java` — not ported.** Star Anvil menu; study-only.
56. **`StarArrowEntity.java` — ported (`StarArrowEntity.java`).**
    Constructors, `entityInit`, tier/mode/ember/straight/targets/seekTarget
    accessors, `shootFromPlayer`, `onUpdate`, `canHitEntity`, `hitEntity`,
    `steer`, `acquire`, `aimPoint`, `pulse`, `vanish`, `trail`,
    `onCollideWithPlayer`, NBT write/read exist. Differences: extends 1.7.10
    `EntityArrow` but replaces physics/collision/damage instead of 1.21
    `AbstractArrow` hooks; data watcher ids 17/18/19; EnderDragon parts/pets/
    ownable filters approximated; bolt pierce set up to 3; life 30 (bolt)/200;
    Looting/Fortune enchantment hooks absent; crit/damage formula mapped;
    `StarArrowRenderer` binds star_arrow textures; no separate `StarBoltEntity`
    (mode bit 1). Not directly unit-tested (entity physics requires world).
57. **`StarBoltEntity.java` — not ported as a separate entity.** Original bolt
    projectile; port implements bolt as `StarArrowEntity` mode bit 1 with
    speed 4.5/pierce 3/no gravity, matching the gear arrow table. Reason:
    avoids a duplicate entity/renderer while preserving gameplay.
58. **`StarBubbleItem.java` — not ported.** Star bubble gadget item; study-only.
59. **`StarCoreItem.java` — not ported.** Star Core material for Star Anvil/
    upgrades; study-only; no item registered.
60. **`StarGadgets.java` — not ported.** Gadget constants and shared helpers
    (GAUNTLET reach 6, lift 500, lasso, grenade, orbit, shield costs, star
    light 13, mini sun buffer 250000, etc.); values documented in §7; no gadget
    code registered.
61. **`StarLassoItem.java` — not ported.** Star lasso gadget item; study-only.
62. **`StarShieldItem.java` — ported (`StarShieldItem.java`).** Item kind
    SHIELD, rare rarity, 15 enchantability, energy durability bar, no damage,
    tooltip, right-click (sneak opens settings, otherwise sets item in use
    72000), use action block, creative trait handling, icon
    `textures/items/star_shield.png`, lang keys. Differences: no 3D renderer,
    no recipe, no offhand/shield class; blocking effects are in
    `ShieldEvents` mapped via hurt events. Tested by `GearItemsTest`,
    `GearLanguageAndTextureTest`, `ShieldEventsTest`, `GearUsageTest`.
63. **`StellarBladeItem.java` — ported (`StellarBladeItem.java`).** Attribute
    modifier, hit durability/cost (`hitEntity` now pays 100 FE or zeroes energy;
    no empty branch), block-destroy no-op, use/first-use link, right-click
    settings/Sun Flash/Time Stop use, 72000 duration, bow action, charge chime
    at 20 ticks, release threshold, enchantability, bar, tooltip, creative
    stacks, icons. Differences: no offhand shield branch/attack cooldown;
    no `getEnchantmentLevel`/`getAllEnchantments`/`supportsEnchantment` hooks
    (1.7.10 API), Looting limited to `GearModules.looting`; use action mapped
    to `EnumAction.bow` (no spear action in 1.7.10); sound mapped
    `random.orb`; no 3D renderer; link via `onItemUseFirst` non-sneak. Tests:
    `GearItemsTest`, `BladeAbilitiesTest`, `GearSettingsTest`.
64. **`StellarBowItem.java` — ported (`StellarBowItem.java`).** Plasma check,
    drawTicks, power formula, full-draw chime (`isDrawChime`, `onUsingTick`),
    right-click settings/plasma use with `ArrowNockEvent`, release with
    `ArrowLooseEvent`, enchantability/bar/creative/icons. Differences: no
    Looting enchantment hooks, no offhand draw/pose, no 3D renderer; link via
    GearLink only for drill/blade (matches original bow); settings supported.
    Tests: `GearItemsTest`.
65. **`StellarDrillItem.java` — ported (`StellarDrillItem.java`).** Tool
    classes, harvest level/Omni, canHarvest, dig speed, right-click settings,
    first-use/useOn link, block destroy cost, hitEntity no-op, enchantability,
    bar, tooltip, creative stacks, icons. Differences: no right-click
    axe/shovel fallback (`useOn` stripping/path actions do not exist in
    1.7.10); no virtual enchantment hooks; no offhand settings; no durability
    damage; area/vein/drop logic in `GearEvents`; link on use/first non-sneak;
    no hammer preview. Tests: `GearItemsTest`, `GearMiningTest`,
    `GearStarlightTest`.
66. **`StellarExoItem.java` — ported (`StellarExoItem.java`).** Kind/armor
    type/name/texture, right-click settings + equip, enchantability/no damage/
    bar, `ISpecialArmor` properties/display/damageArmor no-op, tooltip, creative
    stacks, icons. Differences: `ArmorMaterial.DIAMOND` display values with
    `ISpecialArmor` real ratio; no powder-snow/elytra hooks; no 3D armor model/
    FX (vanilla layer textures); settings sneak for all pieces. Tests:
    `GearItemsTest`, `GearProtectionTest`, `GearSettingsTest`.
67. **`StellarGear.java` — ported (`StellarGear.java`).** All tier/effect/
    energy/mode/resonance/shield NBT helpers, `use`, `feCost`, `enchantLevel`,
    `active`, `unlocked`, `off`, `mode`, area/fortune/bow/wings/omni helpers,
    `apply` actions, tooltip, creative stacks, `SHIFT` supplier, `resonance`,
    `bladeDamage`, `shield`, formatting helpers exist. Differences: NBT
    `SccGear` instead of 1.3 components; links are NBT in `GearLink`;
    `apply` has all settings actions (0..47) including link unlink; wings
    actions persist but world effect missing; no `GearEnchants` hooks; tooltip
    texts use 1.7.10 `StatCollector`; creative stacks use empty+full tiers 0..5
    and modules; no 3D design model (icons/armor layers only). Tests:
    `StellarGearTableTest`, `GearItemsTest`, `GearSettingsTest`,
    `GearLanguageAndTextureTest`.
68. **`StellarGearItem.java` — ported (`StellarGearItem.java`).** Interface
    `kind()` implemented by all gear/shield items; shield has kind SHIELD and
    no tier/module table beyond effects; exact parity.
69. **`StellarModule.java` — ported (`StellarModule.java`).** 20 module ids,
    max/load/forgeTier/fits, `cap`, `title`, `description`, `color`, `of`,
    `byId`, `byOrdinal`, `roman` match; `-1` Apothic max is capped at 3
    because 1.7.10 has no Apothic; descriptions use `StatCollector`. Tests:
    `StellarGearTableTest`, `GearModulesTest`.
70. **`StellarModuleItem.java` — ported (`StellarModuleItem.java`).**
    Constructor/module/rarity/right-click/install/remove/gearStacks/tooltip
    exist. Differences: no module window/stock/sounds/payloads; sneak + use
    installs into compatible gear and remove returns module to stack;
    `GearModules.installProblem` checks slots/load/tier; no Apothic cap; no
    offhand. Tests: `GearModulesTest`, `GearItemsTest`.
71. **`StellarPocket.java` — not ported.** Pocket storage model; pocket system
    study-only.
72. **`StellarPocketItem.java` — not ported.** Pocket item; study-only.
73. **`TimeStop.java` — ported (`TimeStop.java`).** `freeze`, `frozen`,
    `shouldFreeze`, `activeCount`, `clear`, `expire`, `onLivingUpdate` exist.
    Differences: WeakHashMap expiry instead of 1.21 server entity map; cancels
    `LivingEvent.LivingUpdateEvent` at HIGHEST for frozen non-player living
    entities (not all non-player entity tick types); hurt timers/particles
    mapped; 100 tick freeze in `BladeAbilities.timeStop`; no boss freeze (boss
    slowness applied separately). Tests: `BladeAbilitiesTest` covers release/
    time stop helpers; `TimeStop` expiry helpers unit-tested there.

### 12.2 `de/scc/calculator/client/gear/`

- **Ported/adapted:** `GearClient.java` (renderer registration, client tick
  mouse swing packet, Shift supplier), `GearPanel.java` (buttons/effect
  toggles/settings layout), `StellarGearScreen.java` (GuiScreen host),
  `PlasmaSickleRenderer.java` (plasma_sickle.png), `StarArrowRenderer.java`
  (star_arrow tier textures). `GearClient` also binds `StellarGear.SHIFT` and
  opens the settings screen through `GearScreens.OPEN_TOOL`.
- **Still absent (client only, study-only):** `ChronoDialItemRenderer`,
  `ChronoDialRenderer`, `ConstellationPedestalScreen`, `ExoArmorModel`,
  `ExoClient`, `ExoFx`, `ExoModelClient`, `ExoScreen`, `GadgetClient`,
  `GearChargeWarning`, `GearHologram`, `GearLook`, `GravityClient`,
  `HammerPreview`, `LittleStarLight`, `LittleStarRenderer`, `MiniSunRenderer`,
  `ModuleHud`, `ModuleQuickScreen`, `ModuleScreen`, `ModuleSounds`,
  `OrbitLook`, `PlanetariumProjection`, `PlanetariumRenderer`,
  `PlanetariumScreen`, `PocketScreen`, `PocketWheelScreen`, `StarAnvilScreen`,
  `StarShieldRenderer`, `StarSightClient`, `StarVoxels`, `StarWingsClient`,
  `VoxelMesh`. Reasons: their matching gadgets/Star Anvil/planetarium/pocket/
  wings/3D gear models are not built; 1.7.10 uses item icons and simple
  renderers for the implemented features.
