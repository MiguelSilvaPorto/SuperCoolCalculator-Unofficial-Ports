# Sounds of tools, armour and network — Super Cool Calculator 1.7.3 study

Read-only sources: decompiled 1.7.3 code `de/scc/calculator/...` and assets `x/assets/scc/...`
(MIT, XxRonaldxX; see `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`). Port target:
Minecraft 1.7.10 / Forge in `versions/1.7.10`.

This study lists every sound of the original: its own `SccSounds`/`Cosmos` events and every
`SoundEvents.*` call in features that exist in the port or are listed only. "Port today" is what
the 1.7.10 worktree plays after this task. "Must play" is the original rule. Features not ported
yet are marked **listed only**; no sound was invented for them.

## How the original plays sound

* Own events are registered under namespace `scc` (`SccSounds.java`, `Cosmos.java`) with
  `SoundEvent.createVariableRangeEvent`; world calls use `Level.playSound`, `SccSounds.at` (server
  `playSound(null, pos, ..., SoundSource.BLOCKS)`), `SccSounds.toPlayer` (`playNotifySound`, targeted
  player) and `SccSounds.toPlayerThrottled` (per-player 5 game-tick gap).
* UI sounds use `SimpleSoundInstance.forUI(event, pitch, volume)`. **The first float after the event
  is pitch, the second is volume** (`SccSoundGate.ui(holder, volume, pitch)` swaps them back before
  calling `forUI(..., pitch, volume)`). `ModuleSounds` calls `forUI` directly, so its first float is
  pitch and its second is volume; the port stores them in normal volume/pitch order.
* `SccSoundGate.onPlaySound` filters every sound whose namespace is `scc`:
  `sounds == false` silences it; `isMuted(path)` silences it; `starSounds == false` silences star
  sounds (`forge_*`, `harvester_*`, `lens_insert`). Preview while hovering a setting bypasses the
  gate once. `sounds=true`, `starSounds=true`, `jobSound=true`, `jobSoundVolume=0.6`,
  `gearChargeWarning=true`, `networkHum=false` are the original defaults (`SccConfig.java`).
* 1.21 sound entries can carry `volume`/`pitch` modifiers in `sounds.json`; the only original entry
  with them is `wormhole_jump`, which reuses `forge_collapse.ogg` with entry pitch 1.7 and
  volume 0.8 (multiplied with the call values; feature not ported).
* 1.7.10 has no sound categories in `World.playSoundEffect`/`playSoundAtEntity`; the client
  `SoundManager` picks the category from `sounds.json`/`SoundCategory` absent, so the tables below
  keep the original category for reference.

## 1. Original own sound events (25)

All 25 are in `x/assets/scc/sounds.json`. Five were missing from the port but their features
already existed: `network_hum`, `job_done`, `job_stuck`, `wireless_link`, `drill_whir`. Five belong
to features not ported yet and are listed only: `wormhole_jump`, `meteor_flyby`, `meteor_impact`,
`meteor_catch`, `gravity_lift`.

| Event | Where / when (original call) | Volume | Pitch | Category | Who hears | Loop | Setting / gate | Port today | Must play |
|---|---|---|---|---|---|---|---|---|---|
| `network_hum` | `client/NetworkHum.java`: client loop for each active `CalculatorControllerBlockEntity` within 16 blocks (distSqr <= 256); scans 3x3 chunks around player every 20 ticks, starts at most 3, state active via `NetworkBlockEntity.ACTIVE` block property. Loop follows block, stops when block inactive/broken, chunk unloaded, player > 24 blocks (distSqr > 576), world left, or setting off | 0.7 | 1.0 | BLOCKS | Nearby clients, linear attenuation, positional at block center | Yes (`looping=true`, `delay=0`) | `sounds`, `networkHum` (default **false**), `mutedSounds` | **Now**: `scc_unofficial:network_hum` copied from original; `terminal/client/NetworkHum` + `LoopSound`; controller active mirrored to block metadata `META_ACTIVE`; packetless client loop; `TerminalPreferences` settings; stops on break/unload/leave/setting off | Play once per source as described |
| `order_placed` | `client/screen/OrderClient.java`, `OrderListScreen.java`, `IngredientChoices.java`: after placing an order; `uiThrottled(..., 150 ms)` | 0.6 | 1.0 | UI (forUI) | Local player only | No | `sounds`, `mutedSounds` | Already ported: `order/client/OrderSounds.orderPlaced()` uses `scc_unofficial:order_placed` 0.6/1.0, 150 ms gap, shared `SccSounds` gate; called from `OrderClientState` | Play on order placed, 150 ms max one |
| `job_done` | `client/screen/JobSounds.ended(true, reason)`: job ends successfully; server triggers in processing/crafter jobs | `clamp(jobSoundVolume)`, default 0.6 | 1.0 | UI `toPlayer`/notify | The ordering player | No | `jobSound`, `jobSoundVolume` (0.6 default), 500 ms shared gap, `sounds`, `mutedSounds`; cancelled/failed never plays job_done | **Now**: `scc_unofficial:job_done` copied; server `ServerSounds.jobEnded` sends at player (S29) from `ProcessingOrders`/`TileEntityCalculationCrafter`; client `SccSoundGate` + `JobSounds.packetVolume` applies jobSound/volume/muted/500 ms gap | Play to owning player once per finished job |
| `job_stuck` | `JobSounds.ended(false, reason)`: job fails/stuck; silent only when `reason == "cancelled"` | `clamp(jobSoundVolume)`, default 0.6 | 1.0 | UI notify | Ordering player | No | same as `job_done` | **Now**: copied; server sends from `ProcessingOrders` FAILED/`TileEntityCalculationCrafter` transition into failed; cancel skipped by `SoundRules.jobShouldSound`; client gate as above | Play on failure, silent on cancel, 500 ms shared gap with job_done |
| `terminal_open` | `client/screen/NetworkTerminalScreen` on opening the terminal (`SccSoundGate.ui`) | 0.55 | 1.0 | UI | Local player | No | `sounds`, `mutedSounds` | Already ported (`TerminalSounds`/`TerminalClicks`/GUI handler uses `scc_unofficial:terminal_open`) | Play once on open |
| `terminal_close` | `client/screen/NetworkTerminalScreen` on closing the terminal | 0.5 | 1.0 | UI | Local player | No | `sounds`, `mutedSounds` | Already ported | Play once on close |
| `ui_click` | `client/screen/SccButton`, `CalculatorScreen`: every SCC button/click (`ui` 0.7/1.0); `MonitorSlotGesture`: monitor slot click 0.45 / 1.0 or 1.3; `SettingsCardItem`: copy 0.5/1.5, paste 0.5/0.95; `StorageMonitorBlock`: 0.45/1.5 or item_stored 0.45/1.2/1.0; `PlanetariumMenu` 0.4/1.6 (**listed only**) | 0.7 (or 0.45/0.5/0.4) | 1.0 (or 1.3/1.5/0.95/1.6) | UI at block (server `SccSounds.at`) / UI forUI | Nearby for `at`, local for forUI | No | `sounds`, `mutedSounds` | Already ported; this task switched generic `client/SccButton` and `parts/ItemSettingsCard` from vanilla stand-ins to `scc_unofficial:ui_click` with the original pitches, so settings gate applies | Play at original pitch/volume |
| `item_stored` | `TerminalMenu`, `TerminalItemPayload`, `WirelessAccess`: item stored into network; `toPlayerThrottled(..., 5)` | 0.5 (StorageMonitor 0.45) | 1.0 (StorageMonitor 1.2 or 1.0 for click toggle) | notify (server) | Acting player | No | 5 game-tick per-player throttle; `sounds`, `mutedSounds` | Already ported | Play to actor, throttled 5 ticks |
| `item_taken` | `TerminalMenu`, `TerminalItemPayload`: item taken from network; throttled 5 | 0.5 | 1.0 | notify (server) | Acting player | No | 5-tick throttle; `sounds`, `mutedSounds` | Already ported | Play to actor, throttled 5 ticks |
| `wireless_link` | `NetworkAntennaBlock` on terminal link (0.7/1.0 at antenna), `NetworkAntennaMenu` link button (0.7/1.0 at antenna); `WormholeRemoteItem` 0.7/0.8 (**listed only**) | 0.7 | 1.0 | BLOCKS (server at block) | Nearby players | No | `sounds`, `mutedSounds` | **Now**: `scc_unofficial:wireless_link` copied; `terminal/BlockNetworkAntenna` plays at block center on terminal link; wormhole remote not ported | Play at antenna when terminal links |
| `forge_charge` | `StarForgeBlockEntity` forming/charge 0.8/0.6, 1.0/0.6, 1.0/0.5 (varies); laser cycle 0.7/0.85+tier step*0.3; `SkyHarvesterBlockEntity` 0.8/pitch; `StellarCradleBlockEntity` 1.0/0.5, 0.8/0.7, 1.2/0.6, 1.0/0.5, 0.7/0.8; `SkyHarvesterCore` forming 0.8/0.55 (size>1) or 0.8/0.8 (small) | 0.7–1.2 | 0.5–0.9+tier step*0.3 | BLOCKS (`SccSounds.at`) | Nearby players | No | `starSounds`, `sounds`, `mutedSounds` | Event/file ported; port Star Forge/sky core uses `ForgeSounds.play` (`scc_unofficial:forge_charge`) with same values where those features exist; Stellar Cradle not ported (**listed only**) | Play as original for ported forge/harvester features; gate by starSounds |
| `forge_laser` | `StarForgeBlockEntity` 0.8/0.9+tier step*0.3; `StellarCradleBlockEntity` 0.9/0.8, 1.0/0.6 | 0.8–1.0 | 0.6–0.9+step*0.3 | BLOCKS | Nearby | No | `starSounds`, `sounds`, `mutedSounds` | Event/file ported; Star Forge port (`SkyHarvesterCore`/`ForgeSounds`) has event; full Star Forge laser loop not ported (**listed only**) | Play when laser fires |
| `forge_complete` | `StarForgeBlockEntity` 0.8/0.55, 0.9/0.9+step*0.3; `StellarCradleBlockEntity` 0.8/0.45, 1.0/0.6+ordinal*0.1, 0.8/0.5; `SkyHarvesterBlockEntity` 0.7/0.5 | 0.7–1.0 | 0.45–0.9+step*0.3 | BLOCKS | Nearby | No | `starSounds`, `sounds`, `mutedSounds` | Event/file ported; `SkyHarvesterCore` forming great harvester plays `forge_complete` 0.7/0.5 through `ForgeSounds`; bug fixed in this task where sky adapter sent `scc_sky:forge_complete` (nonexistent) instead of `scc_unofficial:forge_complete` | Play when forging finishes |
| `forge_supernova` | `StarForgeBlockEntity` 1.2/1.0; `StellarCradleBlockEntity` 1.4/0.9 | 1.2–1.4 | 0.9–1.0 | BLOCKS | Nearby | No | `starSounds`, `sounds`, `mutedSounds` | Event/file ported; Stellar Cradle not ported (**listed only**) | Play on supernova event |
| `forge_collapse` | `StarForgeBlockEntity` 1.2/1.0; `StellarCradleBlockEntity` 1.4/0.85, 0.35/1.9, 0.8/1.4, 1.2/0.7 | 0.35–1.4 | 0.7–1.9 | BLOCKS | Nearby | No | `starSounds`, `sounds`, `mutedSounds` | Event/file ported; Star Forge collapse event exists in `ForgeSounds`; full forge/cradle not ported (**listed only** for those callers) | Play on collapse/collapse warnings |
| `harvester_beam` | `HarvesterClient.Hum` loop for a Sky Harvester with beams (`beams()!=0`), at `pos + (0.5, lensY, 0.5)`, volume `0.12 + 0.06 * bitCount(beams)`, stops when block removed, beams 0 or level changes; only within 64 blocks (distSqr <= 4096); `starSounds` + `sounds` | 0.12 + 0.06 per lit beam | 1.0 | BLOCKS | Nearby client, positional | Yes | `sounds`, `starSounds`, `mutedSounds` | Event/file ported; port `sky/client/SkyHarvesterRenderer.playHum` currently plays **one shot every 18 ticks** (throttled) instead of a `LoopSound`; documented difference, not part of the five missing events | Play as a loop following the harvester, volume updating with beams |
| `harvester_pulse` | `SkyHarvesterBlockEntity` pulsing objects (great harvester branch): at sky check 0.35/1.0; `StellarCradleBlockEntity` 0.35/1.4 | 0.35 | 1.0 or 1.4 | BLOCKS | Nearby | No | `starSounds`, `sounds`, `mutedSounds` | Ported in `SkyHarvesterCore` 0.35/1.0 at `y+masts()+1.5`; cradle listed only | Play on pulse |
| `harvester_collect` | `SkyHarvesterBlockEntity` when an item is collected: 0.5 / `0.8 + ordinal*0.12` at sky check | 0.5 | 0.8 + ordinal*0.12 | BLOCKS | Nearby | No | `starSounds`, `sounds`, `mutedSounds` | Ported in `SkyHarvesterCore` 0.5 / `0.8 + ordinal*0.12` | Play on collect |
| `lens_insert` | `SkyHarvesterMenu` inserting a lens into a Sky Harvester: `SccSounds.toPlayer(player, LENS_INSERT, 0.8, 1.0)` | 0.8 | 1.0 | BLOCKS to player | Inserting player | No | `starSounds`, `sounds`, `mutedSounds` | Event/file ported; `TileEntitySkyHarvester.setInventorySlotContents` plays at block center; this task corrected volume 0.6 to original 0.8 (broadcast vs targeted remains) | Play 0.8/1.0 when a lens is inserted |
| `wormhole_jump` | `WormholePortalEntity` local 0.9/0.7 to traveller; `WormholeTravel` 0.8/1.0 or 1.25 world; entry modifiers pitch 1.7 volume 0.8 | call*0.8 | call*1.7 | BLOCKS / local | Nearby or traveller | No | `sounds`, `mutedSounds` | **Listed only** (wormhole feature not ported); no event/file in port | Play when wormhole feature is ported |
| `meteor_flyby` | `cosmos/Meteors`: flying meteor sound at meteor pos (volume/pitch in `Meteors.java:235`, ambient) | listed only: see call | listed only | AMBIENT/PLAYERS | Nearby | No | `sounds`, `mutedSounds` | **Listed only** (meteor feature not ported) | Play when meteor feature is ported |
| `meteor_impact` | `cosmos/Meteors` impact `playSound(..., 4.0F, 0.9F)` at impact pos | 4.0 | 0.9 | BLOCKS | Nearby | No | `sounds`, `mutedSounds` | **Listed only** | Play on impact when feature ported |
| `meteor_catch` | `cosmos/Meteors` catch `playSound(..., 2.0F, 1.0F)` above block | 2.0 | 1.0 | BLOCKS | Nearby | No | `sounds`, `mutedSounds` | **Listed only** | Play on catch when feature ported |
| `gravity_lift` | `cosmos/GravityLift` riding lift `playSound(..., 0.8F, rideUp ? 1.15F : 0.85F)` at player | 0.8 | 1.15 or 0.85 | BLOCKS | Nearby | No | `sounds`, `mutedSounds` | **Listed only** (gravity lift feature not ported) | Play when lift feature is ported |
| `drill_whir` | `client/gear/GearLook.DrillLoop`: loop for a `StellarDrillItem` being used (main hand, spin speed > 0), at entity `(x, y+1, z)`; starts 0.01/0.5 then volume `0.08+0.5*f`, pitch `0.55+0.55*f+0.15*heat`, `f = speed/0.025`; starts within 24 blocks; stops when speed <= 0, entity removed, item put away; task also requires stop on setting off | 0.01 start, then 0.08–0.58 | 0.5 start, then 0.55–1.25 | PLAYERS | Nearby clients, positional | Yes | `sounds` (port also stops on setting off; original loop relied on client tick clearing), `mutedSounds` | **Now**: `scc_unofficial:drill_whir` copied; `GearLook` starts one `LoopSound` per spinning entity, `LoopRules` holds start/stop/volume/pitch rules, follows entity; `ItemModelClient` spin no longer owns loop state | Play loop while drill spins, once per entity, stop immediately on put away/unload/leave/setting off |

## 2. Vanilla `SoundEvents.*` calls in the original

Every original `SoundEvents.*` reference is in the table below (`SoundEvents.AMETHYST_BLOCK_RESONATE` etc.);
unported features are marked **listed only**. Where a call is repeated with different values each
variant is shown. 1.7.10 mapping is in section 3; original unmapped keys are listed in the
original column. All these vanilla calls are one-shot (**loop: no**) and, because their namespace is
`minecraft` (not `scc`), the original `SccSoundGate` did not apply `sounds`, `starSounds` or
`mutedSounds` to them; the port's `scc_fx` replacements behave the same way. Category and who-hears
are per row.

### 2.1 Ported gear, tools, armour, star anvil, forge and network features

| Original file / call site | Event | Volume | Pitch | Category | Who hears | When | Port today | Must play |
|---|---|---|---|---|---|---|---|---|
| `gear/BladeAbilities` flash | `AMETHYST_BLOCK_RESONATE` + `FIREWORK_ROCKET_TWINKLE` | 1.2 / 0.8 | 1.8 / 1.4 | PLAYERS | Players near player | On flash teleport/blink activation | `SoundCues.BLADE_FLASH_RESONATE/TWINKLE` via `ServerSounds.playAtEntity`; mapped to `scc_fx:amethyst_resonate` + `fireworks.twinkle` | 2 sounds, same moment |
| `gear/BladeAbilities` plasma sickle spin | `PLAYER_ATTACK_SWEEP` + `BEACON_POWER_SELECT` | 1.0 / 0.5 | 0.6 / 2.0 | PLAYERS | Nearby | On sickle sweep cast | `BLADE_SICKLE_SWEEP/BEACON` (`random.successful_hit` + `scc_fx:beacon_select`) | 2 sounds |
| `gear/BladeAbilities` gravity slam | `MACE_SMASH_GROUND_HEAVY` | 1.0 | 0.7 | PLAYERS | Nearby | On gravity slam landing | `BLADE_GRAVITY_SMASH` (`scc_fx:smash_ground`) | 1 sound |
| `gear/BladeAbilities` time stop | `BELL_RESONATE` + `BEACON_DEACTIVATE` | 1.5 / 1.0 | 0.5 / 0.6 | PLAYERS | Nearby | Time stop activate + deactivate | `BLADE_TIMESTOP_BELL/DEACTIVATE` (`scc_fx:bell_resonate` + `scc_fx:beacon_deactivate`) | 2 sounds |
| `gear/BowAbilities` fire/bolt shot | `BEACON_POWER_SELECT` | 0.5 bolt / 0.25 normal | 1.6 bolt / 2.0 normal | PLAYERS | Nearby | On firing a plasma/ember/star shot | `BOW_FIRE_BOLT/NORMAL` via `playAtEntity` | 1 sound with branch values |
| `gear/BowAbilities` gravity pulse | `MACE_SMASH_GROUND_HEAVY` | 0.8 | 0.8 | PLAYERS | Nearby | On gravity arrow pulse impact | `BOW_GRAVITY_SMASH` | 1 sound |
| `gear/ExoEvents` shield recharge | `BEACON_POWER_SELECT` | 0.25 | 1.8 | PLAYERS | Nearby | Each shield point recharged (server) | `EXO_RECHARGE_BEACON` via `ServerSounds.playAtEntity` | 1 sound per recharge tick |
| `gear/ExoEvents` shield flash | `SHIELD_BLOCK` + `BEACON_DEACTIVATE` | 0.8 / 0.4 | 1.4 / 2.0 | PLAYERS | Nearby | When Exo shield absorbs/flashes | `EXO_FLASH_BLOCK/DEACTIVATE` (`mob.irongolem.hit` + `scc_fx:beacon_deactivate`) | 2 sounds |
| `gear/ExoEvents` swallow/horizon | `ENDERMAN_TELEPORT` | 0.35 | 0.5 | PLAYERS | Nearby | When Exo armour swallows a hostile projectile | `EXO_SWALLOW_TELEPORT` (`mob.endermen.portal`) at swallow point | 1 sound |
| `gear/ExoEvents` wings boost | `FIREWORK_ROCKET_LAUNCH` | 0.6 | 0.7 + level*0.15 | PLAYERS | Nearby | Once when starting/continuing a boost streak (energy spent every tick, sound only on transition into boost) | `SoundCues.wingsBoost(level)` via `ServerSounds`; port triggers on flying with Exo wings analog (see section 6) | 1 sound per boost streak |
| `gear/GearEvents` vein finish | `RESPAWN_ANCHOR_DEPLETE` | 0.7 | 0.6 | PLAYERS | Nearby | When drill vein mining breaks at least one block | `GEAR_VEIN_DEPLETE` at vein origin center after breaks (port removed extra orb sound not in original) | 1 sound |
| `gear/GearLook` drill whir | own `DRILL_WHIR` (loop) | 0.01 start then 0.08+0.5f | 0.5 start then 0.55+0.55f+0.15heat | PLAYERS | Nearby | While drill spins | see own table; implemented | 1 loop/source |
| `gear/ModuleActionPayload` install | `BEACON_POWER_SELECT` + `SMITHING_TABLE_USE` | 0.5 / 0.4 | 1.6 / 1.4 | PLAYERS | Acting player + nearby | Server module install from gear screen | `ModuleActionMessage.apply` plays `MODULE_ACTION_INSTALL_BEACON/TABLE` at player | 2 sounds |
| `gear/ModuleActionPayload` remove | `BEACON_DEACTIVATE` | 0.4 | 1.6 | PLAYERS | Acting player + nearby | Server module remove | `ModuleActionMessage.apply` plays `MODULE_ACTION_REMOVE_BEACON`; direct item use also plays in `StellarModuleItem` | 1 sound |
| `gear/ModuleEvents` crit | `PLAYER_ATTACK_CRIT` | 1.0 | 1.0 | PLAYERS | Nearby | On a critical hit proc | `MODULE_CRIT_HIT` (`random.successful_hit`) at target | 1 sound |
| `gear/PlasmaSickleEntity` bounce hit | `AMETHYST_CLUSTER_BREAK` plus `TRIDENT_HIT` | 1.0 / 0.6 | `min(2,1+0.18*bounces)` / 1.4 | PLAYERS | Nearby | On each sickle strike/bounce | `SoundCues.sickleHit(bounces)` (`scc_fx:amethyst_cluster_break`) + `SICKLE_HIT_TRIDENT` (`random.successful_hit`) | 2 sounds per bounce |
| `gear/PlasmaSickleEntity` vanish | `FIRE_EXTINGUISH` | 0.35 | 1.8 | PLAYERS | Nearby | When sickle projectile vanishes | `SICKLE_VANISH_FIZZ` (`random.fizz`) | 1 sound |
| `gear/ShieldEvents` reflect | `SHIELD_BLOCK` + `AMETHYST_BLOCK_CHIME` | 1.0 / 1.0 | 1.2 / 1.6 | PLAYERS | Nearby | When star shield reflects a shot | `SHIELD_REFLECT_BLOCK/CHIME` | 2 sounds |
| `gear/ShieldEvents` nova | `BEACON_POWER_SELECT` | 0.7 | 1.9 | PLAYERS | Nearby | On shield nova | `SHIELD_NOVA_BEACON` | 1 sound |
| `gear/StarArrowEntity` bolt hit | `AMETHYST_BLOCK_HIT` | 0.8 | 1.6 | PLAYERS (entity sound) | Nearby | Each entity hit by a plasma bolt | `ARROW_BOLT_HIT` (`scc_fx:amethyst_hit`) inside `hurt` path | 1 sound per bolt hit |
| `gear/StarArrowEntity` normal entity hit | inherited `AbstractArrow` uses overridden default hit-ground event = `AMETHYST_BLOCK_HIT` | 1.0 | `1.2/(rand*0.2+0.9)` | PLAYERS | Nearby | Non-bolt star arrow hits entity | `SoundCues.starArrowEntityHit(rand.nextFloat())` target `scc_fx:amethyst_hit` (corrected from ARROW_HIT stand-in) | 1 sound per hit |
| `gear/StarArrowEntity` block ground hit | overridden default hit-ground event = `AMETHYST_BLOCK_HIT` | 1.0 | `1.2/(rand*0.2+0.9)` | PLAYERS | Nearby | Arrow hits ground/block | `SoundCues.starArrowGroundHit(rand.nextFloat())` | 1 sound |
| `gear/StellarBladeItem` charge | `AMETHYST_BLOCK_CHIME` (client `onUseTick`, at exact charge tick) | 1.0 | 0.6 | PLAYERS (player sound) | Local player | When blade charge reaches 20 ticks | `FxSounds.playUi(BLADE_CHARGE_CHIME)` | 1 sound at charge tick |
| `gear/StellarBowItem` draw | `AMETHYST_BLOCK_CHIME` (client `onUseTick` at drawTicks) | 0.5 | 1.6 | PLAYERS | Local player | When plasma bow reaches full draw | `BOW_DRAW_CHIME` via `FxSounds` | 1 sound at full draw |
| `gear/StellarBowItem` release | `ARROW_SHOOT` | 1.0 | `1/(rand*0.4+1.2) + power*0.5` | PLAYERS | Nearby | On releasing a drawn shot | `SoundCues.bowShoot(...)` (`random.bow`) server-only in `onPlayerStoppedUsing` (prevents 1.7.10 double client+server play) | 1 sound |
| `gear/StellarGear` EXO armour material / `StellarExoItem` equip | `ARMOR_EQUIP_NETHERITE` (armor material equip sound) | 1.0 | 1.0 | PLAYERS | Nearby | When putting on any Exo armour piece | `StellarExoItem.onItemRightClick` plays `ARMOR_EQUIP` (`mob.horse.armor`) server-only when result consumed | 1 sound per piece equipped |
| `gear/StellarPocket` put/take items | `ARMOR_EQUIP_LEATHER` | 0.6 / 0.6 | 1.3 / 0.9 | PLAYERS | Nearby | Pocket item equip/unequip | **Listed only** (Stellar Pocket not ported) | Play when pocket feature ported |
| `gear/StarAnvilMenu` resonance | `BELL_RESONATE` + `AMETHYST_BLOCK_RESONATE` | 0.7 / 1.0 | 1.4 / 1.0 | BLOCKS | Nearby | On anvil resonance action | `BlockStarAnvil.playResonanceEffects` via `ServerSounds.playAt` | 2 sounds at anvil |
| `gear/StarAnvilMenu` wings upgrade | `SMITHING_TABLE_USE` + `ARMOR_EQUIP_ELYTRA` | 1.0 / 1.0 | 1.0 / 1.0 | BLOCKS | Nearby | Wings upgrade applied | `ANVIL_UPGRADE_TABLE` + `ANVIL_WINGS_ELYTRA` in `BlockStarAnvil.playUpgradeEffects` | 2 sounds |
| `gear/StarAnvilMenu` omni/module upgrade | `SMITHING_TABLE_USE` + `BEACON_POWER_SELECT` | 1.0 / 0.8 | 1.0 / 1.4 | BLOCKS | Nearby | Omni or module slot upgrade | `ANVIL_UPGRADE_TABLE` + `ANVIL_OMNI_BEACON` | 2 sounds |
| `gear/StarAnvilMenu` tier upgrade | `SMITHING_TABLE_USE` + `BEACON_POWER_SELECT` | 1.0 / 0.8 | 1.0 / `0.8 + newTier*0.1` | BLOCKS | Nearby | Tier upgrade applied | `ANVIL_UPGRADE_TABLE` + `SoundCues.starAnvilTier(newTier)` | 2 sounds |
| `gear/StarAnvilMenu` module remove (via module action) | `BEACON_DEACTIVATE` | 0.4 | 1.6 | PLAYERS/BLOCKS | Nearby | Module removed at anvil | `BlockStarAnvil.playModuleEffects` `ANVIL_MODULE_REMOVE` | 1 sound |
| `gear/ModuleSounds` UI | see section 4: `AMETHYST_BLOCK_RESONATE`, `BEACON_POWER_SELECT`, `BEACON_DEACTIVATE`, `BEACON_ACTIVATE`, `AMETHYST_BLOCK_CHIME`, `NOTE_BLOCK_BASS` | 0.9/0.35/0.45/0.3/0.6/0.5 | 1.4/1.8/1.7/2.0+1.6/1.5+0.9/0.7 | UI | Local player | Module install/remove/toggle/refused in module screen (diff of item/gear state) | `client/gear/ModuleSounds` + `SoundCues`; `StellarModuleScreen.trackInstalls` triggers diffs, `send()` click/refuse logic mirrors original | Exact values, 2/1/2/1 sounds |
| `gear/GearChargeWarning` | `NOTE_BLOCK_CHIME` | 0.35 | 1.4 | UI | Local player | Once per slot+item when charge < 10 % (re-arms at >= 25 %) | `GearChargeRules` + `GearChargeWarning` trace via `FxSounds.playUi(CHARGE_WARNING_CHIME)`; low charge chat key added | 1 chime per threshold; 20-tick checks, creative skipped, setting `gearChargeWarning` |
| `star/GreatCrafterBlockEntity` formed/unformed | `BEACON_ACTIVATE` or `BEACON_DEACTIVATE` | 0.8 | 1.3 | BLOCKS | Nearby | Great Crafter multiblock forms/unforms | `crafter/Multiblock.soundFormed` via `ServerSounds.playAt` (`MULTIBLOCK_FORMED_ON/OFF`) | 1 sound on state change |
| `star/SkyHarvesterBlockEntity` / `SkyHarvesterCore` forge sounds | own `FORGE_CHARGE`, `FORGE_COMPLETE`, `HARVESTER_PULSE`, `HARVESTER_COLLECT`, `FORGE_LASER`, `FORGE_SUPERNOVA`, `FORGE_COLLAPSE` | see own table | see own table | BLOCKS | Nearby | Forge/harvester events | `SkyHarvesterCore` + `ForgeSounds`; fixed `forge_*` adapter routing in this task | see own table |
| `star/SkyHarvesterMenu` lens insert | own `LENS_INSERT` 0.8/1.0 | 0.8 | 1.0 | toPlayer | Inserter | Lens inserted | `TileEntitySkyHarvester` now 0.8/1.0 | 1 sound |
| `network/NetworkAntennaBlock` / `NetworkAntennaMenu` | own `WIRELESS_LINK` 0.7/1.0 | 0.7 | 1.0 | BLOCKS at block | Nearby | Terminal link / antenna menu link | `BlockNetworkAntenna` plays at block center | 1 sound |
| `network/MonitorSlotGesture` | own `UI_CLICK` | 0.45 | 1.0 or 1.3 | BLOCKS at block | Nearby | Monitor slot click | Already ported (`MonitorSlotGesture`) | 1 sound per click |
| `network/SettingsCardItem` | own `UI_CLICK` | 0.5 | 1.5 copy / 0.95 paste | BLOCKS at player? (`SccSounds.at` at card target block) | Nearby | Card copy/paste applied | `parts/ItemSettingsCard` changed from `random.click` to `scc_unofficial:ui_click` 0.5/1.5 and 0.5/0.95 via `playSoundAtEntity` | 1 sound per action |
| `network/StorageMonitorBlock` | own `UI_CLICK` / `ITEM_STORED` | 0.45 | 1.5 / 1.2 / 1.0 | BLOCKS at monitor | Nearby | Monitor slot click / store | Already ported via `TerminalSounds`/monitor block where applicable | 1 sound per action |
| `network/TerminalMenu`, `TerminalItemPayload`, `WirelessAccess` | own `ITEM_TAKEN` / `ITEM_STORED` | 0.5 | 1.0 | notify | Acting player | Item taken/stored | Already ported | throttled 5 game ticks |
| `network/UpgradeEffect` | `ANVIL_USE` + `PLAYER_LEVELUP` + `AMETHYST_BLOCK_CHIME` | 0.7 / 0.55 / 0.5 | 1.4 / `0.9+step*0.5` / `1.2+step*0.6` | BLOCKS | Nearby | Network tier upgrade effect | `SoundCues` + `tier/UpgradeEffect.play` via `ServerSounds`; port plays the three together at effect completion (original staggers them by effect stage; timing difference documented) | 3 sounds with formulas |
| `network/QuarrySurveyItem` link | `AMETHYST_BLOCK_CHIME` | 0.9 | 1.4 | PLAYERS | Nearby | Survey linked to Star Quarry | `SoundCues.QUARRY_SURVEY_LINK` via `ServerSounds` | 1 sound |
| `network/QuarrySurveyItem` fail/clear variants (lines 220, 251) | `AMETHYST_BLOCK_RESONATE` 0.8/1.2; `AMETHYST_BLOCK_CHIME` 1.0/1.8 | 0.8 / 1.0 | 1.2 / 1.8 | PLAYERS | Nearby | Survey rejected/cleared | Only link sound ported in this task; variants remain listed in this table | Play when those survey actions are wired |

### 2.2 Ported interface / terminal / order / sky feature vanilla calls

| Original file / call | Event | Volume | Pitch | Category | Who hears | Port today | Must play |
|---|---|---|---|---|---|---|---|
| `client/SccSettingsScreen` button click (and `AsleepMarker` 1.0/0.4) | `UI_BUTTON_CLICK` | 1.0 | 0.4 | UI | Local | Generic UI click map is `scc_unofficial:ui_click`; settings screen not ported/sound preview not in port | UI click when screen ported |
| `client/AsleepMarker` | `UI_BUTTON_CLICK` | 1.0 | 0.4 | UI | Local | **Listed only** (asleep marker not ported) | — |
| `client/StorageWarnings` | `NOTE_BLOCK_BELL` | 0.6 or 0.9 | 0.8 | UI | Local | **Listed only** (storage warnings not ported); 1.7.10 has no bell; `scc_fx:bell_resonate` is the stand-in if ported | — |
| `star/SpyglassSky` | `AMETHYST_BLOCK_CHIME` | 0.5 | `0.9 + ordinal*0.12` | UI | Local | **Listed only** (sky spyglass not ported) | — |
| `network/CableBusBlock` | `WOOL_BREAK` | 1.0 | 1.0 | BLOCKS | Nearby | Port cable/panel removal uses existing cable break sound (`block/ItemCable` `stepSound.getBreakSound()` 1.0/1.0); exact vanilla stand-in differs; existing behavior documented | 1 break sound |
| `network/PanelPlacement` | `WOOL_PLACE` | 1.0 | 1.0 | BLOCKS | Nearby | Port panel/cable placement is existing feature; current placement sound uses cable step break sound where wired, not WOOL_PLACE; noted for reviewer | 1 place sound |
| `network/FrontTurn`, `WrenchItem` rotate | `ITEM_FRAME_ROTATE_ITEM` | 0.8 | 1.0 or 1.2/0.9 | BLOCKS | Nearby | Existing port front turn/wrench has no custom sound (or not wired); **listed only** for full parity | 1 rotate sound |
| `network/WrenchItem` remove | `ITEM_FRAME_REMOVE_ITEM` | 0.9 | 1.0 | BLOCKS | Nearby | **Listed only** in this study (wrench removal not wired) | — |
| `network/ComposterStation` | `COMPOSTER_EMPTY` | 1.0 | 1.0 | BLOCKS | Nearby | Composter not ported (**listed only**) | — |
| `network/DesignBrushItem` | `ITEM_PICKUP` 0.4/1.6; `BRUSH_GENERIC` 0.8/1.2, 0.8/1.4 | — | — | PLAYERS/BLOCKS | Nearby | Design brush not ported (**listed only**) | — |
| `cosmos/MeteoriteBlock` extinguish | `FIRE_EXTINGUISH` | 0.6 | 0.7 | BLOCKS | Nearby | **Listed only** (meteorite not ported); mapped `random.fizz` | — |
| `cosmos/Meteors` twinkle | `FIREWORK_ROCKET_TWINKLE_FAR` | 3.0 | 0.6 | AMBIENT | Nearby | **Listed only**; mapped `fireworks.twinkle` | — |
| `cosmos/GravityLift` stop | `BEACON_DEACTIVATE` | 0.5 | 1.6 | BLOCKS | Nearby | **Listed only**; mapped `scc_fx:beacon_deactivate` | — |

### 2.3 Unported gear/cosmos features — listed only (no sound invented)

All of these are original `SoundEvents.*` calls whose features are not ported in this worktree;
they are listed so the study is complete and so future ports keep the values.

| Original file / site | Event | Volume | Pitch | Category | Who hears / loop | Setting | Must play |
|---|---|---|---|---|---|---|---|
| `gear/Gauntlet` line 228 | `ENDER_DRAGON_FLAP` | 0.4 | 1.6 | PLAYERS | Nearby | sounds/muted | Play when gauntlet ported |
| `gear/Gauntlet` line 342 | `ENDERMAN_TELEPORT` | 0.4 | 1.8 | PLAYERS | Nearby | sounds/muted | — |
| `gear/Gauntlet` line 359 | `BEACON_POWER_SELECT` or `ENDER_DRAGON_FLAP` | 0.5 | 1.8 | PLAYERS | Nearby | sounds/muted | — |
| `gear/GravityGrenadeItem` line 24 | `ENDER_PEARL_THROW` | 0.5 | 0.6 | PLAYERS | Nearby | sounds/muted | — |
| `gear/GravityGrenadeEntity` line 60 | `FIRE_EXTINGUISH` | 0.5 | 1.4 | PLAYERS | Nearby | sounds/muted | — |
| `gear/GravityGrenadeEntity` line 64 | `PORTAL_TRIGGER` | 0.35 | 2.0 | PLAYERS | Nearby | sounds/muted | — |
| `gear/GravityGrenadeEntity` line 65 | `RESPAWN_ANCHOR_CHARGE` | 0.8 | 0.6 | PLAYERS | Nearby | sounds/muted | — |
| `gear/GravityGrenadeEntity` line 84 | `AMETHYST_BLOCK_BREAK` | 0.8 | 0.6 | PLAYERS | Nearby | sounds/muted | — |
| `gear/LittleStarItem` line 47 | `AMETHYST_BLOCK_RESONATE` | 1.0 | 1.5 | PLAYERS | Nearby | sounds/muted | — |
| `gear/LittleStarEntity` line 291 | `AMETHYST_BLOCK_CHIME` | 0.4 | 1.9 | NEUTRAL | Nearby | sounds/muted | — |
| `gear/LittleStarEntity` line 332 | `BRUSH_GENERIC` | 0.8 | 1.4 | PLAYERS | Nearby | sounds/muted | — |
| `gear/LittleStarEntity` line 336 | `AMETHYST_BLOCK_RESONATE` | 0.8 | 1.6 | PLAYERS | Nearby | sounds/muted | — |
| `gear/LittleStarEntity` line 342 | `AMETHYST_BLOCK_CHIME` | 0.6 | 0.9 sitting or 1.5 | PLAYERS | Nearby | sounds/muted | — |
| `gear/MiniSunBlock` line 91 | `BEACON_ACTIVATE`/`BEACON_DEACTIVATE` | 0.5 | 1.8 | BLOCKS | Nearby | sounds/muted | — |
| `gear/MiniSunEntity` line 59 | `AMETHYST_BLOCK_RESONATE` | 1.0 | 1.4 | BLOCKS | Nearby | sounds/muted | — |
| `gear/MiniSunItem` line 25 | `SNOWBALL_THROW` | 0.5 | 0.5 | PLAYERS | Nearby | sounds/muted | — |
| `gear/OrbitFormationItem` line 77 | `BEACON_ACTIVATE`/`BEACON_DEACTIVATE` | 0.4 | 1.6 | PLAYERS | Nearby | sounds/muted | — |
| `gear/OrbitTicker` line 323 | `AMETHYST_BLOCK_CHIME` | 0.6 | 1.8 | PLAYERS | Nearby | sounds/muted | — |
| `gear/OrbitTicker` line 343 | `AMETHYST_BLOCK_RESONATE` | 0.5 | 1.5 | PLAYERS | Nearby | sounds/muted | — |
| `gear/OrbitTicker` lines 527-528 | `SHIELD_BLOCK` + `AMETHYST_BLOCK_CHIME` | 0.8 / 0.8 | 1.5 / 1.2 | PLAYERS | Nearby | sounds/muted | — |
| `gear/PlanetariumBlock` line 68 | `AMETHYST_BLOCK_CHIME` | 0.7 | 1.5 on switch, 0.8 otherwise | BLOCKS | Nearby | sounds/muted | — |
| `gear/PlanetariumMenu` line 107 | `UI_BUTTON_CLICK` | 0.4 | 1.6 | UI/server at block | Nearby | sounds/muted | — |
| `gear/ConstellationPedestalBlock` lines 68-69 | `AMETHYST_BLOCK_RESONATE` + `BEACON_POWER_SELECT` | 1.0 / 0.5 | 1.2 / 1.6 | BLOCKS | Nearby | sounds/muted | — |
| `gear/StarBubbleItem` line 95 | `AMETHYST_CLUSTER_BREAK` | 1.0 | 1.2 | PLAYERS | Nearby | sounds/muted | — |
| `gear/StarLassoItem` line 116 | `AMETHYST_BLOCK_RESONATE` | 1.0 | 1.4 | PLAYERS | Nearby | sounds/muted | — |
| `gear/StellarPocket` lines 402/429 | `ARMOR_EQUIP_LEATHER` | 0.6 / 0.6 | 1.3 / 0.9 | PLAYERS | Nearby | sounds/muted | — |
| `compat/powah/EnergizingSocketBlock` line 68 | `AMETHYST_BLOCK_PLACE` | 0.7 | 1.4 | BLOCKS | Nearby | sounds/muted | — |
| `network/WormholePortalEntity` line 106 | `PORTAL_AMBIENT` | 0.35 | 1.4 | BLOCKS | Nearby | sounds/muted | — |
| `network/WormholePortalEntity` line 196 | `BEACON_DEACTIVATE` | 0.8 | 1.3 | BLOCKS | Nearby | sounds/muted | — |
| `network/WormholePortalEntity` line 247 | own `WORMHOLE_JUMP` (local) | 0.9*0.8 | 0.7*1.7 | BLOCKS local | Local player | sounds/muted | — |
| `network/WormholePortalEntity` line 248 | `BEACON_ACTIVATE` (local) | 0.6 | 1.6 | BLOCKS | Local player | sounds/muted | — |
| `network/WormholeRemoteItem` line 40 | own `WIRELESS_LINK` | 0.7 | 0.8 | BLOCKS | Nearby | sounds/muted | — |
| `network/WormholeTravel` lines 341-342 | own `WORMHOLE_JUMP` + `ENDERMAN_TELEPORT` | 0.8 / 0.5 | 1.0 or 1.25 / 0.6 | BLOCKS/PLAYERS | Nearby | sounds/muted | — |
| `cosmos/GravityLift` line 203 | own `LIFT_RIDE` (`gravity_lift.ogg`) | 0.8 | 1.15 up or 0.85 down | BLOCKS | Nearby | sounds/muted | — |
| `cosmos/Meteors` line 240 | own `METEOR_FLYBY` | see call | see call | ambient | Nearby | sounds/muted | — |
| `cosmos/Meteors` line 447 | own `METEOR_CATCH` | 2.0 | 1.0 | BLOCKS | Nearby | sounds/muted | — |
| `cosmos/Meteors` line 459 | own `METEOR_IMPACT` | 4.0 | 0.9 | BLOCKS | Nearby | sounds/muted | — |

## 3. 1.7.10 missing sounds and port mapping

1.7.10 vanilla has no amethyst, beacon, bell, mace, respawn-anchor, trident, netherite or
note-block-chime events (the full 1.7.10 event list from the Gradle asset cache was checked).
No Mojang file was copied. The port maps as follows (`sound/SccSoundEvents.MAPPING`):

| Original event | 1.7.10 target | Kind |
|---|---|---|
| `AMETHYST_BLOCK_CHIME` | `scc_fx:amethyst_chime` | own calculated OGG |
| `AMETHYST_BLOCK_RESONATE` | `scc_fx:amethyst_resonate` | own calculated OGG |
| `AMETHYST_BLOCK_HIT` | `scc_fx:amethyst_hit` | own calculated OGG |
| `AMETHYST_CLUSTER_BREAK` | `scc_fx:amethyst_cluster_break` | own calculated OGG |
| `AMETHYST_BLOCK_BREAK` | `scc_fx:amethyst_cluster_break` (same family) | own calculated OGG |
| `NOTE_BLOCK_CHIME` | `scc_fx:note_chime` | own calculated OGG |
| `NOTE_BLOCK_BASS` | `note.bass` | closest 1.7.10 |
| `NOTE_BLOCK_BELL` (storage warnings) | `scc_fx:bell_resonate` (when ported) | own calculated OGG |
| `BEACON_POWER_SELECT` | `scc_fx:beacon_select` | own calculated OGG |
| `BEACON_ACTIVATE` | `scc_fx:beacon_activate` | own calculated OGG |
| `BEACON_DEACTIVATE` | `scc_fx:beacon_deactivate` | own calculated OGG |
| `BELL_RESONATE` | `scc_fx:bell_resonate` | own calculated OGG |
| `MACE_SMASH_GROUND_HEAVY` | `scc_fx:smash_ground` | own calculated OGG |
| `RESPAWN_ANCHOR_DEPLETE` | `scc_fx:anchor_deplete` | own calculated OGG |
| `TRIDENT_HIT` | `random.successful_hit` | closest 1.7.10 |
| `ARMOR_EQUIP_NETHERITE` | `mob.horse.armor` | closest 1.7.10 |
| `ARMOR_EQUIP_ELYTRA` | `mob.enderdragon.wings` | closest 1.7.10 |
| `SHIELD_BLOCK` | `mob.irongolem.hit` | closest 1.7.10 |
| `PLAYER_ATTACK_SWEEP` | `random.successful_hit` | closest 1.7.10 |
| `PLAYER_ATTACK_CRIT` | `random.successful_hit` | closest 1.7.10 |
| `SMITHING_TABLE_USE` | `random.anvil_use` | closest 1.7.10 |
| `FIREWORK_ROCKET_TWINKLE` / `_FAR` | `fireworks.twinkle` | closest 1.7.10 |
| `FIREWORK_ROCKET_LAUNCH` | `fireworks.launch` | closest 1.7.10 |
| `ENDERMAN_TELEPORT` | `mob.endermen.portal` | closest 1.7.10 |
| `FIRE_EXTINGUISH` | `random.fizz` | closest 1.7.10 |
| `ARROW_SHOOT` | `random.bow` | closest 1.7.10 |
| `ARROW_HIT` (fallback before correction) | `random.bowhit` | closest 1.7.10; not used for Star Arrow after original-fidelity fix |
| `UI_BUTTON_CLICK` | `scc_unofficial:ui_click` | own original SCC asset |
| `WOOL_PLACE` / `WOOL_BREAK` | 1.7.10 `dig.cloth` via block step sound | existing port block sound |
| `PORTAL_ACTIVATE`/`PORTAL_TRAVEL` etc. (unported) | no port sound | listed only |

Own calculated OGGs are in `assets/scc_fx/sounds/` and registered by `assets/scc_fx/sounds.json`
(namespace `scc_fx`, **not** gated by the SCC sounds/starSounds switches because they replace
vanilla events, matching original vanilla SoundEvents behaviour). The 11 files:
`amethyst_chime.ogg`, `amethyst_resonate.ogg`, `amethyst_hit.ogg`,
`amethyst_cluster_break.ogg`, `note_chime.ogg`, `bell_resonate.ogg`, `beacon_select.ogg`,
`beacon_activate.ogg`, `beacon_deactivate.ogg`, `smash_ground.ogg`, `anchor_deplete.ogg`.
They are deterministic Python syntheses (sine/noise envelopes, 44.1 kHz mono Vorbis) generated by:

```
python docs/research/tools/make_sounds.py \
  --ffmpeg "C:/Program Files/MediaHuman/YouTube to MP3 Converter/ffmpeg/ffmpeg.exe" \
  --out versions/1.7.10/src/main/resources/assets/scc_fx/sounds
```

The script uses ffmpeg with libvorbis; rerunning it reproduces the files. `scc_fx` is a new
namespace and is not any Mojang or original SCC asset.

## 4. Module UI sounds (exact `forUI(pitch, volume)` conversion)

| Action | Original `forUI` call (pitch, volume) | Port cue (volume, pitch) | Target |
|---|---|---|---|
| module install | `AMETHYST_BLOCK_RESONATE` 1.4, 0.9 + `BEACON_POWER_SELECT` 1.8, 0.35 | 0.9, 1.4 + 0.35, 1.8 | `scc_fx:amethyst_resonate` + `scc_fx:beacon_select` |
| module remove | `BEACON_DEACTIVATE` 1.7, 0.45 | 0.45, 1.7 | `scc_fx:beacon_deactivate` |
| toggle on | `BEACON_ACTIVATE` 2.0, 0.3 + `AMETHYST_BLOCK_CHIME` 1.6, 0.6 | 0.3, 2.0 + 0.6, 1.6 | `scc_fx:beacon_activate` + `scc_fx:amethyst_chime` |
| toggle off | `BEACON_DEACTIVATE` 1.5, 0.3 + `AMETHYST_BLOCK_CHIME` 0.9, 0.6 | 0.3, 1.5 + 0.6, 0.9 | `scc_fx:beacon_deactivate` + `scc_fx:amethyst_chime` |
| refused action | `NOTE_BLOCK_BASS` 0.7, 0.5 | 0.5, 0.7 | `note.bass` |
| low charge warning | `NOTE_BLOCK_CHIME` 1.4, 0.35 | 0.35, 1.4 | `scc_fx:note_chime` + `scc.msg.gear.lowcharge` chat |

`StellarModuleScreen` tracks the previous module count/toggle per slot in `drawScreen` and plays
install/remove/toggle sounds on change (like original diffing), while `send()` mirrors the original
client-side click/refusal rules and `SccSounds.uiClick`; server apply also plays the module action
cues once so remote players hear the install/remove.

## 5. Loops, stop rules, double-play prevention and settings

### Drill whir (`drill_whir`)

* One `LoopSound` (`sound/client/LoopSound`, repeat true, delay 0, linear attenuation) per entity
  id in `client/gear/GearLook.WHIRS`; started only when `LoopRules.drillLoopStartable` is true:
  sounds+drill setting on, entity holds a `StellarDrillItem`, spin speed > 0, no existing loop for
  that id, within 24 blocks (distSqr <= 576).
* Initial cue `DRILL_WHIR_START` 0.01/0.5; every client tick follows `entity.posX/posY+1/posZ` and
  sets volume `0.08 + 0.5 * f` and pitch `0.55 + 0.55 * f + 0.15 * heat` where
  `f = clamp(speed / 0.025, 0, 1)`.
* Stops at once (`halt()`/isDonePlaying) when the item is put away / no longer held, spin reaches
  0, entity is dead/removed, world/player is null or left (client disconnect clears), or the
  sound setting is turned off. `GearLook.tickClient` runs before screens/world early returns from
  `GearClient`; `ItemModelClient` only reads the shared `DrillSpinState` (pixel animation), so the
  render loop never creates a second sound.
* Server never sends loop packets for drill; all spinning entities are in `world.playerEntities`,
  so observers hear the same loop and the local player hears it once.

### Network hum (`network_hum`)

* Client-only `terminal/client/NetworkHum` scans 3x3 chunks around the player every 20 ticks,
  skips `chunk.isEmpty()` (1.7.10 `ChunkProviderClient` returns `EmptyChunk` for unloaded chunks
  without loading them), and inspects `chunkTileEntityMap` for `TileEntityCalculatorController`.
  Active state is the block metadata `META_ACTIVE`, mirrored from controller `online` in
  `TileEntityCalculatorController.bill()` via `withActive` without a world read before
  `blockExists`.
* Start rule (`LoopRules.humStartable`): `sounds && networkHum`, chunk loaded, block active,
  distSqr <= 256, no existing loop for the packed block pos, fewer than 3 loops running.
  Each loop is positional at `(x+0.5, y+0.5, z+0.5)`, volume 0.7, pitch 1.0, looping/linear.
* Every client tick each `Loop` re-checks (via `LoopRules.humContinues`): world/player present,
  settings on, chunk loaded and block still active, player within 24 blocks (distSqr <= 576);
  otherwise halt immediately. `clear()` halts all on world leave/login change; settings off halts
  all on next tick even before the 20-tick scan. Pruning removes stopped loops; map keyed by
  immutable packed position guarantees at most one loop per controller.
* Default `networkHum` is false in `TerminalPreferences` (matches original), so the hum is off
  until enabled. Server has no client classes; network hum needs no packets.

### Other loop

* Sky Harvester `harvester_beam` is an original looping client sound. The existing port's
  `SkyHarvesterRenderer.playHum` plays a throttled one-shot (18 ticks) instead; noted as a known
  difference in section 1 (not one of the five missing events; a future task can move it to
  `LoopSound`).

### Settings (`TerminalPreferences`)

Original defaults ported: `sounds=true`, `networkHum=false`, `jobSound=true`,
`jobSoundVolume=0.6` (clamped 0..1), `gearChargeWarning=true`, `starSounds=true`,
`mutedSounds` comma list (sanitized names, max 64). `SccSoundGate` client gate applies `sounds`,
`muted`, `starSounds` and `networkHum` to mod events, and special-cases `job_done`/`job_stuck`
through `JobSounds` (500 ms shared gap, jobSound, volume scaling). Own `scc_fx` vanilla stand-ins
are outside the SCC namespace and play regardless of SCC switches, as vanilla events do in the
original.

### Double-hearing prevention

* Bow release, Exo armour equip, module action, blade/bow strike, shield, anvil, arrow and vein
  sounds are played server-side only (`ServerSounds.playAt/playAtEntity` -> 1.7.10 S29 packets
  broadcast to nearby players including the actor once). 1.7.10 invokes item
  `onPlayerStoppedUsing`/`onItemRightClick` on both sides, so client branches were guarded.
* Client UI/draw/charge sounds (`FxSounds`/`SccSounds`) play locally; they never call a world
  sound. Module screen local diff sounds are UI; server install/remove world sounds are separate
  original sends (original does both: server `ModuleActionPayload` world sound and client
  `ModuleSounds` diff sound).
* `SccButton` and `ItemSettingsCard` changed from vanilla stand-ins to the existing own
  `ui_click`, so the SCC gate/settings apply and the original sound asset is used.

## 6. Port map (files changed/added in this task)

* Assets: `assets/scc_unofficial/sounds/{drill_whir,network_hum,job_done,job_stuck,wireless_link}.ogg`
  (copied from original), `assets/scc_unofficial/sounds.json` entries, `assets/scc_unofficial/gear_lang/en_US.lang`
  and `pt_BR.lang` new subtitles + `scc.msg.gear.lowcharge`, `assets/scc_fx/sounds/*.ogg` (11) +
  `assets/scc_fx/sounds.json`.
* Common sound API: `sound/SccSoundEvents` (all events + `MAPPING`), `sound/SoundCue`,
  `sound/SoundCues` (all fixed values + dynamic formulas), `sound/ServerSounds` (S29 world/target
  and job end), `sound/LoopRules`, `sound/SoundRules`, `gear/GearChargeRules`.
* Client sound runtime: `sound/client/LoopSound`, `sound/client/FxSounds`,
  `sound/client/JobSounds`, `terminal/client/NetworkHum`, `client/gear/GearLook`,
  `client/gear/GearChargeWarning`, `client/gear/ModuleSounds`, `client/gear/StellarModuleScreen`,
  `terminal/TerminalPreferences`, `terminal/client/SccSoundGate`, `proxy/ClientProxy`,
  `client/gear/GearClient`, `client/itemmodel/ItemModelClient`, `client/SccButton`.
* World/gear sound calls: `gear/BladeAbilities`, `gear/BowAbilities`, `gear/ExoEvents`,
  `gear/GearEvents`, `gear/ModuleEvents`, `gear/ModuleActionMessage`, `gear/StellarModuleItem`,
  `gear/PlasmaSickleEntity`, `gear/ShieldEvents`, `gear/StarArrowEntity`, `gear/StellarBladeItem`,
  `gear/StellarBowItem`, `gear/StellarExoItem`, `gear/GearLink`, `forge/BlockStarAnvil`,
  `tier/UpgradeEffect`, `crafter/Multiblock`, `sky/QuarrySurveyItem`, `sky/QuarryWorldImpl`,
  `sky/SkyHarvesterWorldImpl`, `sky/TileEntitySkyHarvester`, `terminal/BlockNetworkAntenna`,
  `controller/BlockCalculatorController`, `controller/TileEntityCalculatorController`,
  `processing/ProcessingOrders`, `crafter/TileEntityCalculationCrafter`,
  `parts/ItemSettingsCard`.
* Exo wings boost analog: 1.7.10 has no elytra/fall-flying pose, so `ExoEvents.wingsBoost` uses
  `capabilities.isFlying` with Exo chestplate wings in elytra mode as the equivalent trigger of the
  original `isFallFlying`; it uses the original energy cost table, push formula, sound cue
  `wingsBoost(level)` once per boost streak and portal trail.
* Study/tool/licence: `docs/research/sounds.md`, `docs/research/tools/make_sounds.py`,
  `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`.

## 7. Tests

* `sound/SoundAssetsTest`: every event in the three mod `sounds.json` files resolves to an
  existing `.ogg` with `OggS` header; every event in `sounds.json` is in `SccSoundEvents` catalog
  and named in main Java source, and catalog has no extra events; all `MAPPING` targets are valid
  1.7.10 or mod events; every subtitle key exists in both languages.
* `sound/SoundTableTest`: `src/test/resources/sound-table.tsv` stores all fixed cues and is
  compared field-by-field with `SoundCues.all()` (volume/pitch/og/target); dynamic formulas and
  job/gate rules checked at sample points.
* `sound/LoopRulesTest`: start/stop boundaries (256/576, 3 max, one per source, block active,
  chunk loaded, setting off, drill put away/dead/speed zero/setting off) and drill loop
  volume/pitch endpoints + controller active metadata bit.
* `gear/GearChargeWarningTest`: 10 % / 25 % thresholds, warn once per slot+item threshold,
  re-arm after reset, independent keys, capacity<=0.
* `sound/SoundSettingsTest`: original defaults, settings round-trip, clamp and broken property
  fallback.
* Fault injection was run by temporarily breaking each rule (see task report); tests caught each
  break.

## 8. Reviewer listening steps

Use a creative world with sound volume at 100 %, then a second client if available for hearing
checks. Open the SCC settings screen (or `config/scc_unofficial-client.properties`) and confirm
defaults: sounds on, network hum off, job sound on 0.6, gear charge warning on, star sounds on.
Set the sound device so Minecraft subtitles can be shown (`Options -> Music & Sounds -> Show Subtitles`)
to verify each event subtitle.

1. **Drill whir**: give a Stellar Drill, hold left-click on a block. One loop starts softly
   (0.01/0.5) at the player and ramps with spin speed/heat. Move away/stop mining: loop stops at
   once when spin reaches 0. Switch hotbar slot/put item away: stops immediately. Turn SCC sounds
   off in the settings while spinning: stops immediately and no new loop starts. Stand >24 blocks
   from a second player drilling: no loop for the distant one; within 24 blocks: one loop (never
   two) at their position `y+1`.
2. **Network hum**: with controller offline/no active state, enable networkHum: silence. Power the
   network and make the Calculator Controller active: a soft 0.7/1.0 hum starts within 16 blocks
   (scan delay <=20 ticks), positional at block center. Walk 24+ blocks away: stops; return near
   (scan): restarts. Break the controller or turn it offline: stops immediately. Unload the chunk
   (teleport far): stops immediately. Disconnect/rejoin: stops. Have four active controllers in
   range: at most 3 hums, one per controller. Leave networkHum off: no hum even when active.
3. **Jobs**: start a processing/crafter order and let it finish: `Job finished` subtitle and
   `job_done` once at volume 0.6 (or your job volume); finish two jobs within 500 ms: only one
   sound (shared gap). Make a job fail/stuck: `Job stuck` once when it enters failed, no repeat
   while stuck. Cancel a job: silent. Turn jobSound off or volume 0: silent; mute `job_done`:
   silent; `sounds` off: silent. Job sound is heard by the ordering player only (check with a
   second client: only the ordering player receives the targeted packet and hears it).
4. **Wireless link**: right-click an antenna with a Network Terminal: `Terminal linked` subtitle,
   0.7/1.0 at the antenna heard by nearby players (including you once).
5. **Blade**: activate flash blink: amethyst resonate + firework twinkle; plasma sickle sweep:
   sweep + beacon select; gravity slam on ground: smash; time stop on/off: bell resonate then
   beacon deactivate. Charge blade for 20 ticks: single amethyst chime 1.0/0.6 on the charging
   player. Mine a vein with the drill: respawn-anchor deplete at vein origin when blocks break.
6. **Bow**: full-draw plasma bow: single amethyst chime 0.5/1.6; release: bow shoot sound once
   (not twice on remote/local); fire shot: beacon select 0.5/1.6 bolt or 0.25/2.0 normal;
   gravity pulse impact: smash 0.8/0.8; arrow hits ground/entity: amethyst hit (bolt fixed
   0.8/1.6; normal pitch varies around 1.2), no bowhit stand-in for the normal star arrow.
7. **Exo armour**: equip each Exo piece: horse armour equip once at 1.0/1.0. Shield absorb: iron
   golem hit 0.8/1.4 + beacon deactivate 0.4/2.0. Swallow hostile projectile: enderman portal
   0.35/0.5 at swallow point. Shield recharge: beacon select 0.25/1.8. Fly with Exo chestplate
   wings in elytra mode (creative flight, or survival Flight with the full set) holding boost: one
   firework launch per boost streak at 0.6 and pitch 0.7+0.15*level; stop/restart boost -> new sound.
8. **Modules**: open Stellar Module window on gear. Install: UI resonate + beacon select
   (pitch/volume converted per section 4) and server install beacon+smithing sounds near the
   player; remove: deactivate UI + server; toggle on/off: activate/deactivate + chime; attempt a
   refused action: bass; verify clicking level/toggle is local and only refused plays bass.
   Check second client hears server install/remove sounds once.
9. **Charge warning**: drain a gear item below 10 %: one note-block chime 0.35/1.4 and low-charge
   chat line with percent; stay below 10 %: no repeat every 20 ticks; charge to >=25 %: reset
   silently; drain again: warns once. Creative mode: no warning. Turn gear charge warning setting
   off: silent.
10. **Crit / sickle / shield**: crit hit with module: hit sound at target; sickle bounce: cluster
    break pitch rising with bounces + trident hit; sickle vanish: fizz; shield reflect: iron golem
    hit + amethyst chime; shield nova: beacon select 0.7/1.9.
11. **Star Anvil**: resonance action: bell + amethyst resonate at anvil; wings upgrade: smithing
    table + dragon wings; omni/module slot upgrade: smithing table + beacon select 0.8/1.4; tier
    upgrade: smithing table + beacon select pitch rising with tier (`0.8+tier*0.1`); module
    removal: beacon deactivate 0.4/1.6 at anvil.
12. **Multiblock / upgrade / quarry / sky**: form/unform Great Crafter multiblock: beacon
    activate/deactivate 0.8/1.3; network tier upgrade effect: anvil 0.7/1.4 + levelup + amethyst
    chime; quarry survey link: amethyst chime 0.9/1.4; Sky Harvester forming: forge charge 0.8 /
    pitch, forge complete 0.7/0.5 for great; lens insert: `lens_insert` 0.8/1.0; harvester pulse
    0.35/1.0 and collect 0.5/`0.8+ordinal*0.12`; forge supernova/collapse/laser sounds as listed
    in the own-sounds table; note `harvester_beam` currently one-shot every 18 ticks (known
    difference).
13. **Missing-event checks**: every `scc_fx` stand-in (amethyst, note chime, bell, beacon 3,
    smash, anchor) has matching audio in `assets/scc_fx`; `trident`,
    shield, sweep/crit, netherite, elytra, fireworks, enderman, fizz, bow/bowhit, anvil use and
    note bass use the closest 1.7.10 files listed in section 3. Unported features in section 2.3
    must not play in this port until ported.
