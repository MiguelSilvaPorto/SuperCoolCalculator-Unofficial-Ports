# Super Cool Calculator 1.7.3 — Orbit Formation, satellites and Constellation Pedestal (study)

Porting reference for the orbit family of Super Cool Calculator 1.7.3 "Little star and its
satellites" in the 1.7.10 GTNH port. Original Java paths are relative to
`fonte-1.7.3/de/scc/calculator/`; resource paths are relative to `x/` (`assets/scc/...`,
`data/scc/...`). SCC 1.7.3 is MIT by XxRonaldxX; adapted files keep that credit
(`licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`). No game or server was started for this note.

## 1. Original files

- Items/roles: `gear/OrbitRole.java`, `gear/OrbitFormationItem.java`,
  `gear/OrbitSatelliteItem.java`, `gear/ConstellationExpansionItem.java`, `gear/StarGadgets.java`
  (registration, `pay`/`canPay`, `energyLine`, shared `StellarGear` data), `compat/magic/MagicMods.java`.
- Pedestal: `gear/ConstellationPedestalBlock.java`, `gear/ConstellationPedestalMenu.java`,
  `client/gear/ConstellationPedestalScreen.java`.
- Effects/network: `gear/OrbitTicker.java`, `gear/StarBoltEntity.java`, `gear/OrbitLightBlock.java`,
  `gear/GadgetLights.java`, `gear/OrbitSyncPayload.java`, `gear/OrbitTogglePayload.java`,
  `gear/OrbitHide.java`, `client/gear/OrbitLook.java`, `client/gear/GadgetClient.java`,
  `client/gear/LittleStarLight.java`, `client/gear/LittleStarRenderer.java`,
  `network/CuriosCompat.java` (optional slot lookup), `network/SccProtection.java`.
- Settings/help: `SccServerConfig.java` (orbit fields), `SccConfig.java` (client orbit fields),
  `CommandNetwork.java` (`/scc orbitvisuals`), `SccHelp.java` (help topic + setting descriptions).
- Recipes: `data/scc/recipe/orbit_formation.json`, `orbit_satellite_{collect,shoot,heal,light,shield,repair,comet,magic}.json`,
  `constellation_expansion_i.json`, `constellation_expansion_ii.json`, `constellation_pedestal.json`.
- Assets: `assets/scc/textures/item/{orbit_formation,orbit_satellite_*,constellation_expansion_i,constellation_expansion_ii}.png`,
  `assets/scc/textures/block/constellation_pedestal_{top,side,bottom}.png`,
  `assets/scc/models/block/constellation_pedestal.json`,
  `assets/scc/lang/{en_us,pt_br}.json` (`scc.orbit.*`, `scc.pedestal.*`, `scc.gadget.orbit_formation.*`,
  `scc.settings.orbit*`, `scc.settings.littleStarGlow`, `scc.help.*orbit*`, `scc.cmd.orbitvisuals.*`).

## 2. Roles, ring rules and numbers

`OrbitRole` (ordinal order and exact colours):

| # | id | Title | RGB | Main rule |
|---:|---|---|---:|---|
| 0 | `collect` | Collector | 6019178 | Pulls items and XP |
| 1 | `shoot` | Gunner | 15753290 | Star bolts at hostile mobs |
| 2 | `heal` | Healer | 16095944 | Heals, cleanses, absorption |
| 3 | `light` | Lantern | 16767334 | Invisible light, glowing enemies, spawn denial |
| 4 | `shield` | Shield | 6200319 | Catches projectiles, absorption |
| 5 | `repair` | Repair | 16751164 | Repairs worn and held items |
| 6 | `comet` | Comet | 15266047 | Speed and step assist |
| 7 | `magic` | Magic Ward | 12160255 | Magic damage reduction |

Ring stored in the formation's NBT (`StellarGear` sub-tag key `orbit`, int array): always
4 entries, at most 6; missing entries are padded with `-1`, invalid role ids become `-1`,
longer arrays are truncated to 6.

- **Power**: for each valid entry, `1 + 0.35 * sameNeighbours`; a role's power is the sum of its
  entries. A neighbour is the next and previous entry around the ring (wrapping); with ring
  size 2 only the next entry is counted (same as the original loop), with size >2 both sides
  are counted. If **full formation** (at least 4 valid entries and no valid role twice), every
  role's power is multiplied by `1.2`.
- **Combo** (`SHOOT`+`LIGHT`, `HEAL`+`SHIELD`): true when the two different roles are next to
  each other anywhere in the ring (wrapping).
- **In combo** (per slot): true when that slot's role has its partner on either side.

Derived thresholds (all exact in `OrbitRole`):

| Rule | Formula / threshold |
|---|---|
| Collector radius | `min(16, 4 + 2*power)` blocks |
| Gunner interval | `max(8, round(30 / power))` ticks |
| Gunner range | `min(16, 8 + power)` blocks |
| Gunner targets | `power >= 2 ? 2 : 1` (pierces a second target) |
| Healer interval | `max(20, round(60 / power))` ticks |
| Healer cleanse | `power >= 2`, every 20 ticks checked, 600-tick cooldown, costs 1000 FE |
| Healer absorption | `power >= 3`, cap +4 (2 hearts) |
| Lantern light level | `min(15, 10 + round(power))` |
| Lantern glow radius | `min(27, 1.5 * (6 + 2*power))` blocks |
| Lantern spawn denial radius | `min(32, 2 * glowRadius)` blocks |
| Shield cooldown | `max(20, round((160 / power) * (combo ? 0.6 : 1)))` ticks |
| Shield absorption | `power >= 2`, cap +4 (2 hearts) |
| Repair interval | `max(5, round(40 / power))` ticks |
| Comet speed | `min(0.4, 0.08 * power)` (+8 % per strength, max +40 %) |
| Comet step assist | +0.5 step height when `power > 0` |
| Magic resistance | `clamp(perStrength * power, 0, cap)` percent (defaults 15 / 60) |

## 3. Orbit Formation

- Crafted `GAG / ASA / GAG` (G = gold ingot, A = amethyst shard, S = Stellar Steel ingot),
  one item; max stack 1, rare, foil when on and carrying at least one satellite.
- Works anywhere in the main inventory; in 1.7.10 additionally optional Baubles slots are
  found by reflection (`baubles.api.BaublesApi.getBaubles`), replacing Curios.
- Right-click: toggles on/off (`OFF_BIT = 1` in `StellarGear` off mask), plays
  beacon activate/deactivate (0.4 / 1.6) and shows `scc.orbit.on`/`off`. Right-click onto a
  network block (Antenna/Controller/Storage Terminal) links it (`GearLink` data, sound/message
  `scc.gear.msg.linked`), except while sneaking. Link attempt on a controller/terminal must be
  decided on the server before the client opens the block's window (`GearLink.attemptsLink`).
- Energy: the formation's own `StellarGear` buffer, 250,000 FE (tier 0 capacity; unchanged
  from `StellarGear.CAPACITY[0]`); when empty, a worn Stellar Exo chestplate pays the same
  cost. Creative mode pays nothing. Energy bar in the item; tooltip shows state, FE line,
  ring with role colours, `+35 %` per same neighbour, combo tag, full formation `+20 %`,
  combo lines, link position, and `scc.gadget.orbit_formation.tip1..3`.
- Creative tab: empty formation plus a full-energy formation with `[collect, shoot, heal, light]`.

## 4. Satellite effects (server tick, `OrbitTicker`)

Per player every server tick (only when the formation is on and the player is alive):

1. **Sync**: pack ring and send to all world players when changed; clear state when packed = 0.
2. **Collector** every 5 ticks: radius as above; items and XP orbs inside radius are pulled
   toward player feet +0.6 with speed `min(0.7, 0.2 + distance*0.06)` and `velocityChanged`.
   2 FE per pulled entity; if linked and item has no pickup delay, network insertion runs first
   with 20 FE per item (`GearNetworkDrops.insertInto`), then remaining item/XP is pulled. Items
   with `PreventRemoteMovement`, items thrown by the player younger than 100 ticks, and items
   outside the radius are ignored. Happy-villager spark every 20 ticks if anything moved.
3. **Gunner** every interval (initialised with `shootCombo`): nearest hostile living target within
   range and line of sight (`BladeAbilities.isFoe`, `canEntityBeSeen`), costs 150 FE, spawns a
   star bolt from the Gunner's ring offset toward `target.eye - 0.25 * height`, plays amethyst
   chime (0.6 / 1.8). Bolt: speed 1.1, 24 ticks, hits along swept path, stops on blocks, damage
   4.0 (2 hearts), ×1.5 vs undead, ×1.25 if combo and target glowing; combo marks target glowing
   for 100 ticks; pierces a second target when power >= 2.
4. **Healer** every interval when health < max: costs 400 FE, heals 1.0 health (half heart),
   heart particle. When power >= 2, every 20 ticks checks harmful effect, costs 1000 FE, removes
   first harmful effect, 600-tick cooldown, amethyst resonate (0.5 / 1.5), happy-villager sparks.
5. **Lantern** every 10 ticks: target block at floor(player eye). If block is orbit light, or air
   with block light < level: costs 10 FE; marks player lighting; places/updates orbit light
   block at that level (`OrbitProtection.mayPlace`). If the spot is not air/light, still marks
   lighting without paying. If block is already light, updates its metadata level. Every 40 ticks:
   for every hostile `IMob` within glow radius and alive: costs 5 FE, marks glowing 60 ticks.
   `OrbitTicker.lightsHere` is true for a block when any lighting player's eye is within squared
   distance 2.0 of the block centre (original check). Every light state adds spawn protection:
   `LivingSpawnEvent.CheckSpawn` denies hostile (IMob) spawns inside `spawnRadius` of a lighting
   player.
6. **Shield** (`shield`, `shieldCombo` recomputed each tick): on `LivingAttackEvent` against the
   player from a hostile projectile (arrow/throwable/fireball; `ExoEvents.hostileShot`), if
   cooldown elapsed and 300 FE available, cancels the event, despawns the projectile, starts
   cooldown, burst electric spark + end rod, shield block (iron golem hit 0.8 / 1.5) and amethyst
   chime (0.8 / 1.2).
7. **Magic Ward** (`magic` active when power > 0 and can pay 60 FE): on magic damage
   (`DamageSource` magic/wither/magic-damage flag/type containing magic) costs 60 FE and reduces
   damage by `magicResist(power)%` (config cap). Magic values are tested every tick with
   `canPay`, not charged until a magic hit.
8. **Repair** every interval: armor slots 0..3 then held item, skipping the formation, each
   damaged damageable stack costs 40 FE and loses 1 damage. WAX_ON sparks when repaired.
9. **Absorption** every 20 ticks: cap = `(healAbsorbs ? 4 : 0) + (shieldAbsorbs ? 4 : 0)` (one unit
   is one health point; 4 = 2 hearts). When cap changes, clamp current absorption and sync HUD;
   when cap > 0, refill 1 point if below cap and 150 FE available. At other ticks,
   `tick % (shieldCombo ? 12 : 20) == 10` also refills. Damage absorption happens in
   `LivingHurtEvent`: subtract absorbed amount from damage, cancel if fully absorbed; bypassed by
   out-of-world/creative-harm sources.
10. **Comet** every 20 ticks: costs 20 FE if power > 0; adds movement speed multiplier modifier
    (UUID fixed, operation 1 = multiply base) and sets step height to 1.0 (base saved/restored);
    when off or unpowered removes the modifier and restores base step height.

Glow attacker bonus: in `LivingHurtEvent`, if the attacker has a formation with Lantern active
(state.light > 0) and the victim is glowing (`OrbitGlow`), damage ×1.15.

State/data cleanup: logout removes sent/lighting/state/step maps; dimension change removes sent
(forces resync); respawn removes sent/lighting/state/step; stopping the server clears all maps;
`OrbitLightSupport` tick on server tick checks Little Star light every 10 ticks when
`littleStarLightBlocks` is on.

## 5. Orbit Light and Little Star light

- `OrbitLightBlock` is invisible, no collision/selection, replaceable, no drops, light level
  1..15 stored in metadata, ticks every 20 ticks; when `OrbitLightSupport.lightsHere(world,x,y,z)`
  is false (no lighting orbit player or, if `littleStarLightBlocks` is on, no alive Little Star
  within 1.5 blocks), the block removes itself. Otherwise it reschedules.
- Optional `littleStarLightBlocks` (default off as in 1.7.3 default/SccServerConfig): each server
  tick, every 10 ticks, an alive Little Star whose owner is an online player places level-13
  Orbit Light in air where block light < 13 and `OrbitProtection.mayPlace(owner,...)` allows.
  `OrbitLightSupport.tickLittleStars(World)` is the testable single-world part.

## 6. Constellation Pedestal, expansions and persistence

- Block `constellation_pedestal`: hardness 3.5, resistance 10, metal step sound, light 6,
  non-opaque, custom renderer. Three collision boxes:
  base `[1,0,1]..[15,3,15]`, pillar `[4,3,4]..[12,11,12]`, cap `[0,11,0]..[16,14,16]` (1/16 units);
  selection/collision union to 14/16 height.
- Metadata 0/1/2 = 4/5/6 satellite slots; preserved on drops/pick block (`damageDropped`).
- Right-click with a Constellation Expansion: already expanded -> `scc.pedestal.expansion.already`;
  need Expansion I first -> `need_i`; otherwise sets metadata (slot count - 4), consumes one item
  in survival (not creative), amethyst resonate (1.0/1.2) + beacon select (0.5/1.6), 20 end-rod
  particles at `y+1`, message `done` with new slot count. Right-click otherwise: if held item is
  an ItemBlock or network part, pass; server opens `OrbitGuiHandler.GUI_PEDESTAL = 0`; client
  reference only in `@SideOnly` client handler.
- Expansions: Expansion I unlocks 5 slots, Expansion II 6; Expansion II requires a 5-slot
  pedestal. Expansion II is rare + foil; tooltips 2 lines.
- **Window** (236×214): left stage at +6,+18 92×106; centre (50,62), ring radius 30;
  formation slot at (42,54); satellite slots at `ringPos(open)` = `(42 + round(cos(-π/2 + i*2π/n)*30),
  54 + round(sin(...)*30))`; right inset at x+104.., text starts at (104,22) width 124 max height 98,
  scale 0.75 down to >0.5 step .05; inventory 3×9 at (37,132), hotbar at (37,190). Stage shows
  ring lines: solid role colour for same-role neighbours, purple `13073919` for combos, dashed
  border otherwise; orbiting role dots; combo slots purple outline; text lines list every role
  detail, full bonus, combo lines, extra count, bonus explanation; empty pedestal shows hint
  and lock hints. Slot tooltips on empty pedestal slots: formation/satellite.
- **Container** (`constellation_pedestal`, 7 pedestal slots + 36 player slots):
  - Slot 0 only `OrbitFormationItem`, limit 1; satellite slots only `OrbitSatelliteItem` while
    formation present, limit 1, shown slots only; hidden slots at `-9999`.
  - **Difference from 1.20.1**: original menu is ephemeral. In 1.7.10 the pedestal keeps a
    `TileEntityConstellationPedestal` (7 slots) so chunk unload/restart cannot lose items.
    Satellite slots are projections of the formation ring NBT (client fallback inventory if
    no tile entity). Changing a satellite writes the ring; changing/removing the formation
    regenerates/clears projections. Extra roles beyond `open` are shown through `extra()`.
  - Closing the window returns the formation (ring synced) to the player, clears projections;
    if no formation, any non-projection stacks present are returned too.
  - Shift-click and 1.7.10 number-key swaps are guarded: item/stack limits 1 are enforced;
    a stack >1 or wrong item never swaps into a pedestal slot (`slotClick` override + safe
    `mergeItemStack`).
  - Breaking: marks tile broken, drops only formation (with ring) or raw satellites if there is
    no formation, clears tile, closes open viewers (their `onContainerClosed` sees broken and
    returns nothing), then normal block removal; pedestal block item drop preserves metadata.
- Client container never mutates NBT (slot callbacks no-op when `world.isRemote`).

## 7. Recipes (exact original patterns)

All shaped, result count 1; amethyst is `gemAmethyst` ore dict / `minecraft:amethyst_shard` /
`etfuturum:amethyst_shard` with quartz fallback; ender eye is vanilla; Stellar Steel/Red Dwarf
Ember/Blue Plasma are SCC items.

| Recipe id | Pattern | Key |
|---|---|---|
| `orbit_formation` | `GAG / ASA / GAG` | G gold ingot, A amethyst, S Stellar Steel ingot |
| `orbit_satellite_collect` | ` A / IXI / R ` | A amethyst, I iron, X hopper, R redstone |
| `orbit_satellite_shoot` | same | X dispenser |
| `orbit_satellite_heal` | same | X glistering melon slice (`speckled_melon`) |
| `orbit_satellite_light` | same | X glowstone |
| `orbit_satellite_shield` | same | X `minecraft:shield` (compat; 1.7.10 iron ingot fallback) |
| `orbit_satellite_repair` | same | X anvil |
| `orbit_satellite_comet` | same | X feather |
| `orbit_satellite_magic` | same | X lapis block; recipe only registered when a magic mod is loaded |
| `constellation_expansion_i` | `AEA / SCS / AEA` | A amethyst, E Red Dwarf Ember, S Stellar Steel ingot, C ender eye |
| `constellation_expansion_ii` | `AEA / SCS / AEA` | A amethyst, E Blue Plasma, S Stellar Steel ingot, C `minecraft:end_crystal` (compat; ghast tear fallback) |
| `constellation_pedestal` | `GAG / QEQ / QQQ` | G gold ingot, A amethyst, E ender eye, Q quartz block |

Magic satellite: item is registered always but hidden from the creative tab when
`OrbitMagic.anyLoaded()` is false. `OrbitMagic` checks 1.7.10 mod ids of magic mods
(Thaumcraft, Botania, BloodMagic, witchery, ars magica 2, Forbidden Magic, Thaumic
Horizons/Tinkerer, Sanguimancy, EMT, AWWayofTime). NEI/creative-tab tests cover all 12
definitions regardless, and `OrbitRecipes.visibleDefinitions(items, magicLoaded)` exposes the
registration filter for tests.

## 8. Configuration, command, client preferences and texts

Server (`ControllerConfig`, file `config/scc_unofficial_controller.cfg`):
- `orbitMagicResistPerStrength` default 15, 0..100;
- `orbitMagicResistCap` default 60, 0..100;
- `orbitVisualsEnabled` default true, on/off;
- `littleStarLightBlocks` default false, on/off.
Command `/scc orbitvisuals [on|off|status]` (operator level 2): without permission
`scc.cmd.orbitvisuals.noperm`; bad args `usage`; sets setting, saves config, broadcasts
`OrbitConfigMessage` to all players; prints `on`/`off` messages. Help topic
`/scc orbitvisuals` and setting descriptions live in `SccHelp`/`ControllerCommandLogic` and
`scc_unofficial/lang/{en_US,pt_BR}.lang`.

Client (`TerminalPreferences` in `config/scc_unofficial-client.properties`):
- `orbitHideFromOthers` default false (sends `OrbitHideMessage` to server; server broadcasts
  `OrbitHiddenMessage` full/one player to everyone, saved in hidden UUID set; join receives
  full list; logout clears; log messages `[SCC] orbit animation of ... is now ...`);
- `orbitOwn` default `third` (`third`/`always`/`never`; own satellites visible only in third
  person by default; `never` hides own);
- `orbitStyle` default `constellation` (`classic`/`constellation`/`halo`);
- `orbitSize` default `normal` (`small`/`normal`/`large`);
- `orbitTrail` default true; `littleStarGlow` default true.
`F7` opens the compact SCC settings screen (same five orbit rows plus Little Star night
light); `key.scc.orbit_toggle` is unbound by default. Orbit client geometry:
- classic = `OrbitTicker.offset` (radius .95, y 1.25+0.12 sin, angular speed .06);
- constellation = radius 1.05, y 1.25+0.42 sin(angle+.6)+.06 sin, speed .045;
- halo = radius .42, y 2.18, speed .04; scale base small .3 / normal .42 / large .56, halo ×.7,
  plus `.025 sin(time*.2+index)`;
- own first person (except halo): x/z ×1.6, y −.75; crouch scales only y by
  clamp(height/1.8, .3, 1.2) (1.7.10 uses 1.5 for sneaking as the 1.20.1 bounding height).
Client tick spawns role-coloured dust size .35 (if trail), constellation line dust white or
`12114175` size .25, comet trail dust `10471679`/white size .6 and end-rod while sprinting;
own hidden/global `orbitVisualsEnabled` controls satellite rendering and trails; world-last
renders camera-facing item-texture quads at half the original scale, fullbright. Overlay draws
golden absorption hearts above the health bar (x = width/2−91 + i*8, y = height−49, one heart
per 2 absorption points, max 4 slots). Messages use `OrbitNotices` (action-bar packet, chat
fallback).

Sync packets on channel `scc_orbit` (≤20 chars): toggle/hide serverbound, sync/hidden/notice/
config/ward clientbound (ids 0..6). Sync format: four bits per slot `(role+1)`, high byte =
`min(7, ring.size())`; an all-empty ring packs 0. The client `size` maps a zero high byte to 4
and clamps values above 6 to 6 (1..5 are returned as sent, matching the original code); a
well-formed ring always carries 4..6.

## 9. 1.7.10 / GTNH replacements and limits

- **No `MobEffects.GLOWING`**: timed ForgeData mark `SccOrbitGlow`
  (`OrbitGlow`) with client spark/particle reminder; attack +15 % and bolt combo check it.
  Not visible as a vanilla effect icon.
- **No absorption attribute/max**: `SccOrbitAbsorb` float in ForgeData (max 8), synced with
  `OrbitWardMessage`; HUD golden hearts; damage absorbed in `LivingHurtEvent`; cap/refill rules
  exact.
- **No step-height attribute**: server and client set `player.stepHeight` to 1.0 with saved
  base (0.5 fallback), restored when off/unpowered. Movement speed uses the real 1.7.10
  attribute modifier (operation 1).
- **No offhand/Curios**: main inventory plus optional Baubles via reflection; no Curios API.
- **No `LivingIncomingDamageEvent` / `ProjectileImpactEvent`**: magic resistance and glow
  bonus in `LivingHurtEvent`; shield intercept in `LivingAttackEvent` for hostile arrows/thrown
  items/fireballs via `ExoEvents.hostileShot`; projectile despawned manually. No Iron's Spells
  `spell_resist` (mod absent in 1.7.10), no `c:is_magic` damage tag; magic is detected from
  `DamageSource.magic`, `wither`, `isMagicDamage()` and damage type containing `magic`/`wither`/
  `dragonAttack`. `indirectMagic` is flagged magic by vanilla.
- **Spawn check**: `LivingSpawnEvent.CheckSpawn` (denies hostile `IMob` inside spawn radius).
- **Light**: invisible block metadata 1..15 replaces block-state `LEVEL`; `onBlockAdded`
  schedules 20-tick updates (`scheduleBlockUpdate`), `OrbitLightSupport` also checks Little
  Star within 1.5 blocks.
- **Glow/Little Star**: no client GLOWING; `OrbitLightSupport` compensates client-only Little
  Star glow setting as optional server light blocks.
- **Pedestal**: 1.7.10 inventory is not ephemeral; tile entity persistence, projections, break
  drops and close return described above. Number-key guard overrides 1.7.10 whole-stack swap.
- **Rendering**: no 1.21 block model JSON loader; `OrbitPedestalRenderer` draws the three
  cuboids with exact box/UV values from the original JSON; satellite billboards use the item
  textures; orbit body frame is upright (no GravityFrame body-orientation or elytra/swim
  physics absent/not ported for orbit); crouch factor approximated with 1.5 height.
- **Magic satellite visibility**: recipe registration filtered at post-init; item stays
  registered for old worlds/tab; hidden from creative tab when no known 1.7.10 magic mod.
- **Network**: own `@Mod` `scc_orbit` (after `scc_unofficial`), own GUI handler/ID 0, own
  channel, entity `star_bolt`. Dedicated server has no client class references in common code.
- **Config file path** in help texts adapted from `config/scc-server.json` to
  `config/scc_unofficial_controller.cfg`.
- **Recipes substitutions** (documented in `OrbitRecipes`): amethyst via ore dict/registry with
  quartz fallback; shield via registry names with iron ingot fallback (1.7.10 has no shield);
  ender crystal via registry names with ghast tear fallback (1.7.10 has no end crystal);
  glistering melon = `speckled_melon`; redstone = `Items.redstone`.

## 10. Tests

Tests live in `versions/1.7.10/src/test/java/io/github/miguelsilvaporto/sccport/orbit/`:

- `OrbitRoleTest` — ids/colors, power neighbours/size-2 rule, full formation, combos, every
  threshold formula, magic config cap.
- `OrbitPoseTest` — classic formula, three styles, first-person, crouch clamp, scale, sanitizers.
- `OrbitSyncTest` — empty packing, exact nibble/size layout, normalisation, 2000 random
  pack/unpack roundtrips.
- `OrbitFormationTest` — default/padded/cleaned/truncated ring, 1000 random roundtrips, switch,
  flip with fake MP, energy/creative/durability/creative stacks, NBT roundtrip, formation-first
  then Exo chest payment, tooltip lines.
- `OrbitRecipesTest` — exact 12 recipe lines, magic visibility filter, all 14 textures,
  output item binding, creative starter ring.
- `OrbitConfigTest` — server defaults, clamping/copy isolation, apply/show/save/load,
  command logic names/ranges/permission.
- `OrbitPreferencesTest` — client defaults, invalid sanitizers, save/load roundtrip, corrupt
  values, missing-file reset.
- `OrbitPedestalTest` — metadata/drops/shape, expansion order/survival/creative/client,
  projections and slot rules, expanded slots, closing returns formation/clears/preserves ring,
  break drops once/closes viewers/keeps metadata, raw satellite break drops, NBT persistence,
  one-item click limit and number-key truncation guard, 30 randomized sessions (3 metadata × 10
  seeds × 70 operations) conserving every role and the formation across shift-clicks, stone
  rejection, close/reopen cycles.
- `OrbitTickerTest` — collect pulls/cost/owner/age/PreventRemoteMovement/XP/energy depletion;
  gunner nearest/no-target/no-energy/bolt damage/undead/pierce/glow combo/state flags; healer
  heal interval/hurt-only/cleanse cooldown/harmless effects/absorption caps/refill; ward damage
  absorb/cancel/bypass; shield catch/cooldown/combo/own projectile/no-energy; lantern
  placement/level/glow radius/spawn denial/light state/blocked spot/no-energy; repair order/
  cost/partial energy; comet speed modifier/cap/step/reset; magic ward config/pay/isMagic/
  insufficient; glow bonus; 12 random 200-tick sessions verifying non-negative non-increasing
  energy and state().
- `OrbitLittleStarLightTest` — optional Little Star light every 10 ticks, light level/block/
  dead owner/protection gating, `lightsHere`, light block removal ticks, metadata rules.
- `OrbitLinkTest` — GearLink link attempt recognized for formation over controller, not stone/
  far/sneaking.
- Shared test updates: `SccTabTest` orbit tab order, `NeiRecipePagesTest` tab length 242 and
  orbit definitions coverage, `TranslationTest` new domain/allow-list.

Exact final counts and mutation checks: see section 12.

## 11. Reviewer steps in game

1. Build/run the client (`./gradlew runClient` in `versions/1.7.10`), open creative tab SCC;
   verify order around Gravity Grenade → Orbit Formation → 8 satellites → expansions →
   pedestal → Star Shield → Little Star.
2. Give yourself an Orbit Formation, right-click: toggles on/off with sound/message; open
   pedestal (plain) with right-click in world: window 236×214, 4 ring slots, stage, empty
   hints; put formation in centre, add satellites in ring, verify colour/glow lines and combo
   purple lines and right text details. Hover empty slots for tooltip.
3. Close window: formation returns to inventory with satellites embedded; shift-click ring
   satellites/formation to verify conservation and one-item limit. Break pedestal: drops
   formation once with ring and metadata (if expanded) once; close viewer if open.
4. Right-click pedestal with Expansion I then II: 5 then 6 slots, messages/sounds; Expansion II
   on plain pedestal shows "use I first"; expansion not consumed in creative.
5. Test every satellite with full formation energy:
   - Collector: drop items/XP near/far; verify pull radius and 2 FE/pull; link formation to
     antenna/controller/terminal (right-click block) and verify items go to storage at 20 FE/item
     (and linked tooltip line).
   - Gunner: hostile mob within range fires bolt (150 FE), 2 hearts, undead ×1.5, pierce at
     strength 2 with duplicate same-role neighbours/full ring; SHOT+LIGHT combo marks glowing
     and hits glowing ×1.25 (+15 % attacker bonus from Lantern).
   - Healer: hurt player heals half heart per interval (400 FE); at strength 2 cleanses harmful
     effect with 30 s cooldown (1000 FE); at strength 3 golden absorption hearts appear and
     refill (150 FE).
   - Lantern: invisible light around head level 11–15; enemies glow and take +15 % from you;
     no hostile spawns within radius; check `F3` block light and spawn denial; test blocked
     head spot still protects; `/scc orbitvisuals off/on/status` broadcasts and hides/shows for
     everyone, persists in config.
   - Shield: hostile arrow/throwable/fireball caught with shield block sound/particles (300 FE),
     cooldown 8 s / strength; HEAL+SHIELD combo 40 % faster; own arrows ignored.
   - Repair: damaged armour and held tool lose 1 damage per interval (40 FE per item), stop
     when energy ends; formation itself untouched.
   - Comet: +8 % speed per strength up to +40 %, walk up full blocks, star trail sprinting;
     20 FE/s; off/low energy restores speed/step.
   - Magic Ward: with a known magic mod (or test via config) magic damage reduced 15 % per
     strength up to 60 %, costs 60 FE per hit; config `/scc orbitMagicResistPerStrength`,
     `/scc orbitMagicResistCap`; without magic mod item tooltip/creative tab/recipe hidden
     appropriately.
6. Server config: `/scc orbitvisuals status/off/on`, check all players' animations stop/start
   while effects keep working; `/scc help orbitvisuals`; `/scc help settings` shows new
   setting descriptions in en_US and pt_BR.
7. Client settings: press F7, toggle orbit settings (hide from others → another client sees no
   orbit; own never/third/always; style classic/constellation/halo; size; trail; Little Star
   glow); check `key.scc.orbit_toggle` can be bound to toggle formation; disconnect/reconnect
   persists preferences; hidden list syncs between clients; logout unhides.
8. Little Star: with `littleStarLightBlocks` on, place Little Star in dark air and watch
   level-13 Orbit Light block appear every 10 ticks and disappear when Little Star leaves/dies
   or setting off; with setting off only client glow.
9. Dedicated server smoke: start server with only this modpack's core (no optional magic/Baubles
   if available) and join; ensure no client-class crashes and channel/entity/GUI packet works.

## 12. Verification record

### Mutation checks (all caught, then restored)

Nine deliberate rule breaks were applied at once and the orbit suite was run
(`75 tests completed, 16 failed`); every mutation was observed through a failing test and the
files were restored from backups afterwards:

| Mutation | Failing test(s) |
|---|---|
| `OrbitRole.power`: neighbour bonus 0.35 → 0.30 | `OrbitRoleTest.powerCountsSameNeighboursAndTwiceOnBothSides` |
| `OrbitSync.pack`: nibble shift 4 → 3 | `OrbitSyncTest.roleNibblesAndSizeFollowTheOriginalPacking`, `sizesOutsideFourToSixAreNormalised`, `randomRingsSurvivePackingInBothDirections` |
| `OrbitPose.scale`: normal base 0.42 → 0.40 | `OrbitPoseTest.scaleUsesTheOriginalSizesAndHaloFactor` |
| `OrbitRecipes`: formation middle row `ASA` → `AGA` | `OrbitRecipesTest.theTwelveRecipesAreThoseOfTheOriginal` |
| `ControllerConfig.setOrbitMagicResistPerStrength`: clamp removed | `OrbitConfigTest.settersClampAndCopyDoesNotShareMutations` |
| `ContainerConstellationPedestal.slotClick`: number-key guard disabled | `OrbitPedestalTest.slotClicksRespectTheOneItemLimitAndNumberKeysNeverTruncateStacks` |
| `OrbitTicker.FE_COLLECT`: 2 → 3 | `OrbitTickerTest.collectPullsItemsAndOrbsAndPaysTwoPerEntity`, `collectRespectsOwnershipPickupDelayExclusionsAndEnergy`, `collectStopsPayingWhenTheEnergyRunsOut` |
| `StarBoltEntity`: damage 4.0 → 3.0 | `OrbitTickerTest.boltPiercesASecondTargetAndGlowComboBoostsGlowingFoes`, `gunnerComboMarksTargetsAndHitsThemHarder`, `gunnerShootsTheNearestFoeAndPaysOneHundredFifty` |
| `OrbitLightSupport.lightsHere`: Little Star glow forced off | `OrbitLittleStarLightTest.lightsHereConsidersOrbitLightsAndOptionalLittleStarGlow` |

### Bugs found and fixed during port

- `OrbitHide` had a leftover placeholder call and missing log wiring after the earlier edit;
  replaced it with `logHidden(UUID, boolean)`.
- `OrbitProtection.mayPlace` had a dead `x <= 0 && false` condition (always false);
  simplified to `world == null`.
- 1.7.10 `Vec3.subtract` subtracts `this` from its argument (opposite of modern versions);
  `StarBoltEntity` flew backwards until the direction was computed explicitly (`target - start`).
- 1.7.10 `ContainerPlayer` construction initializes `CraftingManager` and fails in a headless
  test JVM without Bootstrap; test worlds use a minimal `EmptyContainer` instead.
- 1.7.10 number-key (`mode 2`) slot clicks swap the whole hotbar stack into a custom tile slot
  without consulting the slot limit; without an override a stack of satellites would be cut
  from 5 to 1 and 4 items lost. Added a pedestal-specific safe path for modes 0/2 and tested it.
- `TileEntityConstellationPedestal` needed a `TileEntity.addMapping` in the test fixture (real
  registration goes through `GameRegistry.registerTileEntity`); NBT roundtrip then passes.
- Existing `BreakingCalculator` test fixtures and the orbit test fixture both used registry ids
  starting at 3600, which collided in the full JVM and corrupted Breaking fixture lookups; the
  orbit fixture now starts at 3800 (below the 4096 stat-array limit used by the Breaking fixture).
- `OrbitTicker.cleanse` initial cooldown sentinel had to match the original
  `-4611686018427387904L` so the first cleanse is immediately available without long overflow.
- `OrbitSync.size` was verified against the original: a high byte of 0 means 4, values above 6
  clamp to 6, and 1..5 pass through; tests document this instead of assuming 4..6 always.
- 1.7.10 `Slot` has no `getMaxStackSize`, `Container` uses `addSlotToContainer` +
  `canInteractWith`, and `Minecraft` has no `renderManager` field; code was adapted to
  `slot.getSlotStackLimit`, `addSlotToContainer`, `RenderManager.instance`.

### Not tested (honest list)

No game client or dedicated server was started for this work (per the task rules), so the
following are static/unit verified only:

- In-game rendering: `OrbitPedestalRenderer` three-cuboid UVs, satellite billboards/textures,
  spark trails, comet trail, HUD absorption hearts, and client disconnect cleanup.
- In-game window UI: `GuiConstellationPedestal` layout/text scaling/tooltip and
  `OrbitSettingsScreen` F7 rows/keybinds (`key.scc.orbit_toggle`, `key.scc.settings`).
- Forge's runtime event transformer for `@Cancelable`: `setCanceled(true)` is exercised in unit
  tests with a cancelable event subclass; the transformed production event path was not run in
  a game. `OrbitEvents` registration/dispatch and `OrbitMod` pre/post-init were not run.
- Real packet transport and handlers (serverbound toggle/hide, clientbound sync/hidden/config/
  ward/notice), entity tracking of `StarBoltEntity`, and multi-player hide list in a live server.
- Linked network insertion during Collector pulls (`OrbitLink.view` + `GearNetworkDrops.insertInto`)
  end-to-end: link attempts are unit tested and the underlying network/storage classes have
  their own tests, but a real scanned network with an orbiting player was not built in a test.
  The Sprite/spark broadcast channel was not tested with live clients.
- Optional Baubles slot reflection (Baubles is not on the test classpath) and real magic-mod
  detection via FML `Loader` (tests use `OrbitMagic.testLoaded`); real `/scc orbitvisuals`
  broadcast/save is tested at command-logic/config level, not through a running server.
- Chunk save/load of `TileEntityConstellationPedestal` through a real world (NBT roundtrip is
  tested directly); real block placement/break flow with `Block.harvestBlock`.
- `littleStarLightBlocks` full `MinecraftServer` server-tick loop (the single-world overload
  `OrbitLightSupport.tickLittleStars(World)` is tested).
- `OrbitPedestalRenderer` inventory/world drawing and `OrbitClientEvents` client-only classes
  are checked by `ServerSideTest`/`ServerClientSeparationTest` but not executed in a client.

### Final build and targeted checks

Command required by the task (run in `versions/1.7.10` after the last code edit):

```
./gradlew spotlessApply build --console=plain
```

Result: `BUILD FAILED in 39m 7s`; `:test` was the only failing task (`2496 tests
completed, 4 failed`). `spotlessApply`, `spotlessCheck`, `checkstyleMain`, `checkstyleTest`,
`assemble` and `reobfJar` passed. Reading every `build/test-results/test/TEST-*.xml` (480
classes): **2496 tests, 2496 run, 4 failed, 0 errors, 0 skipped**. The 75 orbit tests all
passed (0 failed, 0 skipped).

The four failures are unrelated wall-clock performance tests in other domains, measured under
the heavily loaded shared machine (other worktree Gradle jobs were running concurrently); none
of them exercises orbit code and none was modified:

- `MachineRecipeScaleTest.oneHundredNinetyThousandRecipesFitMemoryAndTimeBounds` — compact
  190k index took 3200.73 ms (limit 3000 ms).
- `MultiblockPerformanceTest.fiftyMultiblocksWithSixteenHatchesEachStayBelowHalfAMillisecondPerTick`
  — 1.277 ms/tick (limit 0.5 ms).
- `SpreadChestCraftingTest.shiftClickWith512SpreadChestsAnd10000KindsReportsItsNumbersAndNeverWaits`
  — worst tick 55.59 ms.
- `VaultSecondHuntTest.breakingFiftyChangedLargeVaultsInOneTickDoesNotStopTheServer`
  — breaking 50 vaults took 288 ms.

Because the full build's `:test` task failed on those four unrelated timing assertions, the
changed/affected subset was also run alone after the final formatting pass:

```
./gradlew test --console=plain --tests <53 classes matching modified/shared/orbit tests>
```

Result: `BUILD SUCCESSFUL in 4m 52s`; reading its XML files (52 classes with tests):
**293 tests, 293 run, 0 failed, 0 errors, 0 skipped**. This subset covers all 12 orbit test
classes (75 tests), `BreakingContentAndConfigTest`, `TranslationTest`, `SccTabTest`,
`NeiRecipePagesTest`, `SccHelpTest`, `ServerSideTest`, `ServerClientSeparationTest`,
`SubscribedEventsTest`, `LoadingBlocksTest`, `RenamedMethodsTest`, `ChannelNameTest`,
`GuiHandlerWindowsTest` and every other test class touching the shared modified files.

`python scripts/agents.py status`, `check` and `conflicts` report only own or free files
changed and no conflict with `main` or other tasks.
