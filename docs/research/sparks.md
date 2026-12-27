# Bright sparks of the original: particles and bursts

Study for the 1.7.10 port, based only on Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) and on
the 1.7.10 game code (`EffectRenderer`, `EntityFX`, the spark and dust frames in the vanilla
`particles.png`). Original paths are relative to `fonte-1.7.3/de/scc/calculator/`. Nothing here
was watched in a running game; the numbers come from the decompiled 1.7.3 sources. The reviewer
checklist at the end says what must be watched in the game.

## 0. What was wrong

The original sends the 1.21 particle kinds `END_ROD`, `ELECTRIC_SPARK`, `REVERSE_PORTAL`,
`FLASH`, `EXPLOSION`, `LARGE_SMOKE`, `SQUID_INK`, `ENCHANT`, `CRIT`, `FLAME`/`SOUL_FIRE_FLAME`,
`GLOW`, `WAX_ON`, and coloured `DustParticleOptions` / `DustColorTransitionOptions`. 1.7.10
has none of the four kinds `END_ROD`, `ELECTRIC_SPARK`, `REVERSE_PORTAL`, `FLASH`, and its
`reddust` constructor treats the three "velocity" arguments as red/green/blue and ignores any
speed. The old port therefore used `enchantmenttable` + `portal` for every Star Forge and Sky
Harvester burst (small dark dots), and `reddust` for dust that could not move toward the focus
or lens.

The fix has three parts:

1. four client particles written for 1.7.10 (`END_ROD`, `ELECTRIC_SPARK`, `REVERSE_PORTAL`,
   `FLASH`) and a moving/tinted dust particle (`DustFX`) whose colour and size are passed like
   `DustParticleOptions`; and
2. one common `sparks` package: callers call `Sparks.burst`, `Sparks.dust`, `Sparks.starBurst`
   or `SccSparks`; the server sends one small `SparkMessage` per burst with kind, place, count,
   spread and speed (plus colour/size for dust and a star-animation flag) to players within 64
   blocks in the same dimension, as `StarBurstPayload` did; and
3. the client only spawns particles after validating every number: known kind, finite values,
   count `0..512`, spread `|s| <= 32`, speed `0..4`, colour RGB, size `0.05..8`, place
   within ±30,000,000. `count == 0` is the 1.21/1.7.10 "one particle with fixed velocity
   `spread * speed`" form (used by `PlasmaSickleEntity.vanish`); `count > 0` uses Gaussian
   offsets `place + gaussian * spread` and Gaussian velocity `gaussian * speed`, exactly the
   old `sendParticles`/`StarBurstPayload.emit` distribution.

No Mojang picture is added. `END_ROD` and `ELECTRIC_SPARK` use the eight spark frames that
1.7.10 already has in `textures/particle/particles.png` (indices 160..167, the frames
`EntityFireworkSparkFX` uses). `REVERSE_PORTAL` and `DustFX` use the eight white cloud frames
(0..7) as `EntityPortalFX`/`EntityReddustFX` do. `FLASH` uses the largest white cloud frame
(index 7) scaled to one big short light. All particles go through the game's own
`EffectRenderer` layers (`getFXLayer() == 0`), bind no texture themselves and leave the bound
texture and GL state to the game.

## 1. Original particles (every `ParticleTypes.`/`sendParticles`/`addParticle`/dust call)

`Count` is the `count` argument; `Spread` is `(x, y, z)` in blocks; `Speed` is the last
argument. All `sendParticles`/`addParticle` calls are Gaussian unless noted `fixed` (count 0
in 1.21 means one particle with velocity `spread * speed`; direct `addParticle` passes an
exact velocity). `sendParticles` broadcasts to players within 64 blocks of the point.

### 1.1 Ported places that differ (the actionable table)

| Original place | Original particle | Count | Spread (x,y,z) | Speed | Port place | Ours today (before this task) | Must use |
|---|---|---:|---|---:|---|---|---|
| `star/StarBurstPayload.java:51` kind 0 | `END_ROD` | 24 | 0.3, 1.0, 0.3 | 0.02 | `sparks/StarBurstPayload` (new; old port had no equivalent, harvester called `ForgeSounds.burst(1)`) | `SkyHarvesterWorldImpl.burst` sent `ForgeSounds.burst` kind 1 = 40 `enchantmenttable` + 20 `portal`; great harvester also wrong kind | kind 0 table: END_ROD 24; sent at `y+1.5` and for great also at `y+lensHeight` |
| `star/StarBurstPayload.java:54` kind 1 | `ELECTRIC_SPARK` | 60 | 1.2, 0.3, 1.2 | 0.05 | `forge/TileEntityStarForge.announceFormed` | `ForgeSounds.burst(1)`: `enchantmenttable` 40 spread 1.2,0.4,1.2 + `portal` 20 spread .8,.5,.8 speed .2/.15 | kind 1: ELECTRIC_SPARK 60 |
| `star/StarBurstPayload.java:55` kind 1 | `END_ROD` | 30 | 0.8, 0.6, 0.8 | 0.02 | `forge/TileEntityStarForge.announceFormed` | same old burst | kind 1: END_ROD 30 at `y+0.6` |
| `star/StarBurstPayload.java:59` kind 2 | `END_ROD` | 24 | 0.15, 0.15, 0.15 | 0.12 | `forge/TileEntityStarForge.finish` (normal) | `ForgeSounds.burst(2)`: `enchantmenttable` 40 spread 1,.8,1 + `portal` 20 spread .8,.6,.8 speed .15 | kind 2: END_ROD 24 |
| `star/StarBurstPayload.java:62` kind 3 | `FLASH` | 1 | 0, 0, 0 | 0 | `forge/TileEntityStarForge.finish` (supernova) | `ForgeSounds.burst(3)`: `hugeexplosion` 2 + `flame` 80 spread 2.5,1.5,2.5 + `portal` 60 spread 2,1.5,2 speed .4 | kind 3: FLASH 1 |
| `star/StarBurstPayload.java:63` kind 3 | `END_ROD` | 80 | 0.2, 0.2, 0.2 | 0.35 | same | same old burst | kind 3: END_ROD 80 |
| `star/StarBurstPayload.java:64` kind 3 | `EXPLOSION` | 1 | 0, 0, 0 | 0 | same | same old burst | kind 3: EXPLOSION 1 |
| `star/StarBurstPayload.java:67` kind 4 | `REVERSE_PORTAL` | 120 | 1.2, 1.2, 1.2 | 0.02 | `forge/TileEntityStarForge.finish` (collapse) | `portal` 100 spread 2.4,2,2.4 + `largesmoke` 30 + `hugeexplosion` 1 | kind 4: REVERSE_PORTAL 120 |
| `star/StarBurstPayload.java:68` kind 4 | `LARGE_SMOKE` | 40 | 0.3, 0.2, 0.3 | 0.12 | same | same old burst | kind 4: LARGE_SMOKE 40 |
| `star/StarBurstPayload.java:69` kind 4 | `SQUID_INK` | 20 | 0.2, 0.2, 0.2 | 0.15 | same | same old burst | kind 4: SQUID_INK 20 |
| `client/star/ForgeClient.java:35` | `DustParticleOptions(tier colour, 0.6)` | 1 per pylon | 0 | fixed `(focus-tip)*0.09` | `forge/client/StarForgeRenderer.spawnParticles` | `reddust` with RGB in velocity args, no size (1.0), no movement | `DustFX` colour tier, size 0.6, velocity `(focus-tip)*0.09` |
| `client/star/ForgeClient.java:46` | `REVERSE_PORTAL` | 4 per tick (last 36 ticks) | 0 | fixed `(focus-pos)*0.05` | `StarForgeRenderer.spawnParticles` | 4 `portal`, same velocity (wrong kind) | REVERSE_PORTAL, exact position/velocity |
| `client/star/ForgeClient.java:52` | `END_ROD` | 1 (1/2 chance, last 14 ticks) | 0 | uniform ±0.1 each axis | `StarForgeRenderer.spawnParticles` | `instantSpell` with same uniform velocity | END_ROD at focus |
| `client/star/HarvesterClient.java:68` | `DustParticleOptions(object colour, 0.7)` | 1 | 0 | fixed `dir * (-dist/12)` | `sky/client/SkyHarvesterRenderer.spawnDust` | `reddust` RGB args, no size, no motion | `DustFX` object colour, size 0.7, velocity toward lens |
| `client/star/StarQuarryRenderer.java:238` | `REVERSE_PORTAL` | 1 per flying block per tick (`p<0.9`) | 0 | fixed `(star-pos)*0.05` | `sky/client/StarQuarryRenderer.flights` | `portal` same velocity | REVERSE_PORTAL |
| `gear/StarAnvilBlock.java:66` | `WAX_ON` | 1 (1/40 tick ambient) | 0 | `(0, 0.6+rand*0.4, 0)` | `forge/BlockStarAnvil.randomDisplayTick` | `enchantmenttable`, same place/velocity | nearest 1.7.10 kind: `enchantmenttable` (no WAX_ON in 1.7.10) |
| `gear/StarAnvilMenu.java:189` resonance | `REVERSE_PORTAL` | 40 | 0.35, 0.25, 0.35 | 0.08 | `BlockStarAnvil.playResonanceEffects` | `portal` 20 spread .35,.25,.35 + `enchantmenttable` 10, speed .05 | REVERSE_PORTAL 40 |
| `gear/StarAnvilMenu.java:205` wings | `END_ROD` | 30 | 0.4, 0.2, 0.4 | 0.05 | `BlockStarAnvil.playUpgradeEffects` (WINGS) | `enchantmenttable` 30, y+1.0, spread .35,.25,.35 | END_ROD 30 at y+1.1 |
| `gear/StarAnvilMenu.java:220` omni | `ENCHANT` | 40 | 0.4, 0.3, 0.4 | 0.6 | `BlockStarAnvil.playUpgradeEffects` (OMNI/MODULE) | `enchantmenttable` 40, y+1.0, spread .35,.25,.35 speed .05 | ENCHANT 40 at y+1.1 |
| `gear/StarAnvilMenu.java:243` tier < 5 | `END_ROD` | 30 | 0.3, 0.2, 0.3 | 0.05 | `BlockStarAnvil.playUpgradeEffects` (TIER) | `enchantmenttable` 30, y+1.0, spread .35,.25,.35 | END_ROD 30 at y+1.1 |
| `gear/StarAnvilMenu.java:243` tier 5 | `REVERSE_PORTAL` | 30 | 0.3, 0.2, 0.3 | 0.05 | same | `portal` 30, y+1.0, spread .35,.25,.35 | REVERSE_PORTAL 30 at y+1.1 |
| `gear/BladeAbilities.java:240` sun flash | `FLASH` | 1 | 0, 0, 0 | 0 | `gear/BladeAbilities.flash` | `hugeexplosion` 1 | FLASH 1 at eye+look*1.2 |
| `gear/BladeAbilities.java:246` sun flash | `END_ROD` | 40 × 1 | 0 | 0.01 | `BladeAbilities.flash` | 40 `portal` at cone points, 0 velocity | 40 END_ROD exact points, speed 0.01 |
| `gear/BladeAbilities.java:312` gravity | `REVERSE_PORTAL` | 36 × 2 | 0.1, 0.1, 0.1 | 0.02 | `BladeAbilities.gravity` | 36 `portal` ×1, spread 0.1, speed 0.1 | 36 REVERSE_PORTAL ×2, speed 0.02 |
| `gear/BladeAbilities.java:324` gravity | `SQUID_INK` | 12 | 0.3, 0.3, 0.3 | 0.05 | missing | none | SQUID_INK 12 at target y+0.6 |
| `gear/BladeAbilities.java:361` time stop | `REVERSE_PORTAL` | 64 × 3 | 0.1, 0.4, 0.1 | 0.0 | `BladeAbilities.timeStop` | 64 `portal` ×1, spread 0.1,0.4,0.1, speed 0.1 | 64 REVERSE_PORTAL ×3, speed 0 |
| `gear/BowAbilities.java:145` gravity pulse | `REVERSE_PORTAL` | 28 × 2 | 0.1, 0.1, 0.1 | 0.02 | `BowAbilities.gravityPulse` | 18 `portal` ×1, speed 0 | 28 REVERSE_PORTAL ×2 |
| `gear/BowAbilities.java:149` gravity pulse | `SQUID_INK` | 10 | 0.3, 0.3, 0.3 | 0.05 | missing | none | SQUID_INK 10 at y+0.4 |
| `gear/ExoEvents.java:92` core heat | dust WARM `#FF7326`, 0.7 | 2 / 20 ticks | 0.25, 0.3, 0.25 | 0 | `ExoEvents` tick | missing | DustFX WARM 2 at y+0.6 |
| `gear/ExoEvents.java:242` core heat hurt | dust WARM, 0.7 | 4 | 0.3, 0.4, 0.3 | 0 | `ExoEvents.onHurt` | missing | DustFX WARM 4 at y+0.5 |
| `gear/ExoEvents.java:275` star hull | dust PLASMA `#59A6FF`, 1.3 | min(12, 2+absorbed) | 0.35, 0.5, 0.35 | 0 | `ExoEvents.onHurt` hull | missing | DustFX PLASMA at height*0.55 |
| `gear/ExoEvents.java:302` plasma shield flash | dust PLASMA, 1.3 | 40 × 1 | 0 | 0 | `ExoEvents.flash` | 20 `portal` around player | 40 DustFX PLASMA on sphere (x±0.9, y±1.1, z±0.9), exact positions |
| `gear/ExoEvents.java:305` plasma shield flash | `ELECTRIC_SPARK` | 12 | 0.5, 0.6, 0.5 | 0.15 | missing | none | ELECTRIC_SPARK 12 at player centre |
| `gear/ExoEvents.java:323` gravity boots fall | `REVERSE_PORTAL` | 12 | 0.4, 0.05, 0.4 | 0.02 | `ExoEvents.onFall` | 12 `portal` random cube | REVERSE_PORTAL 12 at y+0.1 |
| `gear/ExoEvents.java:369` event horizon slow | `REVERSE_PORTAL` | 10 | 2.0, 0.6, 2.0 | 0.01 | `ExoEvents.horizon` | 10 `portal` random box | REVERSE_PORTAL 10 at centre |
| `gear/ExoEvents.java:381` swallow | `REVERSE_PORTAL` | 14 | 0.15, 0.15, 0.15 | 0.06 | `ExoEvents.swallow` | 14 `portal` random cube | REVERSE_PORTAL 14 |
| `gear/ExoEvents.java:382` swallow | `SQUID_INK` | 3 | 0.05, 0.05, 0.05 | 0 | `ExoEvents.swallow` | 1 `smoke` | SQUID_INK 3 |
| `gear/GearEvents.java:111` vein | `REVERSE_PORTAL` | 6 per block | 0.3, 0.3, 0.3 | 0.05 | `GearEvents.onBreak` | missing | REVERSE_PORTAL 6 at each broken block |
| `gear/GearEvents.java:122` vein end | `SQUID_INK` | 20 | 0.25, 0.25, 0.25 | 0.02 | missing | none | SQUID_INK 20 at origin |
| `gear/GearEvents.java:123` vein end | `PORTAL` | 60 | 1.2, 1.2, 1.2 | 0.6 | missing | none | PORTAL 60 at origin |
| `gear/GearEvents.java:323` autosmelt | `FLAME` | 4 | 0.2, 0.2, 0.2 | 0.01 | `GearEvents.onHarvestDrops` | missing | FLAME 4 |
| `gear/GearEvents.java:358` network drops | `ELECTRIC_SPARK` | 3 | 0.2, 0.2, 0.2 | 0.05 | `GearEvents.onHarvestDrops` | `portal` 1 speed 0 | ELECTRIC_SPARK 3 |
| `gear/ModuleEvents.java:343` crit | `CRIT` | 10 | 0.3, 0.3, 0.3 | 0.2 | `ModuleEvents.onHurt` | 8 `crit` uniform ±0.5, speed 0 | CRIT 10 at target height*0.6 |
| `gear/ModuleEvents.java:384` drill light | `END_ROD` | 6 | 0.2, 0.2, 0.2 | 0.02 | `ModuleEvents.light` | `portal` 1 | END_ROD 6 at placed light |
| `gear/PlasmaSickleEntity.java:113` strike | `SOUL_FIRE_FLAME` | 14 | 0.25, 0.35, 0.25 | 0.08 | `PlasmaSickleEntity.strike` | 12 `flame` uniform cube | FLAME (1.7.10 closest) 14 |
| `gear/PlasmaSickleEntity.java:114` strike | `ELECTRIC_SPARK` | 18 | 0.3, 0.4, 0.3 | 0.35 | missing | none | ELECTRIC_SPARK 18 |
| `gear/PlasmaSickleEntity.java:115` strike | `END_ROD` | 6 | 0.2, 0.3, 0.2 | 0.12 | missing | none | END_ROD 6 |
| `gear/PlasmaSickleEntity.java:148` arc | `ELECTRIC_SPARK`/`SOUL_FIRE_FLAME` alternating | 1 per point | 0 | 0 | `PlasmaSickleEntity.arc` | `portal` 1 per point, no jitter | alternating kinds with original sin*0.25 jitter |
| `gear/PlasmaSickleEntity.java:157` vanish | `SOUL_FIRE_FLAME` | 16 × count 0 fixed | `(cos, 0.05, sin)` | 0.18 | `PlasmaSickleEntity.vanish` | 16 `portal` with velocity | FLAME 16 fixed tangent velocity |
| `gear/PlasmaSickleEntity.java:160` vanish | `ELECTRIC_SPARK` | 14 | 0.3, 0.1, 0.3 | 0.25 | missing | none | ELECTRIC_SPARK 14 |
| `gear/PlasmaSickleEntity.java:178` trail | `SOUL_FIRE_FLAME` | 9 × count 1 fixed | 0 | fixed `-dir*0.02` | `PlasmaSickleEntity.trail` | 9 `reddust` RGB, velocity ignored | FLAME 9 fixed velocity |
| `gear/PlasmaSickleEntity.java:183` trail | `GLOW` | 2 × 1 | 0 | 0 | `PlasmaSickleEntity.trail` | 1 `portal` at centre | `magicCrit` (closest) 2 at sides |
| `gear/PlasmaSickleEntity.java:186` trail | `ELECTRIC_SPARK` | 1 | 0 | 0 | `PlasmaSickleEntity.trail` | 1 `portal` at centre | ELECTRIC_SPARK 1 |
| `gear/PlasmaSickleEntity.java:188` trail | `END_ROD` | 1 (1/2 chance) | 0 | fixed `-dir*0.05, 0.01` | `PlasmaSickleEntity.trail` | 1 `magicCrit` (1/2 chance), velocity ignored | END_ROD 1 fixed velocity |
| `gear/ShieldEvents.java:129` plasma push | `ELECTRIC_SPARK` | 12 | 0.3, 0.3, 0.3 | 0.2 | `ShieldEvents.onHurt` | `reddust` 1 | ELECTRIC_SPARK 12 at attacker |
| `gear/ShieldEvents.java:140` shield flash | `FLASH` | 1 | 0 | 0 | `ShieldEvents.flash` | `portal` 1 | FLASH 1 |
| `gear/ShieldEvents.java:141` shield flash | `END_ROD` | 10 | 0.2, 0.3, 0.2 | 0.08 | `ShieldEvents.flash` | 10 `magicCrit` random box | END_ROD 10 |
| `gear/ShieldEvents.java:162` nova | `END_ROD` | 40 | 1.2, 0.6, 1.2 | 0.15 | `ShieldEvents.flash` | 24 `magicCrit` random box | END_ROD 40 |
| `gear/StarArrowEntity.java:227` trail | `DustParticleOptions(tier, 0.8/0.5)` | 3 bolt / 1 | 0 | 0 | `StarArrowEntity.trail` | `portal`/`flame`/`magicCrit`, no tier colour | DustFX tier colour (bolt .8 else .5), 3/1 |
| `gear/StarArrowEntity.java:239` trail | `ELECTRIC_SPARK` | 1 (1/2, bolt) | 0 | 0 | missing | none | ELECTRIC_SPARK 1 |
| `gear/StarArrowEntity.java:243` trail | `REVERSE_PORTAL` | 1 (1/2, gravity) | 0 | 0 | missing | none | REVERSE_PORTAL 1 |
| `gear/StarArrowEntity.java:306` bolt hit | `ELECTRIC_SPARK` | 6 | 0.2, 0.3, 0.2 | 0.1 | `StarArrowEntity.hitEntity` | missing | ELECTRIC_SPARK 6 |
| `gear/StarArrowEntity.java:355` vanish | dust tier bright, 0.8 | 6 | 0.15, 0.15, 0.15 | 0 | `StarArrowEntity.vanish` | `portal` 6 spread .3 | DustFX tier colour true, size .8, 6 |
| `gear/StarArrowEntity.java:356` vanish | `ELECTRIC_SPARK` | 4 | 0.1, 0.1, 0.1 | 0.08 | missing | none | ELECTRIC_SPARK 4 |
| `gear/TimeStop.java:46` frozen marker | `REVERSE_PORTAL` | 3 | width*0.4, height*0.3, width*0.4 | 0 | `TimeStop.onLivingUpdate` | 3 `portal` uniform cube | REVERSE_PORTAL 3 |
| `network/SccSparks.java:34` idle | dust CYAN `#5FC9F8`, 0.7 | 1 | 0 | 0 | new `sparks/SccSparks`; controller tick | none | DustFX CYAN 1 at random x/z, y+1.02 |
| `network/SccSparks.java:34` done | dust CYAN, 0.7 + `END_ROD` | 8 + 1 | .22,.12,.22 and .05,.05,.05 | .02 and .01 | new `SccSparks`; `OrderExecution` success | none | DustFX 8 + END_ROD 1 |
| `network/UpgradeEffect.java` + `client/UpgradeFxClient.java` | FLASH/EXPLOSION/ELECTRIC_SPARK/DUST fade/END_ROD/ENCHANT over 19 ticks | see §1.2 | | | `tier/UpgradeEffect`, `client/sparks/UpgradeFxClient` | only level event 2001, no colour wave | full 19-tick client animation (full/reduced/off) |

### 1.2 UpgradeFxClient frames (original exact numbers)

| Frame | Particle | Count / radius | Spread | Speed |
|---|---|---|---:|---:|
| 0 | `FLASH` | 1 at centre | 0 | 0 |
| 0 | `EXPLOSION` | 1 at y+0.45; +2 at ±0.45 when full | 0 | 0 |
| 0 | `ELECTRIC_SPARK` | 16 full / 6 reduced | .3,.3,.3 | .4 |
| 0..7 | Dust fade (`to,to`, size max(.6, 1.7-t*.15)) | ring radius .35+t*.28, 12 full / 6 reduced every 2nd tick | 0 | 0 |
| 0..7 full | same dust | 6 sphere points (Fibonacci) per wave | 0 | 0 |
| 6, 12 full | Dust fade (`to,to`, 1.4) | ring .4, count 10 | 0 | 0 |
| 6, 12 full | `END_ROD` | 4 | .2,.2,.2 | .04 |
| 0..10 | Dust transition (`from`→`to`, 1.0) | 1 reduced / 3 full, r=.32, y=.2+t*.16 | 0 | 0 |
| 8..17 | `ENCHANT` | 1 reduced / 2 full, r=1.8, y ±.3, velocity toward centre | fixed | fixed |

### 1.3 Other original sites in classes not yet ported (study only)

These features have no 1.7.10 port in this tree; they are listed so the table covers every
original `ParticleTypes.` call from `grep -rnE "ParticleTypes\."`. None is implemented here.

| Original file | Particles (count/spread/speed where known) |
|---|---|
| `client/WormholeFx.java` | `PORTAL` |
| `client/cosmos/LiftClient.java` | `END_ROD` every 2nd ride tick |
| `client/cosmos/MeteorClient.java` | `FLAME`, `LARGE_SMOKE`, `LAVA`, `END_ROD` |
| `cosmos/MeteoriteBlock.java` | `LARGE_SMOKE` 12/.3,.2,.3/.02; `END_ROD`; `CAMPFIRE_SIGNAL_SMOKE`; `LAVA`; `SMALL_FLAME` |
| `cosmos/Meteors.java` | `FLASH` 1; `END_ROD` 50/.3/.25; `FIREWORK` 30/.4/.15 and 40/.8/.12; `EXPLOSION_EMITTER` 1; `LAVA` 30/.3/.2; `LARGE_SMOKE` 40/.4/.06 and 20/.6/.04; `FLAME` 40/.3/.08 and 20/.6/.06 |
| `client/gear/ExoFx.java` | ambient `SMALL_FLAME`/dust/`END_ROD`/`ELECTRIC_SPARK`/`REVERSE_PORTAL`/`PORTAL`/`FLAME`/`SOUL_FIRE_FLAME` (see rows 1.1 for server ExoEvents) |
| `client/gear/GearLook.java` | block break particle, `CRIT`, `ELECTRIC_SPARK`, dust 0.45/0.3-0.5/0.7 |
| `client/gear/OrbitLook.java` | `END_ROD` orbit trail, dust 0.35/0.6 |
| `client/star/CradleClient.java` | dust colour per stage (0.8), `END_ROD`, `REVERSE_PORTAL` |
| `gear/ConstellationPedestalBlock.java` | `END_ROD` 20/.35,.3,.35/.03 |
| `gear/Gauntlet.java` | `REVERSE_PORTAL` (1, 16/.3/.05) |
| `gear/GravityGrenadeEntity.java` | `SMOKE` 12/.2/.02; `REVERSE_PORTAL` 30/.3/.3 and orbit; `PORTAL`; `END_ROD` |
| `gear/LittleStarEntity.java` | `END_ROD` 6/.15/.02 and 3/.1/.02 |
| `gear/LittleStarItem.java` | `END_ROD` 12/.2/.04 |
| `gear/MiniSunEntity.java` | `END_ROD` 16/.3/.05 |
| `gear/OrbitTicker.java` | `HEART`, `ELECTRIC_SPARK`, `HAPPY_VILLAGER`, `WAX_OFF`, `END_ROD` |
| `gear/StarBoltEntity.java` | `END_ROD`, `WAX_OFF`, `CRIT` 4/.1/.1 |
| `gear/StarBubbleItem.java` | `END_ROD` 20 |
| `gear/StarLassoItem.java` | `END_ROD` 20 |
| `network/WormholeGateBlock.java` | `PORTAL` |
| `network/WormholePortalEntity.java` | `REVERSE_PORTAL`, `PORTAL`, `ELECTRIC_SPARK` |
| `network/WormholeTravel.java` | `PORTAL`/`REVERSE_PORTAL` 60/.35,.8,.35/.9 or .08; `DRAGON_BREATH` 14/.25,.5,.25/.01 |

## 2. Every particle call of the 1.7.10 port (`git grep` before this task)

45 calls plus the helpers:

| Ours (file: line / method) | Today | Original counterpart | Must use |
|---|---|---|---|
| `forge/ForgeSounds.burst` (10 `func_147487_a`) | `enchantmenttable`/`portal`/`hugeexplosion`/`flame`/`largesmoke` | StarBurstPayload kinds 1..4 | replaced by `StarBurstPayload.send`; no vanilla `func_147487_a` left |
| `forge/TileEntityStarForge.java:426,628` | calls `ForgeSounds.burst(1 / burstKind)` | STARBURST_PAYLOAD kind 1, kind 2/3/4 | `StarBurstPayload.send(world, x+.5, y+.6 or 1.6, z+.5, kind)` (64 blocks) |
| `forge/BlockStarAnvil.java:171` | `enchantmenttable` at y+1.02 | WAX_ON 1 upward | mapped `enchantmenttable` (closest 1.7.10) |
| `forge/BlockStarAnvil.java:181` | `enchantmenttable` 30 spread .35,.25,.35 speed .05 | END_ROD 30 .4,.2,.4 .05 at y+1.1 | `Sparks.burst(END_ROD, x+.5, y+1.1, z+.5, 30, .4,.2,.4, .05)` |
| `forge/BlockStarAnvil.java:184` | `enchantmenttable` 40 spread .35,.25,.35 speed .05 | ENCHANT 40 .4,.3,.4 .6 at y+1.1 | `Sparks.burst(ENCHANT, x+.5, y+1.1, z+.5, 40, .4,.3,.4, .6)` |
| `forge/BlockStarAnvil.java:187` | `portal`/`enchantmenttable` 30 spread .35,.25,.35 .05 | REVERSE_PORTAL (tier 5) / END_ROD 30 .3,.2,.3 .05 at y+1.1 | `Sparks.burst(kind, x+.5, y+1.1, z+.5, 30, .3,.2,.3, .05)` |
| `forge/BlockStarAnvil.java:197-198` | `portal` 20 + `enchantmenttable` 10 spread .35,.25,.35 .05 | REVERSE_PORTAL 40 .35,.25,.35 .08 at y+1.1 | `Sparks.burst(REVERSE_PORTAL, x+.5, y+1.1, z+.5, 40, .35,.25,.35, .08)` |
| `forge/BlockStarAnvil.java:206` | `enchantmenttable` 16 spread .35,.25,.35 .05 | port-only module removal (no original) | document; use END_ROD 16 same numbers (bright, no original row) |
| `forge/BlockStarAnvil.java:216` | `WorldServer.func_147487_a` helper | — | deleted; callers use `Sparks` |
| `forge/BlockStarForge.java:219` | `portal`/`enchantmenttable` ambient | no original ambient (original has none) | remove `randomDisplayTick` override |
| `forge/client/StarForgeRenderer.java:615,633,644` | `reddust`/`portal`/`instantSpell` | ForgeClient dust/REVERSE_PORTAL/END_ROD | client `SparkClient` direct: moving dust .6, REVERSE_PORTAL, END_ROD |
| `sky/SkyHarvesterWorldImpl.java:222` | `ForgeSounds.burst(...,1)` always | StarBurstPayload kind 0 at y+1.5 and (great) y+lensY | `StarBurstPayload.send(...,0)` twice for great; no kind 1 |
| `sky/client/SkyHarvesterRenderer.java:589` | `reddust` no speed/size | HarvesterClient dust object colour .7 toward lens | client `SparkClient.dust` size .7 with velocity |
| `sky/client/StarQuarryRenderer.java:417` | `portal` | REVERSE_PORTAL fixed speed | client `SparkClient.spawn` REVERSE_PORTAL |
| `gear/BladeAbilities.java:290,301` | `hugeexplosion`, 40 `portal` | FLASH + 40 END_ROD | as §1.1 |
| `gear/BladeAbilities.java:397` | 36 `portal` ×1 | 36 REVERSE_PORTAL ×2 + SQUID_INK 12 | as §1.1 |
| `gear/BladeAbilities.java:509` | 64 `portal` ×1 | 64 REVERSE_PORTAL ×3 | as §1.1 |
| `gear/BowAbilities.java:189` | 18 `portal` | 28 REVERSE_PORTAL ×2 + SQUID_INK 10 | as §1.1 |
| `gear/ExoEvents.java:174` | 20 `portal` | 40 PLASMA dust + 12 ELECTRIC_SPARK | as §1.1 |
| `gear/ExoEvents.java:203` | 12 `portal` | REVERSE_PORTAL 12 | as §1.1 |
| `gear/ExoEvents.java:415,424` | 14 `portal` + `smoke` | REVERSE_PORTAL 14 + SQUID_INK 3 | as §1.1 |
| `gear/ExoEvents.java:504` | 10 `portal` | REVERSE_PORTAL 10 | as §1.1 |
| `gear/GearEvents.java:245` | `portal` 1 | ELECTRIC_SPARK 3 | `Sparks.burst(ELECTRIC_SPARK, ...)` |
| `gear/ModuleEvents.java:346` | 8 `crit` | CRIT 10 | `Sparks.burst(CRIT, ...)` |
| `gear/ModuleEvents.java:447` | `portal` 1 | END_ROD 6 | `Sparks.burst(END_ROD, ...)` |
| `gear/PlasmaSickleEntity.java:202` | 12 `flame` | SOUL_FIRE_FLAME 14 + ELECTRIC_SPARK 18 + END_ROD 6 | three `Sparks.burst` calls (FLAME/SOUL_FIRE_FLAME mapped to `flame`) |
| `gear/PlasmaSickleEntity.java:232` | `portal` | alternating ELECTRIC_SPARK/SOUL_FIRE_FLAME | `Sparks.burst` per point |
| `gear/PlasmaSickleEntity.java:240` | 16 `portal` | 16 fixed SOUL_FIRE_FLAME count 0 | `Sparks.burst(...,0,cos,.05,sin,.18)` |
| `gear/PlasmaSickleEntity.java:263-281` | `reddust`/`portal`/`magicCrit` | SOUL_FIRE_FLAME×9/GLOW×2/ELECTRIC_SPARK/END_ROD | client `SparkClient` direct |
| `gear/ShieldEvents.java:137` | `reddust` 1 | ELECTRIC_SPARK 12 | `Sparks.burst(ELECTRIC_SPARK, ...)` |
| `gear/ShieldEvents.java:225,227,266` | `portal` 1 + 10 + 24 `magicCrit` | FLASH 1 + END_ROD 10 + END_ROD 40 | three `Sparks.burst` calls |
| `gear/StarArrowEntity.java:227` | 4 `bubble` | not in original (vanilla arrow water) | leave vanilla `bubble` (documented) |
| `gear/StarArrowEntity.java:436` | `portal` 6 | dust 6 + ELECTRIC_SPARK 4 | `Sparks.dust` + `Sparks.burst` |
| `gear/StarArrowEntity.java:455` | `flame`/`portal`/`magicCrit` trail | dust/ELECTRIC_SPARK/REVERSE_PORTAL | client `SparkClient` direct |
| `gear/StarArrowEntity.java:306` (missing today) | — | ELECTRIC_SPARK 6 | add in `hitEntity` bolt branch |
| `gear/TimeStop.java:79` | 3 `portal` | REVERSE_PORTAL 3 | `Sparks.burst(REVERSE_PORTAL, ...)` |
| `tier/UpgradeEffect` (event 2001 only) | no particle burst | UpgradeFxPayload + UpgradeFxClient | server 19-tick queue + `UpgradeFxMessage` + client `UpgradeFxClient` |
| `sparks/SccSparks` (new) | none | network idle/done dust + END_ROD | call from controller tick and successful direct order |
| `forge/client/StarForgeRenderer.spawnParticles` etc. | see rows | | |

## 3. New client particles and dust

All four spark particles:

- live in `client/sparks`, extend `EntityFX`, return layer 0 (game `particles.png`), set
  `getBrightnessForRender` to `0xF000F0` (full brightness), no collision (position is updated
  directly, never `moveEntity`), never bind a texture and restore nothing because the game's
  particle layer owns the texture/GL state;
- use the pure `sparks/SparkMath` for every life/scale/colour/movement number so tests run
  without a window.

| Kind | Life | Size | Gravity / friction | Movement | Shrink / fade |
|---|---|---|---|---|---|
| `END_ROD` | `6..9` ticks (`6 + rand(4)`) | `particleScale *= 0.75` | 0 / 0.96 | `pos += vel; vel *= 0.96` | 8 spark frames 167→160; alpha 1 then fades in second half; colour white→warm white `#FFF2D8` |
| `ELECTRIC_SPARK` | `4..7` ticks (`4 + rand(4)`) | `particleScale *= 0.75` | 0 / 0.96 | same | 8 spark frames; colour white→ice blue `#A8E8FF`; fades like END_ROD |
| `REVERSE_PORTAL` | `30..39` ticks | base `(0.5..0.7)*0.75` | 0 / analytic | `pos = start + vel * ease(p)`, `ease = p²`, starts at start, ends at `start+vel` (away) | shrinks `scale *= (1-p)²`; frames 7→0; white→portal purple `#9B4DFF` |
| `FLASH` | 4 ticks | base scale 15 (`3` blocks full) | 0 / none | stationary | shrinks `1-p`; alpha `1-p`; white cloud frame 7, full bright |
| `DUST` (`DustFX`) | `max(1, (int)(8/(rand*.8+.2)*size))` | `particleScale *= 0.75*size` | 0 / 0.96 | `pos += vel; vel *= 0.96`, incoming speed scaled `0.1` like 1.21 `DustParticle` | frames 7→0; fixed RGB or `from→to` with `f = p²` (`DustColorTransitionOptions`); no fullbright (world light) |

`DustFX` size, colour and transition are one helper (`SparkClient.dust`,
`SparkClient.dustFade`); `reddust` is no longer used for any original dust call.

## 4. Settings, limits and layers

- `StarRender.anim()` reads the client property `starAnimations` (`true` by default,
  `scc_unofficial-client.properties`). Star bursts (`StarBurstPayload` messages carry a `star`
  flag), Star Forge charge dust/collapse/supernova, Sky Harvester dust and Star Quarry
  singularity particles are skipped when it is off. The sky renderer's time is 0 when off.
- Game setting `gameSettings.particleSetting` is respected for every new particle (and direct
  vanilla particle spawned by our helper): `0` all, `1` decreased -> each particle has a 1/3
  chance to be skipped (vanilla 1.7.10 rule), `2` minimal -> no particles. Pure rule:
  `SparkMath.particleAllowed(setting, roll)`.
- `UpgradeFxClient` also reads `upgradeParticles` (`full`/`reduced`/`off`, default `reduced`
  like the original): `off` starts nothing; `reduced` or more than 3 running shots halves the
  waves and skips alternating ticks as in §1.2.
- The server never sends an invalid `SparkMessage` (NaN dropped, count clamped to
  `0..512`, spread to ±32, speed 0..4, colour masked, size 0.05..8). The client validates the
  raw bytes again (`SparkMessage.isValid`) before touching `EffectRenderer`.
- Only nearby players in the same `WorldServer` receive a burst: Euclidean distance from the
  player's feet to the burst point ≤ 64 blocks, as `StarBurstPayload.send` did. This is wider
  than vanilla 1.7.10 `WorldServer.func_147487_a` (16 blocks) and is why server effects use the
  small `sparks` packet instead of vanilla particles.

## 5. Reviewer checklist in the real game

Do each step and note what you saw (single player then a dedicated server with two clients):

1. **Star Forge formed**: build a Star Forge ring + 4 pylons. On completion, expect a burst
   of 60 bright electric sparks and 30 white end-rod sparks floating slowly and fading (not
   dark enchantment-table glyphs). Watch both clients at ≤ 64 blocks; a third client > 64
   blocks away must not see the burst. While charging, tier-coloured dust must move from each
   active pylon tip toward the focus; during `collapse` the last 36 ticks must show shrinking
   reverse portals moving toward the focus; during `supernova` the last 14 ticks add white end
   rods at the focus. Turn `starAnimations=false` in the client properties: no burst, no charge
   dust; turn particles to *Minimal*: no particles; *Decreased*: about two thirds of them.
2. **Sky Harvester formed**: place a harvester with lens; on forming expect 24 white end-rod
   sparks (small: one burst at y+1.5; Big/Huge: also one at the lens height). While beams hit
   objects, dust in each object colour (size 0.7) must drift from the beam point toward the
   lens. With `starAnimations=false` none appears.
3. **Star Quarry singularity**: a Singularity quarry pulling blocks must show shrinking purple
   reverse portals leaving each flying block toward the star, once per tick, only before 90 %
   of the flight.
4. **Star Anvil**: ambient one spark every ~40 ticks; resonance +1 (40 reverse portals, purple,
   around the anvil top); install wings (30 end rods, spread .4/.2/.4); install Omni Mining /
   module (40 enchanting glyphs, wide spread, speed .6); upgrade tier 1→2..4→5 (30 end rods),
   neutron→singularity (30 reverse portals).
5. **Gear abilities**: Sun Flash (big white flash at the aimed point + 40 white end rods in a
   cone); Gravity strike (36 ring bursts ×2 purple reverse portals + 12 ink puffs); Time Stop
   (64 ring spots ×3 purple reverse portals; frozen mobs show 3 reverse portals every 8 ticks);
   Gravity Arrow (28 ring spots ×2 reverse portals + 10 ink puffs); Plasma Sickle (14 blue
   flames + 18 electric sparks + 6 end rods on hit; 9 blue flames/2 glow sparks/1 electric
   spark/optional end rod trail; 16 fixed tangent flames on vanish); Shield (flash + 10 end
   rods; Nova + 40 end rods; plasma push 12 electric sparks); Star Arrow (coloured dust trail,
   bolt electric spark, gravity reverse portal, vanish dust + 4 electric sparks); Exo armour
   (plasma shield 40 blue dust on a sphere + 12 electric sparks; fall 12 reverse portals;
   event horizon swallow 14 reverse portals + 3 ink puffs; star hull/core heat blue/orange
   dust); Drill vein (6 reverse portals per block, 20 ink + 60 vanilla portals at the end);
   autosmelt 4 flames; network pickup 3 electric sparks; crit 10 crit sparks; drill light 6 end
   rods.
6. **Network sparks**: an online Calculator Controller emits one cyan dust every ~140 ticks;
   one terminal order executed directly shows 8 cyan dust + 1 end rod at the terminal.
7. **Tier upgrade**: use a tier stone on any SCC block. Expect, at the block, the 19-tick
   animation (flash + explosions + electric sparks at frame 0, expanding coloured dust rings,
   spiralling dust, enchanting glyphs pulling inward, end rods at frames 6/12) and the three
   sounds at ticks 0/2/18. Check `upgradeParticles=off` hides it and `reduced` halves it.
8. **GL check**: with F3 open or a debug mod, no texture should stay bound after particle
   rendering (it is the vanilla particle layer's texture as before), and no crash occurs when
   switching dimensions, reloading chunks, or when a particle is spawned by a dedicated server
   without client classes (`ServerSideTest`).

## 6. Implementation notes (sparks task)

- `sparks/StarBurstPayload`, `sparks/Sparks`, the `SparkMessage`/`UpgradeFxMessage` packets and
  the separate `scc_unofficial_sparks` channel (`sparks/SparkNetwork`) implement the 64-block
  server-to-client contract; `forge/ForgeSounds.burst` now delegates to
  `StarBurstPayload.send`, and `sky/SkyHarvesterWorldImpl.burst` sends kind 0 for both jobs
  (at `y+1.5` and for the great harvester at `y+lensHeight`).
- `gear/ExoEvents` sends its hull and plasma dust with the WARM/PLASMA colours and sizes above;
  `gear/StarArrowEntity.trail` and `gear/PlasmaSickleEntity.trail` are `@SideOnly(CLIENT)`
  helpers (the 1.7.10 server never calls them), so common classes do not reference client
  classes in server-loaded bytecode.
- `tier/TierUpgrades.swap(World, ...)` now starts `UpgradeEffect.play` after a successful swap,
  so both a tier stone (`useOn`) and the Controller network upgrade path play the 19-tick
  upgrade effect exactly once; `forge/TileEntityStarForge` calls `StarBurstPayload.send`
  directly for `FORGE_FORMED` and the finish kinds.
- `BlockStarAnvil.playModuleEffects` (port-only module removal, no original counterpart) uses
  END_ROD 16 with spread `.35/.25/.35` and speed `.05` at `y+1.1`, as recorded in §2.
  `BlockStarAnvil.randomDisplayTick` keeps the mapped `enchantmenttable` WAX_ON and
  `gear/StarArrowEntity` keeps the port's vanilla water `bubble` loop.
- Client settings live in the existing `scc_unofficial-client.properties` through
  `TerminalPreferences`: `starAnimations` (default `true`) and `upgradeParticles`
  (`full`/`reduced`/`off`, default `reduced`).
