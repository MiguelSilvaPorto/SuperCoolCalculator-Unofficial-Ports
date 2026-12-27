# Gear and module client visuals

This study covers every class in `de/scc/calculator/client/gear/` of Super Cool Calculator
1.7.3 (MIT, XxRonaldxX) and what the 1.7.10 port does with its numbers. It is the reference
for the gear-visuals task: client UI and particles only, no gameplay rules. The server-side
gear rules are described in [stellar-gear.md](stellar-gear.md) and
[stellar-modules.md](stellar-modules.md), item models in [item-models.md](item-models.md),
particles in [sparks.md](sparks.md), worn models in [worn-armour.md](worn-armour.md) and
sounds in [sounds.md](sounds.md).

Sources read:

- `.../scratchpad/scc/fonte-1.7.3/de/scc/calculator/client/gear/*.java`
- `.../scratchpad/scc/x/assets/scc/lang/{en_us,pt_br}.json` (key names and texts)
- `.../scratchpad/scc/x/assets/scc/models/item/star_shield*.json` and
  `.../scratchpad/scc/x/assets/scc/textures/entity/star_shield.png`
- port sources under `versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/`

Only SCC 1.7.3 code/assets are used; every adapted file has the SCC header and is listed in
`licenses/SuperCoolCalculator-1.7.3-LICENSE.txt`. The port never puts a client class in common
code. All new particles go through the existing `client/sparks` package (`SparkClient`,
`SparkKind`) and all new drawing restores the GL state it touches (matrix, attrib bits,
lightmap, bound texture, current colour), using buffers of at least 16 floats for any
`glGet*`.

## 1. Class-by-class map

Status legend: **ported** = behaviour and numbers in the port; **mapped** = existing port code
covers the original responsibility; **listed** = studied but not built in this port (its
gameplay system or 1.21-only hook is absent or explicitly deferred).

| Original class | What it draws / does, original numbers | Port status and files |
| --- | --- | --- |
| `GearLook` | Drill spin frames (max speed 0.025, accel 1e-4 / decel 4.166e-5 per ms, phase `% 4`, heat 0..1 at 1/1500 and 1/2000 per ms, hot frame >0.6), whir loop (volume 0.08+0.5*ratio, pitch 0.55+0.55*ratio+0.15*heat, start within 24 blocks, y+1), blade sparks (one in 4 ticks, 24 blocks = 576, 0.25..1 along blade, velocity ±0.02 / 0.01..0.03, electric every 3rd except tier 5, dust 0.3..0.5, tier colour pairs), drill bite particles (crumb 50 % + 2 sparks each tick, white/colour dust 0.45, tier 0 crit, every 3rd electric), attack arc (13 points, sine jitter 0.18, electric every 3rd, dust 0.7), ignite property (90 ms full then 90 ms half), held blade key `slot*8+tier` (-1 basic) | **ported**: `GearLook.java`, `GearLookMath.java`, `GearLookVisualsTest`. Spin/heat model and ignite property already lived in `itemmodel/{DrillSpinState,ItemModelClient,ItemModelRules}`. Sound stays only in `GearLook` (`LoopRules`, `DrillLoop`). Own mining detection uses crosshair BLOCK + left mouse down because `PlayerControllerMP.isHittingBlock` is private in 1.7.10. |
| `ExoFx` | Aura per tier: `GLOW={16758062,16738858,16765498,5031167,11836671,10774271}`, chances 3/4/5/4/2, dust sizes 0.5/0.6/0.5/0.5, portal tier 5; thrusters in tiers: flame, soul flame for tiers 3/4, tier 5 50 % dust 0.7, extra dust 1/3 at y-0.1 size 0.6; range 32 (1024), 16-block ArmorStand branch | **ported (players)**: `ExoFx.java`, `ExoFxRules.java`, `ExoFxRulesTest`. No ArmorStand in 1.7.10; no spectator mode in 1.7.10; fall-flying mapped to Exo wings elytra + flying. |
| `ExoClient` | Plasma Shield HUD: 3 diamonds at `guiWidth/2+91-4-i*9`, `guiHeight-rightHeight+4`, rows -3..3, half width `3-|row|`, edge `-15984077`, filled charged `-11559937`, filled empty `-10853773`, empty `1612722240`, shine `-1510145` at x, y-1..+1, +10 right height; keybinds `exo_settings`, `exo_gravity`, `orbit_toggle` | **ported (HUD only)**: `ExoClient.java`, `ExoClientTest`; registered on `RenderGameOverlayEvent.Post(AIR)`, creative/hideGUI/no-damage guard. Keybinds and Exo settings tabs are listed-only; settings are reached in port through sneak+use on the held Exo piece (`StellarGearScreen`/`GearPanel`). |
| `ExoArmorModel` | Loads `exo3d/<tier>.json`, texture 64/128/etc, pulse `min + (1-min)*(0.5+0.5*sin(age*speed))`, solid + glow passes, design texture tint, full bright 0xF000F0, part spin/bob/sway, only the piece slot visible | **ported**: `ExoArmorModel.java` (1.7.10 `ModelRenderer` implementation, cached display lists, no client classes in common code). Worn rendering and hologram rendering share it. |
| `ExoModelClient` | Chooses the model for worn Exo armour, wings layer and reload cache | **mapped**: `StellarExoItem.getArmorModel` + `ExoArmorModel.get` + `GearHologram`. No separate port class. |
| `ExoScreen` | Settings window with Armor/Tools tabs, 22px head, tab y 17, list y 34, sample every 20 ticks, power bars and tier colours | **mapped** in existing work: `StellarGearScreen.java`/`GearPanel.java` (single-piece settings, sneak+use or gear hook) and `StellarModuleScreen` (module window); see stellar-gear.md. No tabbed armor/tools overview in 1.7.10. |
| `GearClient` | Registers item properties (`tier/10`, `pulling`, `pull`), entity renderers, bow FOV modifier (`1 - clamp(ticks/drawTicks)^2 * 0.15`), swing packet on air click with Plasma Arc and energy >= 1000 when attack strength >= 0.9 | **ported/mapped**: `GearClient.java` (FOV via `FOVUpdateEvent` + `GearLookMath.bowFovReduction`, attack/click hook, renderer registration), `ItemModelClient` (tier/pull/ignite/drill properties in 1.7.10). Swing cooldown check is not available as `getAttackStrengthScale`; 1.7.10 has no 1.9 combat cooldown (documented deviation). |
| `GearPanel` | Effect rows `ROW=15`, toggles/buttons, link status, tooltips | **ported** in existing work: `GearPanel.java` (row height 15, all actions, link row, module button). |
| `StellarGearScreen` | Settings panel host (~250 wide, header 14, item slot, effect rows) | **ported** in existing work: `StellarGearScreen.java` (title, gear slot, panel, module button). |
| `PlasmaSickleRenderer` | 3 additive layers, colours `{-1,-8614744,-13090726}`, scale `1+min(0.35,(ticks+partial)*0.05)`, layer scale `*(1-i*0.1)`, z offset `i*0.45`, quads in local XZ, yaw `atan2(dx,dz)`, pitch `-asin(dy)`, y+0.25, full bright, no shadow | **ported**: `PlasmaSickleRenderer.java`, `PlasmaSickleEntity.getBrightnessForRender`; GL push/pop and texture/light restore. |
| `StarArrowRenderer` | Six tier textures `base, red_dwarf, yellow_star, blue_giant, neutron_star, singularity`, block light 15 | **ported**: `StarArrowRenderer.java` (cached textures, fullbright `StarArrowEntity.getBrightnessForRender`). |
| `StarShieldRenderer` | 3D ShieldModel boxes: handle texOffs(26,0) (-1,-3,-1) 2x6x6, plate texOffs(0,0) (-6,-11,-2) 12x22x1, texture 64x64, display transforms of `star_shield.json`/`star_shield_blocking.json`, blocking property, enchantment glint; GUI remains flat icon | **ported**: `StarShieldRenderer.java`, `StarShieldTransform.java`, `StarShieldTransformTest`, texture `assets/scc_unofficial/textures/entity/star_shield.png`. |
| `HammerPreview` | Cyan line edges colour (0.5, 0.91, 1.0, 0.75), line render type, cache key (pos, face, mode, tier, off, powered, gameTime), requires drill, not sneak, correct tool, Hammer active, no Black Hole vein, energy cap by `feCost(100)` (original approximation) | **ported, exact server loop**: `HammerPreview.java` + `GearMining.hammerTargets`/`limitHammerByEnergy`, `GearMiningHammerPreviewTest`. Preview outlines exactly the area blocks broken by the server (energy pre-check 100 FE, Efficiency +10 per level, Unbreaking discount, hardness-0 free blocks, creative, 3/5/7 wide and depth 1/3, plasma cutter, Black Hole redirect). |
| `ModuleHud` | HUD strip: cell 13, row 16, bottom available `guiWidth/2-91-12` else `guiWidth-8`, `cols=max(1,min(n,(available-3)/13))`, `rows=ceil(n/cols)`, box `cols*13+3` by `rows*16`, x right `guiWidth-w-4` else 4, y bottom `guiHeight-h-(right?4:52)` else 4; bg `1879443986`, top line `1090519039`, underline on colour alpha 0.9 / off `5923443` alpha 0.5, icon at +1,+2 scale 0.6875, off overlay `-1609558752`, roman scale 0.5 colour -1/-7497813, z 200; FX speed trail (sprint, not passenger, local 1/3 ticks, count min(3,level), white first then speed colour, size 0.55, push 0.3), jump ring (14, radius 0.55, y 0.05, speed 0.06, size 0.7, motionY > 0.3), glint (1/40, random armor slot head/chest/legs/feet heights 1.65/1.15/0.65/0.15 scaled max(0.3,height/1.8), dust 0.45, speed 0.01); settings moduleHud, moduleHudPos (4 corners), moduleFx | **ported**: `ModuleHud.java`, `ModuleHudRules.java`, `ModuleHudRulesTest`, `TerminalPreferences` keys + `TerminalModuleSettingsTest`, keybind `key.scc.module_menu` (unbound default, registered via `ClientRegistry`), texts added to `gear_lang`. 1.7.10 has no offhand, so `WHERE={2,3,4,5,0}`; gravity frame is identity so `GravityClient.toBody` rotations are the identity; no dev counters. |
| `ModuleQuickScreen` | Radial quick menu: radius `clamp(34+4*n,62,92)`, start angle -90°, hex radius 12 (+2 hover), hover radius 196, open 180 ms scale 0.6..1, bg `-2012936176`, glow rgb `7329023` alpha .25/.12, on hex `-267710440` + colour alpha .95 / off grey 5923443 alpha .7, pulse 500 ms ring 14+..26 alpha, off hex radius 10 `-1878521070`, roman scale .6 colour colour alpha1 / -7497813, centre disc 40 `-536145896` + ellipse alpha .4, hover texts colours -1642760/-7358519/-7497813/-8592501, title -9448193, hint -7497813, small scale .75 max 74px, left click toggles, right click closes, no pause | **ported**: `ModuleQuickScreen.java`; opens from the keybind; toggles with `GearModules.apply` + `GearNetwork.sendModuleAction`, `ModuleSounds.toggle/refused`. 1.7.10 primitives replace `StarFx` beams/ellipse with `line`/`disc`; no dev hooks. |
| `ModuleScreen` | Window layout: left 104, right 116, available row 21, installed row 40, socket radius 13 at angles -125,-55,0,55,125,180; stage hologram at cx, cy=`stageY+stageH*46%`, radius `min(stageH*0.36, stageW*0.32)`, yaw `time*1.6+dragYaw`; scanlines x ±0.75r, y -0.62r..+0.6r, floor `cy+min(44,stageH/3)`, cone alpha .035+.03*progress width `round(half*(1-progress*.75))`, stripes every 3px alpha .05, 6px band alpha .16*(1-i/6); tooltips, load bar, install/toggle/level/remove; drag yaw `+dx*2.5` | **ported**: `StellarModuleScreen.java`, `GearHologram.java`, `GearHologramRules.java`, `GearHologramRulesTest`. Stage uses `StarFx.stage`/`glow`/`disc`/`star`, hologram replaces flat icon (`addIcon` removed), tooltip "Drag to rotate", `mouseClickMove`/`mouseMovedOrUp` drag. |
| `GearHologram` | Armour target height/offset per piece head -4.5/11, chest 6/19, legs 16/17, feet 21.5/8; scale `radius/height*16`; transform `translate(cx,cy,120) scale rotateX(-12) rotateY(yaw) translate(-offset/16) scale(-1,1,-1)`; reset biped roots, age animation, base then design texture full bright. Other items: scale `radius*1.5`, rotateX(+12), rotateY(yaw), fixed display context. Scanline formulas above | **ported**: `GearHologram.java`, `GearHologramRules.java`; armour via `ExoArmorModel.resetHologramPose`/`renderHologram`; other gear via its registered `IItemRenderer` in `ENTITY` with `RenderItem.renderInFrame=true` (fixed context); flat icon fallback; model failure logged once. |
| `GearChargeWarning` | Every 20 ticks, slots head/chest/legs/feet/mainhand/offhand, ratio < 0.1 warns once, only ratio >= 0.25 re-arms, creative and setting off skip without clearing; keys `slot|item`; chime pitch 1.4 volume 0.35 + notice text | **ported/mapped**: `GearChargeWarning.java`, `gear/GearChargeRules.java`, `GearChargeWarningTest`. 1.7.10 has no offhand slot; warning is shown in chat (`addChatMessage`) instead of the absent `SccNotice` HUD; chime uses `SoundCues.CHARGE_WARNING_CHIME`. Clearing semantics corrected to match (only player null clears). `watched` covers `StellarGear.isGear`; Star Gadgets are listed-only. |
| `StarSightClient` | Helmet module ranges 8/16/24; rescan every 20 ticks or Manhattan > 4; scans cube ±range, sorts by distance, keeps nearest 400; ore box deflate 0.06, colour (1.0,0.82,0.35), alpha `0.85*(0.65+0.35*sin(ms/300))`; mobs within range: hostile (1.0,0.35,0.4) / passive (0.45,0.8,1.0), alpha 0.9; line width 2.5; depth test off, depth mask off, blend on, cull off; no drawnOres/firstOre? Original has debug drawnOres/drawnMobs/firstOre | **ported**: `StarSightClient.java`, `StarSightRules.java`, `StarSightRulesTest`. 1.7.10 has no `Blocks.ORES` tag: `BlockOre` + OreDictionary names starting with `ore`; no `Enemy`: `IMob` is hostile; no `BlockPos`: `GearMining.Pos`; world scan uses `world.blockExists(x,0,z)` before reading a column; world held by `WeakReference` and cleared on `WorldEvent.Unload`. Rendering now matches original (depth test off, blend on) after audit. |
| `StarWingsClient` | Elytra layer: texture `star_wings.png` + fullbright glow `star_wings_glow.png`, translate z +0.125, Wing model 10x20x2 inflate 1 at pivots ±5, textures 64x32, default ±15°, glide 20°/90°, crouch 40°/45° with y offset 3; key `exo_wings`, boost push, elytra/creative mode | **ported (rendering)**: `StarWingsRenderer.java`, `StarWingsModel.java`, `StarWingsTest` from existing work. Mode/boost toggles are in `GearPanel` (`ACT_WINGS_MODE`/`ACT_WINGS_BOOST`), not on a keybind. |
| `ModuleSounds` | Install (resonate + beacon), remove (beacon), toggle on (beacon+chime), toggle off (beacon+chime), refused (bass) | **ported** in existing work: `ModuleSounds.java` + sound cues. |
| `StarAnvilScreen` | Star Anvil container window (`PANEL_X=52`, `PANEL_Y=20`, resonance bar, gears/upgrades) | **mapped** (existing work): `forge/client/GuiStarAnvil.java`, simplified without `GearPanel` (see license). |
| `ChronoDialItemRenderer` / `ChronoDialRenderer` | Item scale 0.62; block model center y=16, orbit 7.4, day/time from game time `%72000`/`%24000`, voxel earth/moon/planets/ring, gold ribbon arcs, night colours `10134452/4870754`, weather clouds | **listed**: Chrono Dial block/item/entity and `StarVoxels`/`VoxelMesh` voxel pipeline are not ported in this task. |
| `ConstellationPedestalScreen` | 236x214 window, TEXT_X=104, combo colour 13073919, 7-slot ring with partner beams, stage 92x106, orbiting role stars radius 42 at 0.025 rad/tick | **listed**: orbit roles, pedestal menu and combo system are not ported. |
| `PlanetariumProjection` / `PlanetariumRenderer` / `PlanetariumScreen` | Projection range 12, dome 7, 48 orbit dots, 40 bg, refresh fixed 200/objects 10; renderer orbits `{2.9,2.4,8,0}`, `{4.3,1.5,-6,2.1}`, `{5.6,0.9,4,4.2}`, center y 9.5; screen list x6/y32/w112 row22 rows7 panel x124/y32 | **listed**: Planetarium block/menu/projection/star map are not ported. |
| `PocketScreen` / `PocketWheelScreen` | Pocket container screen; quick wheel inner30 outer72 dead-zone24 tap250ms, 9 slots/page, 1..9 keys, key/mouse release, block-aim guard | **listed**: Stellar Pocket item/menu/actions are not ported. |
| `GadgetClient` | Item properties for Star Gadgets bubble/shield, registers constellation/planetarium/pocket screens, grenade/star bolt/mini sun/little star renderers, shield client extension, orbit satellite rendering in `AFTER_ENTITIES` | **listed**: Star Gadgets, satellites, orbit sync, mini sun/little star entities, pocket/planetarium screens are not ported. |
| `GravityClient` | Gravity-frame rotation animation (300 ms turn, 420 ms roll, quintic ease), body/eye/camera/pose transforms, map of entity animations; used by ModuleHud/OrbitLook/ExoFx particle offsets | **listed**: 1.7.10 has no custom gravity frame; all effect offsets use the identity frame (up = Y). Gravity Boots gameplay effect itself exists server-side but no camera/body rotation. |
| `OrbitLook` | Satellite orbit styles orbit/halo/constellation (radius 0.42, y 2.18; radius 1.05, y 1.25+0.42 sin), scale 0.3/0.42/0.56 ±0.025, first-person offset, comet trail, orbit trail particles | **listed**: satellites/orbit sync not ported. |
| `LittleStarLight` / `LittleStarRenderer` | Little star voxel 0.068, halo 0.42, warm pool light REACH 6 colour 16762992, blink/sit/design, entity shadow | **listed**: Little Star entity and dynamic light system not ported. |
| `MiniSunRenderer` | Voxel sun unit 0.08, ring 0.064, glow billboard 0.95+/0.5 colours 16742936/16770720, y bob 0.03, spin 0.8°/tick, ring tilt 22° / -1.6x, block glow | **listed**: Mini Sun block/entity/voxel model not ported. |
| `StarVoxels` / `VoxelMesh` | Voxel builders for star/sun/ring/planetSun/planets with colour tables, face shade `{0.55,1,0.82,0.82,0.68,0.68}`, texture `entity/voxel.png`, hash/mix helpers | **listed**: voxel pipeline not ported (needed by chrono dial, mini sun, little star, planetarium). |

## 2. Ported visual details and deviations

### 2.1 GearLook (blade, drill, attack; sound single owner)

- Spin/heat numbers are shared with the item model in `DrillSpinState`: max speed 0.025,
  active accel `1.00000005e-4/ms`, idle decel `4.1666666e-5/ms`, clamp dt 100 ms,
  phase `% 4`, heat `+dt/1500` / `-dt/2000`, hot threshold `>0.6`; frame value `0` when
  stopped, otherwise `1 + (int)phase + (heat>0.6 ? 4 : 0)` and item property `frame/8`.
- `GearLook.spinValue` returns the same property for the item model; `GearLook.tickClient`
  feeds the same `DrillSpinState` per player. Both use wall-clock partitioned deltas, so
  the two calls in one frame do not double-advance.
- Blade sparks: held key `selectedSlot*8+tier`; tier 0 returns -1 and does not spark;
  range 24 blocks from camera; one roll in 4; point parameters t = `0.25 + rand*0.75`;
  velocities `x,z = (rand-0.5)*0.02`, `y = 0.01 + rand*0.02`; electric when tier != 5 and
  `roll % 3 == 0`; dust colour table (tier 1..4) `16747630/13781050`,
  `16771194/15777324`, `10274047/4161010`, `16051455/11570416`, tiers 0/5
  `16756312/9059536`; dust size `0.3 + rand*0.2`. Tier 0 (Basic) returns key -1 and has no
  ignite stage or blade sparks; tiers 1..5 spark, with Singularity (tier 5) using the
  default colour pair and never electric sparks.
- First/third person blade points: first person eye + look*0.75 + cross*0.42 + up*(-0.32)
  + t*(up*0.62 + look*0.18 - cross*0.2), where cross = normalize(look x up); third person
  body yaw point with crouch height 1.1 else 1.4, forward `(-sin yaw,0,cos yaw)`, side
  `(-cos yaw,0,-sin yaw)`, base `+ (0, height-0.62,0) + side*0.36 + forward*0.12`, then
  `normalize(forward + (0,0.3,0)) * (0.15 + t)`.
- Drill bite: only while the local player is mining a loaded non-air block; crumb
  velocity normal*0.25 + side random (±0.15/0.25 y), position hit + normal*0.1; two
  sparks per tick at hit + normal*0.05, velocity normal*0.08 + side random
  (±0.06/0.08 y); tier 0 CRIT (white), otherwise electric 1/3 or tier colour dust 0.45.
- Attack: on client `AttackEntityEvent` for local player, 13 points (`i=0..12`), lerp from
  blade(t=0.9) to target bounding box centre with sine jitter 0.18; i%3==0 electric else
  bright dust 0.7. Original `var1.level().isClientSide()` is our `worldObj.isRemote` plus
  local player check.
- Deviation: `isPlayerMining` uses crosshair block + the attack key (private
  `PlayerControllerMP.isHittingBlock` in 1.7.10). Original used `gameMode.isDestroying()`
  and block hit result. Block crumbs use `SparkClient.blockCrack` (`EntityDiggingFX`,
  colour multiplier, particle setting) because 1.7.10 has no `BlockParticleOption`.
- Sound: only `GearLook` starts/stops `DrillLoop`; volume/pitch and 24-block start use
  `LoopRules` and `SoundCues.DRILL_WHIR` in `sounds.md`. `GearLook` also manages the
  `IGNITE`/`HELD` state in `ItemModelClient` for the blade model (model audit in
  `item-models.md`).

### 2.2 ExoFx

- `ExoFxRules` holds the exact table: `GLOW[0..5]` as above; `auraChanceDenominator`
  0/3/4/5/4/2; `auraDustSize` 0.5/0.6/0.5/0.5/0; tier 5 portal; tiers 3/4 soul flame;
  range squared 1024; threshold horizontal speed squared `> 0.004`; thrusters require
  `!inWater && (wingsGlide || speedSq>0.004 && (sprinting || flying))`.
- Positions/velocities: tier 1 `(±0.3, 0.3+rand*1.3, ±0.3)` y vel 0.025; tier 2
  `forward*0.45 + side*(sign*(0.35+rand*0.5)) + (0, 1.15+rand*0.5, 0)` y vel 0.01; tier 3
  side branch at `side*sign*0.48` y `0.75+rand*0.2` vs front at `forward*0.4 +
  side*((rand-0.5)*0.8)` y `1.65+rand*0.5`; tier 4 top at `side*sign*0.25` y
  `2.15+rand*0.2` vs lower at `side*sign*0.12 + (±0.25, 0.15, ±0.25)`; tier 5 forward
  `0.54`, y `1.26`, portal velocity `(rand-0.5)*(1.4,1.0,1.4)`.
- Thrusters: two sides sign ±1; point `forward*0.3 + side*(sign*0.125) + (0,0.86,0)`;
  velocity forward*(`0.04+rand*0.03`) and y `-0.05-rand*0.03`; tier 5 50 % dust
  `GLOW[5]` size 0.7 else flame/soul; extra dust 1/3 at y-0.1 colour `GLOW[tier]` size 0.6.
- Local first person is skipped; invisible players skipped; range 32; no caching. The
  original ArmorStand branch has no 1.7.10 equivalent and is intentionally absent.
- The port uses `SparkClient.dust` for dust (DustFX applies the 1.21 0.1 velocity factor
  and size/lifetime scale via `SparkMath`) and `SparkClient.spawn` for flame/soul/electric/
  reverse portal/portal with exact velocities.

### 2.3 ExoClient (Plasma Shield HUD)

- Trigger: local player, HUD visible, not creative (`playerController.isInCreativeMode`
  or `capabilities.disableDamage`), chestplate with active `PLASMA_SHIELD`.
- Geometry: three diamonds, centers `width/2+91-4-i*9`, `height-rightHeight+4`,
  `i=0..2`; each diamond rows `-3..3` with half-width `3-|row|`; outline always drawn
  from `cx-half-1` to `cx+half+2`; inner fill only when `half > 0`, charged colour when
  energy > 0 else empty colour; shine at `cx`, rows `-1..+1` if filled.
- `GuiIngameForge.right_height` is increased by 10 after drawing so other right-side HUD
  elements move like the original.
- Keybinds/screens absent: no `EXO_SETTINGS`, `EXO_GRAVITY`, `ORBIT_TOGGLE`; the settings
  window is opened by sneak+use on gear (`StellarGearScreen`/`GearPanel`).

### 2.4 StarShieldRenderer and StarShieldTransform

- Geometry in block-centred coordinates (the 1.21 `BlockEntityWithoutLevelRenderer`
  space): handle `u=26,v=0`, box `(-1,-3,-1) 2x6x6`; plate `u=0,v=0`,
  box `(-6,-11,-2) 12x22x1`; texture 64x64; model scale 0.0625. Reuses
  `ExoArmorModel.ExoBox` UV/quad layout.
- Display tables (`translation` in 1/16 blocks, rotations XYZ degrees, scale):
  - normal ground `[0,0,0] [2,4,2] .25`; fixed `[0,180,0] [-4.5,4.5,-5] .55`;
    third `[0,90,0] [10,6,-4] 1`; first `[0,180,5] [-10,2,-10] 1.25`
  - blocking third `[45,155,0] [-3.49,11,-2] 1`; blocking first `[0,180,-5]
    [-15,5,-11] 1.25`; blocking ground/fixed identity
- Matrix order in `StarShieldTransform.Display.normalizedMatrix` is
  `T(translation/16) * Rx * Ry * Rz * S`; context bases `GROUND_BASE`, `FRAME_BASE`,
  `THIRD_PERSON_BASE`, `FIRST_PERSON_BASE` from `ModelNode`; then
  `T(-0.5)` (ItemRenderer) and `S(1,-1,-1)` (renderByItem) as in 1.21, boxes with `MODEL_SCALE`.
  While blocking, 1.7.10 turns the own hand like a sword; `FirstPersonUse.blockBase` takes that back. The two hand contexts and
  blocking state are selected by `StarShieldRenderer.blocking(player, stack)`
  (`player.isUsingItem() && getItemInUse() == stack`).
- Inventory/GUI remains the flat copied item icon; only `EQUIPPED`,
  `EQUIPPED_FIRST_PERSON`, `ENTITY` (ground/frame via `RenderItem.renderInFrame`) are
  handled. Enchantment glint is drawn with the 1.7.10 glint texture matrix. GL state push/
  restore includes enable, colour buffer, current colour, texture, lighting, transform,
  polygon and depth bits plus bound texture and lightmap.
- Texture copied byte-for-byte to
  `assets/scc_unofficial/textures/entity/star_shield.png`; test checks 64x64 RGBA.

### 2.5 HammerPreview

- `GearMining.hammerTargets(view, origin, face, stack, sneaking, creative)` mirrors the
  server `GearEvents.onBreak` gate: drill, energy > 0, not sneaking, `view.canHarvest`
  origin and origin hardness >= 0, not (`active(BLACK_HOLE)` and `isVeinBlock(origin)`),
  `active(HAMMER)`, then `GearMining.area(..., areaSize, deep, plasmaCutter)`.
- Energy simulation (`limitHammerByEnergy`) follows the real server loop exactly:
  before each target require energy >= `FE_BLOCK` (100) unless creative; a target of
  hardness 0 costs nothing but still requires the pre-check; otherwise cost
  `100 + 10 * EfficiencyLevel`, discounted by `StellarGear.feCost` (Unbreaking
  `(cost + level)/(level+1)`); a failed payment empties the energy and stops at the next
  target. This is deliberately stricter than the original `HammerPreview` (which divided
  energy by `feCost(100)` and did not model Efficiency/hardness-0); it is what guarantees
  "outline == blocks broken".
- Cache key fields are the original ones plus dimension id: block pos, face ordinal,
  mode, tier, off mask, `energy > 0`, world total time; the cache stores only a
  `GearMining.Pos` list and clears on `WorldEvent.Unload`. No player/world references are
  retained.
- Rendering: `RenderWorldLastEvent`, camera position from `renderViewEntity` interpolated
  by `partialTicks`; lines (0.5, 0.91, 1.0, 0.75), blended, line width max(2.5, width/1920*2.5) as
  `RenderType.lines`, texture/lighting/alpha/cull off, depth test on, depth mask false; each target
  uses `block.getSelectedBoundingBoxFromPool` (the outline shape: plants have no collision box but
  break), grown by 0.002 against flicker; hidden with F1; GL_ALL push/pop and texture rebind.

### 2.6 ModuleHud, ModuleHudRules and ModuleQuickScreen

- `TerminalPreferences` adds `moduleHud=true`, `moduleHudPos="bottom_right"`
  (validated to top_left/top_right/bottom_left/bottom_right), `moduleFx=true`; load/save/
  reset/missing-file fallback covered by `TerminalModuleSettingsTest`.
- HUD layout formulas are encoded in `ModuleHudRules.layout` and tested for all corners,
  counts 1..12 and screen sizes representing GUI scales 1..4 (1920x1080 down to 480x270),
  854x480, minimum 320x240, plus narrow 30px clamping and zero entries.
- Colours/offsets verified in `ModuleHudRulesTest`: bg 1879443986, top line 1090519039,
  underline on `module.color()` alpha 0.9, off `5923443` alpha 0.5, overlay -1609558752,
  roman -1 / -7497813, icon scale 0.6875, cell 13x16, underline at cy+14..15, roman at
  z 200; FX numbers speed/jump/glint verified.
- `active(player, includeOff)` uses `GearScreens.stack` for `{2,3,4,5,0}` (no offhand),
  skips Exo items in mainhand, powered = energy > 0 || creative && on.
- FX (`ModuleHud.tick`): skipped when world/player null or paused, clears ground map when
  world null or over 64; players within 32 blocks; local first person check against
  `renderViewEntity` third-person view 0; speed trail velocity horizontal opposite
  (`motionX/Z`, gravity identity), offset random ±0.25, y 0.1+rand*0.25, push 0.3, first
  dust white else speed colour, size 0.55, count min(3, level); jump ring 14 at radius
  0.55 y 0.05 velocity radius 0.06, size 0.7, trigger previous onGround true -> now
  false and motionY > 0.3; glint 1/40, random pick 4, armor order head/chest/legs/feet
  (indices 3/2/1/0), height table * max(0.3, height/1.8), random active module colour,
  size 0.45, velocity 0.01. Uses `SparkClient.dust`; no `GravityClient` rotation (listed).
- Quick menu: opens from `key.scc.module_menu` (unbound default, `Keyboard.KEY_NONE`) in
  `ModuleHud.tick`, closes on right click/Esc/key; rings are outlines and beams carry two pulses to the centre (`StarFx.ellipse`, `pulseBeam`); radius/angle/hover/hex/pulse/colours
  follow original numbers in section 1; draws 3 orbiting centre stars and only glows
  active hexes; left click toggles via `GearModules.apply` and
  `GearNetwork.sendModuleAction(where, TOGGLE, ordinal, 0)`, plays `ModuleSounds`;
  `doesGuiPauseGame=false`.  Keybind texts added to
  `gear_lang/en_US.lang` and `pt_BR.lang` using original en/pt strings.

### 2.7 StarSightClient and StarSightRules

- Range per level `STAR_SIGHT_RANGE` {0,8,16,24}; `GearModules.level(head,
  STAR_SIGHT, player)`; rescan at game time - scannedAt >= 20 or Manhattan distance > 4;
  first frame/world change forces scan.
- Scan cube ±range around floor player pos, Y clamp 0..255, checks `world.blockExists(x,
  0, z)` before any block access; ore predicate `BlockOre` or OreDictionary name starting
  case-insensitively with `ore` (cache keyed by block id + metadata; no world/entity);
  nearest 400 sorted by squared distance (`StarSightRules.limitNearest`).
- Rendering: lines without depth test, depth mask off, blend SRC_ALPHA/ONE_MINUS_SRC_ALPHA,
  cull off, alpha test off, line width 2.5, colour (1,0.82,0.35) alpha
  `0.85*(0.65+0.35*sin(ms/300))`, ore box inset 0.06; living entities within `player
  .boundingBox.expand(range)` excluding player and dead, interpolated by partialTicks,
  hostile `IMob` (1,0.35,0.4) / passive (0.45,0.8,1.0) alpha 0.9; camera from
  `renderViewEntity` interpolated and subtracted in doubles; GL_ALL push/pop, texture restored.
- Failure/no-work guards: out-of-range/no module returns before scan and render, empty
  ores/mobs returns before GL; world kept only via WeakReference; unload clears.
- Differences: original has debug fields `drawnOres`, `drawnMobs`, `firstOre` (not ported;
  no public consumer in gameplay); `Enemy` replaced by `IMob`; `Blocks.ORES` replaced by
  BlockOre + OreDictionary + the block names of GregTech/BartWorks (their generated ores have a
  metadata, +8000, that the dictionary does not know); optional client-only method `isOreBlock` tested with vanilla
  ores.

### 2.8 Module window hologram

- `GearHologramRules` holds radius (`min(stageH*0.36, stageW*0.32)`), item scale
  `radius*1.5`, armor heights/offsets, armor scale `radius/height*16`, offsets/16, yaw
  `time*1.6+dragYaw`, drag `+dx*2.5`, stage colour (tier 0 = 14722618, else tier
  colour), scanline bounds/floor/cone alpha/width/stripes/band alpha, tested in
  `GearHologramRulesTest`.
- `GearHologram.render`:
  - common: push attrib/matrix, light of the inventory player, disable cull/blend, enable texture/alpha/depth,
    depth mask true, clear depth buffer (the GUI depth buffer is not cleared elsewhere),
    full bright lightmap, clear the depth buffer again (sockets and texts must not vanish behind the
    model), restore lightmap/texture/matrix/attrib.
  - Exo: `ExoArmorModel.get(tier, piece)`, `setDesignColor(GearDesign.color)`,
    `resetHologramPose(StarFx.time())` (resets seven biped roots to ModelBiped defaults,
    zero rotations, isChild/isSneak/isRiding false, all Exo parts back to stored pivots/
    rotations, visibility left as loaded for the slot, then animate spin/bob/sway), draw
    base texture all parts, then design texture tinted if `hasDesign`; scale 0.0625.
  - other gear: registered `IItemRenderer` in `ENTITY` with `RenderItem.renderInFrame=true`
    (tools use `ItemModelRenderer` fixed context, shield uses `StarShieldRenderer` fixed
    context); if none or failure, flat icon fallback.
- `StellarModuleScreen` replaces the old flat centre icon with `drawStage`: `StarFx.stage`
  (tier colour, seed `6032869+where`), centre glow radius `min(stageW,stageH)/3`, a
  ground plate with two flat rings, a beam from every used socket (pulses while the module runs), a
  bolt and widening rings for one second after installing, three orbiting stars at `time*0.05 + i*2pi/3` radius `min(36,stageW/4)`
  and y amplitude 5, then hologram and scanlines; tooltip when mouse inside
  `0.6*radius` returns gear hover name in tier format + "Drag to rotate"; dragging only
  starts on empty stage (not on hits) with left button and updates in
  `mouseClickMove`/`mouseMovedOrUp`.
- Strings: `scc.module.ui.rotate` already existed in gear_lang; quick menu title/hint and
  keybind strings added.

### 2.9 GearChargeWarning

- `GearChargeRules`: LOW 0.1 (strict `<`), RESET 0.25 (`>=`), key `slot|itemName`
  (original `slot|registry name`; 1.7.10 `Item.itemRegistry.getNameForObject`), update
  returns true once per drop; 20-tick interval; slots head/chest/legs/feet/mainhand
  (offhand omitted in 1.7.10), armor checked in original slot order (head 3, chest 2,
  legs 1, feet 0) then main hand.
- Original clears the warned set only when local player is null; creative mode and
  setting off skip the loop without clearing. Port now does the same (previously cleared
  the set on creative/setting off; fixed in this task).
- Warning presentation: chime with original note-block chime pitch 1.4 volume 0.35 via
  `SoundCues.CHARGE_WARNING_CHIME`; text `scc.msg.gear.lowcharge` with display name and
  rounded percentage. Port uses chat because 1.7.10 has no `SccNotice` toast layer;
  documented deviation.

### 2.10 PlasmaSickleRenderer, StarArrowRenderer, StarWingsRenderer, item models

- Plasma sickle: three additive layers with `GL_SRC_ALPHA, GL_ONE`, full bright
  `0xF000F0`, depth mask false, alpha test/cull off, texture bound and restored; entity
  brightness override 0xF000F0; no render when motion length squared < 1e-6.
- Star arrow: `RenderArrow` texture selected from `StellarGear.TIER_IDS`; entity
  `getBrightnessForRender` returns 0xF000F0 (block light 15 equivalent).
- Star wings: existing port layer `StarWingsRenderer` on `RenderPlayerEvent.Specials.Post`
  with `StarWingsModel` (64x32, box 22,0 size 10x20x2 inflate 1, pivots ±5, default ±15°,
  glide/crouch angles, smoothing 0.1, textures `star_wings.png` and fullbright
  `star_wings_glow.png`, z +0.125, design tint). `WINGS` keybind is not registered; the
  same mode is in `GearPanel` as `ACT_WINGS_MODE`/`ACT_WINGS_BOOST`.
- Audit of existing item model rules (summarised from item-models.md):
  - Drill spin/heat: `DrillSpinState` matches 0.025 / 1e-4 / 4.166e-5 / heat rates /
    frame mapping; `GearLook.spinValue` shares the state.
  - Blade ignite: `ItemModelClient` tracks `HELD` and `IGNITE` (90 ms step, 180 ms
    total, tier 0 excluded); model `ignite` property matches.
  - Bow draw: `pulling` true while using this bow, `pull` elapsed/drawTicks, tier
    property `tier/10`; FOV reduction 15% squared clamped, added in `GearClient.onFov`.
  - Worn armours and design tint: `ExoArmorModel` + `StellarExoItem` match part
    loading/visibility, pulse, glow and design layers; `star_shield` entity texture and
    display transforms ported now.
  - Other players / item frames / ground: tools use `IItemRenderer` contexts
    `EQUIPPED`, `EQUIPPED_FIRST_PERSON`, `ENTITY` with `RenderItem.renderInFrame` for
    frame; arbitrary entity renderers for sickle/arrow; wings only worn.

### 2.11 Traps found when this work was checked

- `posY` of the own player is the height of the eyes: aura, thrusters, trail, jump ring, glints and
  the blade in third person started 1.62 blocks too high. Feet are `boundingBox.minY`
  (`GearEffectPlacesTest`). The hammer preview aimed 0.12 blocks too high and could show another
  face than the server uses; both now use feet + 1.62.
- SMALL_FLAME is half a flame, SOUL_FIRE_FLAME is blue. `FlameFX` draws both; 1.7.10 has no picture
  of the soul flame, so it is a round blue glow without the shape of a flame.
- The bow in the own hand kept the 1.7.10 pose while drawn; `FirstPersonUse.bowBase` replaces it by
  the numbers of 1.21.1.
- Known differences: the raised arm of a blocking player seen from outside is the 1.7.10 sword pose;
  thrusters of other flying players show only while they sprint, because 1.7.10 does not send
  flying to other clients; the drill also turns in creative mode, the original only while a block
  takes time; the settings of the strip exist only in the client file.

## 3. Listed-only features (not in this task)

No gameplay or assets of these original systems exist in this 1.7.10 port yet; they are
listed so nothing is silently claimed:

- Orbit satellites/roles/combos and `OrbitLook`/`OrbitSyncPayload`/`OrbitHide`; custom
  `GravityClient` gravity-frame rotation, camera follow and `GravityBoots` client hooks.
- Star Gadgets: shield/bubble items, grenades, star bolt projectiles, mini sun block and
  entity, little star entity and dynamic light pool, voxel pipeline (`StarVoxels`,
  `VoxelMesh`, `voxel.png`).
- Chrono Dial item/block renderer; Constellation Pedestal screen/menu; Planetarium
  screen/menu/projection/renderer; Star Pocket container and quick wheel screen.
- Tabbed `ExoScreen` armour/tools overview and Exo/Orbit/Gravity keybinds
  (`key.scc.exo_settings`, `key.scc.exo_gravity`, `key.scc.orbit_toggle`,
  `key.scc.exo_wings`); the port exposes piece settings through sneak+use
  (`StellarGearScreen`/`GearPanel`) and module quick menu key only.
- `SccNotice` toast HUD used by original `GearChargeWarning` (port uses chat); offhand
  slot, ArmorStand aura branch, 1.9+ attack-strength swing gate, spectator mode checks,
  dev/debug hooks (`devSpin`, `devIgnite`, `devSneak`, `devHover`, `drawnOres`...).
- ExoClient's `EXO_SETTINGS`/`EXO_GRAVITY`/`ORBIT_TOGGLE`; the port retains the Plasma
  Shield HUD only.

These omissions are constrained by 1.7.10 lacking the original systems (gravity frame,
offhand, ArmorStand, 1.21 data components/client extensions, voxel render pipeline), by
the task scope, and by the port's rule against client classes in common code. They are
not stubs: no setting or button is exposed for an unbuilt feature.

## 4. Tests and verification

Plain-logic tests added in this task (all run with Gradle; see final report for exact
counts):

| Test | What it pins |
| --- | --- |
| `GearLookVisualsTest` | blade key/colours/electric/dust size, attack arc/jitter, side normal, crumb/bite velocities, camera up/cross, first/third blade points, bow FOV |
| `GearMiningHammerPreviewTest` | preview list == simulated server break loop for 3x3/5x5/7x7, depth 1/3, energy thresholds 0/1/99/100/150/250/350/450, Efficiency, Unbreaking, hardness-0, plasma cutter, creative, sneaking, empty drill, disabled Hammer, vein origin, non-drill, bad origin |
| `ExoFxRulesTest` | GLOW colours, chances 3/4/5/4/2, dust sizes, soul-flame tiers, thruster triggers, all aura/tier positions and velocities, portal velocity, thruster point/velocity |
| `StarSightRulesTest` | ranges 8/16/24, 20-tick/4-block rescan, pulse and ore alpha, exact colours/line width/inset, nearest-400 sorting/limit, vanilla BlockOre detection |
| `ModuleHudRulesTest` | layout formulas at GUI scales 1..4 (1920..480), 854x480, 320x240, all four corners, counts 1..12, cell bounds, narrow/empty clamp, all colours/sizes/FX constants, glint height scaling |
| `TerminalModuleSettingsTest` | moduleHud/moduleHudPos/moduleFx defaults, persistence, corner validation, broken-value fallback, resets |
| `GearHologramRulesTest` | radius/item scale, armour height/offset/scale table, yaw/drag speeds, stage colour, scanline bounds/floor/cone/stripes/band alpha |
| `StarShieldTransformTest` | all normal and blocking display transforms, normalized matrix translation/scale, context matrices, shield box geometry, copied 64x64 RGBA texture |
| `ExoClientTest` | diamond colours/rows/centres at every GUI scale, right-height formula |

Existing tests around changed files are run by the final `./gradlew build` (gear model,
gear look, module, preferences, sound and server-side tests included). Fault injection:
during verification, each core rule was broken in isolation (see final report table) and
the expected test failed before restoring.

## 5. In-game reviewer checklist

Use a creative test world (Super Cool Calculator creative tab) and, for survival checks,
a survival copy. Always check `F3`/debug if a model or line disappears; check that
leaving the screen or world does not leave GL state broken (no black textures/inverted
depth in later GUIs or worlds).

### 5.1 GearLook (blade, drill, bow, attack)

1. Hold a powered Stellar Blade tier 1..5 (tier 0 Basic has no blade sparks/ignite).
   Look at blade: sparks appear along its length near the blade, one in four ticks;
   colours match tier (1 warm orange, 2 yellow, 3 blue/cyan, 4 violet/blue, 5 default
   pair), every third is an electric spark except tier 5; no spark when blade is
   invisible or far (>24 blocks).
2. In first person check sparks follow the blade near the right lower view; in third
   person check they follow the hand/body point; crouch changes height.
3. Left-click an entity with blade: 13-particle arc from blade to target, jitter wave,
   every third electric, rest bright dust 0.7; no arc when swinging air.
4. Hold drill tier 0 vs 1..5 and mine a block: 50 % block crumbs with gravity, two bite
   sparks per tick, tier 0 crits, higher tiers tier-coloured dust / electric every
   third; drill head spins up, heat frames after sustained mining (hot frame >0.6), and
   slows down when released. Hold drill near another player: hear whir only within 24
   blocks; putting it away/death/setting off stops it (single owner: GearLook).
5. Bow: draw a Stellar Bow; model pulls, FOV narrows by up to 15% at full draw
   (`GearLookMath.bowFovReduction`), Quick Draw level shortens drawTicks so FOV reaches
   full sooner; releasing restores FOV and model.

### 5.2 ExoFx and worn Exo armour

1. Wear Exo chest tier 1..5 in third person or have a second account/player nearby:
   tier 1 warm dust/small flames at chest/waist; tier 2 gold dust/end rods around
   shoulders; tier 3 electric sparks/dust side branches; tier 4 reversed portal/dust
   around the back/head; tier 5 portal particles in a forward ring; sizes/chances
   roughly 1/3,1/4,1/5,1/4,1/2.
2. Fly/glide (or sprint fast) while wearing wings in elytra mode: twin thrusters behind
   feet/back (`forward*0.3 ± side*0.125`, y+0.86); tiers 3/4 soul-flame blue, tier 5 50%
   glow dust, all tiers extra dust 1/3. Check airborne/water/slow walking produces no
   thrusters.
3. Check own player is invisible to the aura in first person but visible in F3
   third-person; invisible players produce nothing.
4. Worn models: each Exo piece shows only its slot, pulse glow/design layer follows
   timing, full bright in dark, hurt flash/glint still works (state restore).

### 5.3 Plasma Shield HUD and Star Shield model

1. Wear tier 3+ Exo chest with Plasma Shield active and spend charges: three diamond
   pips appear above the air/hotbar area on the right; filled diamonds show charged or
   empty-power colour; empty outline pips for missing charges; shine bar on filled pips;
   pips shift other right-side HUD rows down by 10; creative and invulnerable hide them.
2. Hold Star Shield in main hand: third-person pose matches `star_shield.json`; first
   person matches first person; hold right click: blocking transforms both hands; drop
   on ground/frame: ground/fixed displays; GUI icon stays flat; enchantment glint on
   enchanted shield overlays both boxes; texture is the copied 64x64 entity shield.

### 5.4 Hammer preview

1. Hold tier 2+ drill with Hammer active and >0 FE. Look at a stone block:
   outline cyan edges (0.5,0.91,1.0,0.75) exactly around the 3x3 area (face-facing,
   origin excluded); sneak hides preview and server breaks nothing; empty drill (0 FE)
   hides it; tier 3+ with WIDE shows 5x5; tier 5 with HUGE shows 7x7; DEEP shows 3
   layers; PLASMA_CUTTER lets harder blocks (obsidian) appear; disabling Hammer hides
   it.
2. Energy boundary: set drill energy to 99 -> no preview and no area breaks; 100 -> one
   block outlined/broken; 250 -> two; 350 -> three; with Efficiency II cost becomes 120
   (and Unbreaking III reduces it); hardness-0 block (e.g. plant) is free but still
   needs 100 FE pre-check; creative with 1 FE outlines full area, creative with 0 FE
   hides it (server refuses too).
3. Look at an ore with tier 5 drill and Black Hole active: no Hammer preview (server
   uses vein mode instead); look at stone with Black Hole active: Hammer preview works.
4. Verify the outlined blocks are the same blocks the server removes after the player
   breaks the origin (no extra outline block, no broken unoutlined block). Screenshot
   colour/line width against original `(0.5, 0.91, 1, 0.75)`.

### 5.5 Module HUD, effects and quick menu

1. Open terminal preferences config file (`config/scc_unofficial-client.properties`):
   check `moduleHud=true`, `moduleHudPos=bottom_right`, `moduleFx=true`; switch each of
   all four corners (top_left/top_right/bottom_left/bottom_right), reload or restart,
   and verify the strip sits at the original anchors: right corners at `guiWidth-boxW-4`,
   left at x=4, top y=4, bottom-right at `guiHeight-boxH-4`, bottom-left at
   `guiHeight-boxH-52`; test window sizes / GUI scale 1..4 and all six modules wrapping
   into columns/rows with 13px cells and 16px rows.
2. Worn/held modular gear: icon 16px scaled 0.6875, underline on module colour alpha
   0.9 when powered, grey 5923443 alpha 0.5 when off/unpowered, dark overlay
   -1609558752 on unpowered icons, roman numeral at bottom-right scale 0.5 in powered
   white / off grey. HUD hidden when moduleHud off, F1 hideGUI, or quick screen open.
3. Module FX: sprint with Speed module (legs) tier 1/2/3+: 0.55 dust trail, first white
   then Speed colour, 1/3/2/3 particles (local first person only every 3rd tick); jump
   with Jump module after landing: 14-dust ring radius 0.55 size 0.7; look at another
   player wearing modular powered armour: occasional 1/40 glint particle on a random
   worn piece at 1.65/1.15/0.65/0.15 height scaled by entity height, size 0.45.
   Setting moduleFx off stops all three.
4. Controls: bind `Stellar module quick menu` (default unbound); press in game: radial
   menus open, 180 ms grow, orbiting stars, hex rings radius 12 (+2 hover), icons, roman
   levels, centre disc, hover title/effect/cost/gear/state. Left click toggles a module
   (chime + ring pulse, server agrees); right click or bound key/Esc closes; screen
   does not pause; no modules shows none text.

### 5.6 Star Sight

1. Wear Exo helmet with Star Sight module level 1/2/3: ores within 8/16/24 blocks show
   amber boxes (inset 0.06, 1.0/0.82/0.35, pulsing alpha 0.85*(0.65+0.35 sin(ms/300)))
   through walls (depth test off); mobs within range show red boxes for hostiles and
   blue for passives at alpha 0.9; line width 2.5.
2. Move more than 4 blocks -> rescan next frame; stand still -> rescan within 20 ticks;
   remove helmet/disable module -> outlines disappear immediately; break/reload world ->
   no stale boxes; loaded chunk borders do not force-load chunks.
3. Check ore detection for vanilla ores and modded ore-dictionary ores (name `ore*`);
   stone/dirt not outlined; nearest 400 only in dense ore fields.

### 5.7 Module window hologram and scanlines

1. Open Stellar Gear settings on a modular drill/blade/bow/shield -> Modules button:
   stage shows dark starfield (tier colour) with centre glow and ground disc; 3D gear
   turns (`time*1.6`) at centre with fixed display transform (tilt +12°, scale
   radius*1.5); tooltip "Drag to rotate" inside 0.6 radius (gear name in tier colour).
   Drag horizontally: yaw changes by 2.5°/pixel; release stops; recompute on resize.
2. Exo armour module window: 3D piece at centre with original per-slot height (helmet
   -4.5/11, chest 6/19, legs 16/17, boots 21.5/8), tilt -12°, scale radius/height*16,
   mirrored X/Z, animated spin/bob/sway parts, design overlay tinted, full bright.
3. Scanlines: cone gradient from bounds (`x±0.75r`, `y-0.62r`) down to floor
   `cy+min(44,stageH/3)`, alpha 0.035..0.065, narrowing to 25%; 3px stripes at alpha
   0.05; 6px bright white band moving at ~1.1 px/tick alpha .16..; all tier-coloured.
4. Check socket hexes/icons/text remain drawn above hologram/scanlines, hit testing
   still works, dragging from a socket/row does not rotate, and closing the window
   restores GL state.

### 5.8 Existing visuals audit (number-by-number)

1. Drill model: spin frame property (max 0.025, heat frames), spin up while mining,
   spin down idle, hot frames after 0.6 heat; no spin when not in main hand.
2. Blade model: ignite frame sequence 90 ms full + 90 ms half when switching to a
   tier >0 blade slot; no ignite for tier 0; held key includes slot and tier.
3. Bow model: pulling state, pull progress 0..1 over drawTicks (tier 5 fastest, Quick
   Draw shortens), FOV reduction 15% at full draw; held in both hands/other players.
4. Armour: all six tiers, all four pieces, glow pulse, design layer, full bright,
   hurt/glint, no z-fighting or missing parts; Star Wings only with chest mode elytra,
   z+0.125, base + fullbright glow, glide/crouch pose, design tint.
5. Plasma sickle: throw blade Plasma Arc -> 3 additive glow quads expanding to +0.35
   over 7 ticks, aligned to velocity, full bright, no shadow; disappears under 1e-6
   speed; not depth-writing.
6. Star arrow: six tier textures match arrow tier, full bright in dark, no shadow.
7. Own hand/other players/frames/ground: each tool in first-person, third-person hand,
   dropped item, item frame (fixed transform), GUI icon; shield blocking third/first
   person; other client players' blade/drill/wings/auras.

### 5.9 GL-state and settings checks

1. Open/close each new/changed surface (module window, quick menu, HUD, Star Sight
   active, shield blocking/holo) then open a chest/inventory and the Star Forge: no
   black/white textures, no lighting left off, no depth mask left false, no wrong line
   width, no colour tint left on text, no missing bound texture.
2. Set Video Settings particles to All / Decreased / Minimal: All shows all new
   particles; Decreased spawns roughly 1/3 (sparks package setting=1); Minimal spawns
   none; vanilla block crumbs follow the same setting.
3. `gearChargeWarning` off/creative: no chime or message; toggling off and back on while
   already warned does not duplicate warnings; below 10% warns once with percent rounded,
   re-arms only after 25%.
4. `moduleHud`, `moduleHudPos`, `moduleFx` settings persist across restart; invalid
   values fall back to bottom_right/true.
