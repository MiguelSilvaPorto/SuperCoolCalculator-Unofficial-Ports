# Item models (SCC 1.7.3 -> 1.7.10 Forge)

Study and implementation notes for the 3D item models of Super Cool Calculator **1.7.3**
(MIT, XxRonaldxX). Only 1.7.3 models and textures were copied
(`x/assets/scc/models/item/**`, `x/assets/scc/textures/item/**`); the code that chooses
variants and animates them follows the 1.7.3 client classes listed at the end.

## 1. What is copied

| Roots (port item) | Original models | Notes |
|---|---|---|
| `wireless_terminal`, `wireless_crafting_terminal` | `wireless_terminal*.json`, `wireless_crafting_terminal*.json` | 3D in GUI, hand and ground; open frames `open1..4` |
| `wrench` | `wrench.json`, `wrench_spin1..3.json` | 3D everywhere; spin frames while used |
| `network_tool`, `settings_card` | `network_tool.json`, `settings_card.json` | 3D everywhere |
| `guide`, `design_brush`, `portable_scanner` | `guide*.json`, `design_brush.json`, `portable_scanner.json` | 3D everywhere; guide open frames |
| `stellar_drill`, `stellar_blade`, `stellar_bow` | `stellar_*.json` and `gear3d/*.json` | flat 16x16 icon in GUI; 3D in hand and ground |
| `facade` | `facade.json` (`builtin/entity`) and `facade_frame.json` | 3D frame plus stamped block cube in every context; see §8 |

The 401 model JSONs are stored under
`versions/1.7.10/src/main/resources/assets/scc_unofficial/models/item/` and the 60 new
textures (plus their 30 `.mcmeta` files) under `textures/items/gear3d/`. The 150 existing
item/design textures already in the port are reused by icon name. Model JSONs are copied
verbatim: a texture `scc:item/<path>` resolves to the item atlas icon
`scc_unofficial:<path>` (1.7.10 looks for `textures/items/<path>.png`).

`licenses/SuperCoolCalculator-1.7.3-LICENSE.txt` lists every copied model and texture file.

## 2. Model format

`ModelLibrary` is common code (no client classes) and `ResourceModelResolver` reads the
JSON through `IResourceManager` on each item texture stitch (`TextureStitchEvent.Pre`,
item map only). The parsed and baked models are cached; drawing uses only `float[]` batches
and cached matrices, no per-frame allocation.

Supported, in the order they appear in the original files:

- **Parent chains**: `parent` is merged into the child. Textures merge parent first and
  child last; `#name` variables are resolved after merging (with cycle detection).
  Elements, display, `gui_light` and overrides are inherited when the child has none.
  `minecraft:item/generated` (the GUI perspective of gear) becomes a flat 16x16 quad per
  `layerN` texture, with layer N as its tint index.
- **Elements**: `from`/`to` in 0..16 pixels; `faces` with `uv` (pixel coordinates 0..16)
  and `texture` (`#variable`). The six faces use Minecraft's `FaceInfo` corner order, so
  UV, winding and rotation match the original exactly. Two-sided drawing avoids culling
  problems with the negative GUI Y scale.
- **Element rotation**: `origin`, `axis` (x/y/z), `angle` (degrees) and `rescale`. The point
  is rotated right-handed around the origin; with `rescale` the two axes perpendicular to
  the rotation axis are multiplied by `1/cos(22.5deg)` or `1/cos(45deg)` (vanilla
  `FaceBakery` rescale constants); normals use the inverse transpose. UV face `rotation`
  (0/90/180/270) is mapped with `BlockFaceUV`'s shifted indices.
- **`shade`**: `false` disables the directional face factor (up 1.0, down 0.5,
  north/south 0.8, east/west 0.6). Faces are grouped into batches with the same texture,
  tint index, emissive/translucent flags, `shade` and factor, so the factor is a single
  color per batch.
- **`neoforge:composite`**: every child in `children` is baked; `item_render_order` sets
  the order when present (`solid` before `glow`). A child's `render_type` controls alpha:
  `minecraft:cutout` uses alpha test, `minecraft:translucent` uses alpha blending and no
  depth write. The composite inherits `display` from its parent (`gear3d/*_display.json`).
- **`neoforge:separate_transforms`**: `base` is used for hand/ground/item-frame; the
  `perspectives.gui` model is used for the GUI context. For drill/blade/bow the GUI model
  is the generated flat icon; the port keeps the existing flat icon path (the IItemRenderer
  declines `INVENTORY` for these items), while the loader still bakes the perspective.
- **`display`**: `rotation` (degrees), `translation` (model pixels, i.e. 1/16 block) and
  `scale`. `gui`, `ground`, `firstperson_righthand`, `thirdperson_righthand` and `fixed`
  are used; right-hand is the only hand in 1.7.10.
- **Overrides**: each entry has predicates and a target model. Vanilla evaluates all
  predicates with `value >= threshold` and the **last** matching entry wins. The port's
  property values are the original ones:
  - `scc:tier`: `tier / 10.0F` (0.1, 0.2, 0.3, 0.4, 0.5 match the 0.09.. thresholds)
  - `scc:designed`: `1` when the stack has a `GearDesign` paint, else `0`
  - `scc:spin`: wrench `0.25/0.5/0.75` for 3-tick phases after use; drill
    `frame / 8.0F` where `frame = 0` idle, `1..4` spinning, `5..8` hot (`heat > 0.6`)
  - `scc:ignite`: blade `1.0` for 90 ms and `0.5` until 180 ms after drawing it
  - `scc:pulling` (1 while a player uses that stack) and `scc:pull`
    (`(useDuration - remaining) / drawTicks`)
  - `scc:open`: wireless terminal open animation (see below)

## 3. Display transforms in 1.7.10 (derivation)

Model vertices are normalized to `0..1` (`v_norm = v_json / 16`). A display entry gives

```
D_norm = T(tx/16, ty/16, tz/16) * Rx(rx) * Ry(ry) * Rz(rz) * S(sx, sy, sz)
```

Minecraft 1.21 `ItemTransform.apply` uses JOML `Quaternionf.rotationXYZ(rx, ry, rz)`.
JOML defines it as `rotationX(rx).rotateY(ry).rotateZ(rz)`, so the matrix is `Rx * Ry * Rz` and a
point is turned by **Z first**: `D = T * Rx * Ry * Rz * S`. An earlier version of this port had the
order the other way round, which tilted every item with two or more angles (drill, blade, bow,
wrench, terminals). Two proofs: a vanilla block icon `[30, 225, 0]` keeps its upright edges upright
only this way, and the handle of the blocking shield `[45, 155, 0]` lies in the hand (0.23 blocks)
instead of 1.12 blocks beside it (`StarShieldTransformTest.theHandleLiesInTheHand`). Translation is stored in JSON pixels and
divided by 16 (clamped to 5 blocks, scale to 4). Modern `ItemRenderer.render` applies
`D_norm` and then `T(-0.5, -0.5, -0.5)`, so its model matrix is `M_disp = D_norm * C` with
`C = T(-0.5)`.

1.7.10 already has a matrix `B_7` active when `IItemRenderer.renderItem` is called. To get
the same final geometry as 1.21, the renderer multiplies by

```
C_local = B_7^-1 * B_modern * M_disp
```

The matrices below are cached per model node and context.

### GUI (`ItemRenderType.INVENTORY`)

The port sets `INVENTORY_BLOCK=false`, so `ForgeHooksClient.renderInventoryItem` gives
`B_7 = T(x, y, -3 + zLevel)` with GUI pixel coordinates (Y down). 1.21 `GuiGraphics` gives
`B_modern = T(x + 8, y + 8, 150) * S(16, -16, 16)`. The common translation and pixel z cancel:

```
C_gui = T(8, 8, 0) * S(16, -16, 16) * D_gui * C
```

A model unit is then 1 GUI pixel. Some original variants (wrench spin frames, the last
wireless open frame) exceed the 16x16 slot by a fraction of a pixel. At bake time the port
computes the model's pixel bounding box with `C_gui`; if it is outside `0..16`, it scales
(only as much as needed) and shifts the result into the slot. No vertex leaves `0..16`
(the test checks this for every GUI model), and the cached matrix keeps the adjustment
free per frame.

The GUI is `16x16`; for drill/blade/bow the IItemRenderer declines `INVENTORY` and vanilla
draws the existing flat `IIcon` (normal or design) exactly as before.

### Ground / dropped item (`ItemRenderType.ENTITY`)

`RenderItem.doRender` translates to the entity plus the bob (`f2`). For a custom renderer
with `ENTITY_ROTATION=true`, `ENTITY_BOBBING=true`, `BLOCK_3D=true` (outside an item
frame), `ForgeHooksClient.renderEntityItem` then applies `Ry(spin) * S(0.5)`.
1.21 `ItemEntityRenderer` applies `T(0, bob + 0.25 * groundScaleY, 0) * Ry(spin)` and no
base scale (the ground display transform carries its own scale, e.g. 0.5/0.4). The Y
translation commutes with `Ry(spin)`, so:

```
C_ground = S(2) * T(0, 0.25 * D_ground.scaleY, 0) * D_ground * C
```

### Third person hand (`ItemRenderType.EQUIPPED`)

1.7.10 `RenderPlayer` / `RenderBiped`, with `BLOCK_3D=true`, after the arm bone applies

```
B_arm_old = T(-1/16, 7/16, 1/16) * T(0, 3/16, -5/16) * Rx(20) * Ry(45)
            * S(-0.375, -0.375, 0.375)
```

and Forge `EQUIPPED_BLOCK=true` adds `T(-0.5)`. Combined:
`B_old = T(-1/16, 10/16, -4/16) * Rx(20) * Ry(45) * S(-0.375, -0.375, 0.375) * T(-0.5)`.
1.21 `ItemInHandLayer` after the arm bone applies `Rx(-90) * Ry(180)` and
`T(1/16, 2/16, -10/16)`, and then `M_disp`. Therefore

```
C_equipped = inverse(B_old) * Rx(-90) * Ry(180) * T(1/16, 2/16, -10/16)
             * D_thirdperson_righthand * C
```

The arm bone animation itself stays outside and works in both versions.

### First person hand (`ItemRenderType.EQUIPPED_FIRST_PERSON`)

1.7.10 `ItemRenderer.renderItemInFirstPerson` (at rest, without bow use) applies

```
B_old = T(0.56, -0.52 - 0.6 * (1 - equipped), -0.72) * Ry(45) * R_swing * S(0.4) * T(-0.5)
```

where `R_swing = Ry(-20 sin(f^2 pi)) * Rz(-20 sin(sqrt(f) pi)) * Rx(-80 sin(sqrt(f) pi))`
for swing progress `f`. 1.21 `ItemInHandRenderer` applies the same translation/swing
(`Ry(45) * R_swing * Ry(-45)`) and `M_disp`, i.e. `Ry(45) * R_swing` cancels between them:

```
C_first = T(0.5) * S(2.5) * Ry(-45) * D_firstperson_righthand * C
```

After `C_first` the old swing rotations are conjugated by `Ry(-45)` and equal the 1.21
swing exactly; the equip progress and swing translations also stay the same. While a
bow is drawn or a shield blocks, 1.7.10 adds a pose of its own after `S(0.4)`;
`FirstPersonUse` takes it back and puts the 1.21.1 pose there (`FirstPersonUseTest`).

### Item frame (`ItemRenderType.ENTITY` with `RenderItem.renderInFrame`)

The renderer returns `BLOCK_3D=false` and `ENTITY_BOBBING=false` for frames, so Forge
cancels `RenderItem`'s 0.1 bob and applies only `S(0.5)`. 1.21 `ItemFrameRenderer` also
scales 0.5 and then applies the `fixed` display transform:

```
C_frame = D_fixed * C
```

1.7.10 item frames have four rotation steps instead of 1.21's eight, so the frame
orientation is the 1.7.10 one; the model itself uses the original `fixed` transform.

## 4. Textures, light, tint, glint

- **Item atlas**: all model textures are registered with `TextureMap.registerIcon` during
  `TextureStitchEvent.Pre` (item map) and looked up in `Pre`/`Post` on each reload. Each
  batch binds `TextureMap.locationItemsTexture` and uses
  `IIcon.getInterpolatedU/V` with local `uv / 16`. This also handles **animated texture
  strips**: `drill_*.png` (64x1024), `blade_*_core/plasma.png` (16x256) and their `.mcmeta`
  files are split and animated by 1.7.10's `TextureMap.updateAnimations`; the icon always
  spans the current frame. High resolution sprites (64x64, 128x128) and the 16x16 icons
  are stitched together in the same atlas.
- **Emissive parts**: elements with `neoforge_data` light 15 and `shade:false` are drawn
  with `Tessellator.setBrightness(0xF000F0)` (full bright). Other elements in world/hand
  use the current lightmap coordinate (set by the entity/player renderer) and in the GUI
  the full-bright 0xF000F0 used by vanilla items.
- **Tint**: faces with `tintindex: 1` are multiplied by `GearDesign.color(stack)`.
  Flat icons keep the existing `GearIcons.pick` behaviour.
- **Blending**: `minecraft:translucent` children (`blade_*` plasma glow) blend with
  `SRC_ALPHA / ONE_MINUS_SRC_ALPHA` and depth write off; cutout children use alpha test
  `GREATER 0.1`. Culling is disabled so the negative Y GUI matrix and open boxes work.
- **Glint**: if `stack.hasEffect()`, the same cached vertices are drawn again with
  `textures/misc/enchanted_item_glint.png`, additive blending, depth func `EQUAL` and the
  vanilla two-pass scrolling/rotating UV transform (computed on the CPU, no texture matrix
  state). Forge's `renderInventoryItem` route does not add glint itself, so this covers
  GUI/NEI; the flat-icon items keep vanilla glint because they do not use the custom GUI
  renderer.
- **GL state**: every draw pushes `GL_ENABLE_BIT | GL_COLOR_BUFFER_BIT |
  GL_DEPTH_BUFFER_BIT | GL_CURRENT_BIT | GL_TEXTURE_BIT | GL_LIGHTING_BIT |
  GL_TRANSFORM_BIT | GL_POLYGON_BIT | GL_LINE_BIT | GL_POINT_BIT` and the modelview matrix,
  and restores both at the end (`glPopMatrix`, `glPopAttrib`, color reset to white,
  depth mask true). Lighting is disabled during the draw (face shading is in the cached
  batch color), the caller's lights, blend, alpha test, depth func, cull, bindings and
  color are restored.
- **NEI / shaders**: NEI and recipe viewers use `RenderItem.renderItemAndEffectIntoGUI` ->
  `ForgeHooksClient.renderInventoryItem` -> the same `INVENTORY` path. The renderer uses
  only standard 1.7.10 client state (item atlas, `Tessellator`, normals, brightness), so it
  works with the Angelica shader mod's item passes and with items in item frames. No
  per-frame objects are created; matrix upload reuses one direct `FloatBuffer`.

## 5. Animation values (1.7.3 rules)

- **Wireless terminals**: `SccClientEvents.tickFlip`: every client tick
  `flip = clamp(flip +/- 0.25, 0, 1)` (`+` while `GuiCraftingTerminal`, plain `GuiTerminal`
  respectively). `scc:open` returns `flip` for the local player / no entity (so the icon
  in the inventory animates too) and `0` for other players; the model thresholds 0.2,
  0.45, 0.7, 0.95 pick `open1..open4`. Other players' pose packets are not ported.
- **Wrench**: `ItemWrench.onItemUse` records `world.getTotalWorldTime()` on the client;
  `scc:spin` returns `0.25/0.5/0.75/0` for `elapsed/3` ticks (0..11) and the thresholds
  0.2/0.45/0.7 pick `wrench_spin1..3`.
- **Drill**: `GearLook.spinFrame` constants: active acceleration `1e-4/ms`, idle decay
  `4.1666666e-5/ms`, max speed `0.025`, phase wrap 4, heat up `1/1500` per ms, down
  `1/2000` per ms, dt cap 100 ms. Active = local player mining (left mouse on a block) or
  another living entity swinging. Frame 0 idle, 1..4 spinning, 5..8 hot (`heat > 0.6`)
  selects the `s*` / `h*` models and `spin = frame / 8.0`.
- **Blade**: `GearLook.tick` marks `IGNITE` when a player's held blade slot/tier changes;
  `igniteStage` is `1.0` for 90 ms, `0.5` until 180 ms. Tier 0 blades do not ignite.
- **Bow**: `pulling` = 1 while a player uses the stack; `pull` = used ticks / `drawTicks`
  (`StellarBowItem.drawTicks`). Thresholds 0.65 and 0.9 pick `p1`/`p2`; unused is base.

## 6. Differences / limits

- 1.7.10 has no off hand; only `firstperson_righthand` / `thirdperson_righthand`.
- Other players' wireless terminal open pose is not synced; local and inventory animation
  matches the original.
- Item frame rotation has 4 steps (1.7.10 limit), not 8.
- The drill/blade/bow GUI uses the existing flat icon, as required; the 3D model is for
  hand and ground.
- The facade frame (`facade_frame.json`) is drawn with the same `ModelLibrary` and display
  transforms as the other copied item models; the stamped block cube is drawn with the
  block's own 1.7.10 icons and `getRenderColor` tint. A missing, throwing or incomplete
  block icon set leaves the frame alone (no cube). See §8.

## 7. Original files read/adapted

Code: `client/SccClientSetup.java`, `client/SccClientEvents.java` (tickFlip/ease),
`client/gear/GearClient.java` (model properties), `client/gear/GearLook.java` (spinFrame,
igniteStage, held keys), `client/cosmos/CosmosClient.java` (designed property),
`network/WrenchItem.java` (spinTick), `network/WirelessTerminalItem.java` (flip fields).
Java ports: `itemmodel/*`, `client/itemmodel/*`, `ItemWrench.java` (spinTick), small
registration calls in `GearClient`, `PartsClientProxy`, `TerminalClientProxy`, `ClientProxy`
(facade), `FacadeItemRenderer.java` -> `FacadeCube.java` and `ItemModelRenderer.java`.

## 8. Audit: `builtin/entity` and multi-box models (items and blocks)

Every port item and block whose original model is `builtin/entity` or has more than one
element is listed here. "Port" says how the port draws it and whether it still shows a flat
sheet of parts. Only one was wrong before this task: the facade item drew
`facade_frame.png` as a flat icon off the middle of the slot and ignored the stamped block.
It now draws the original frame boxes and the stamped block cube (see §8.1). All other
entries already drew in 3D; blocks marked *full cube* use the original per-face icons with
the original display transform, but the port draws a solid 1.7.10 block cube instead of the
original inset box frame (no flat sheet and no missing colour; a documented simplification,
not a flat-sheet bug).

### Items

| Item (port) | Original model | Port |
|---|---|---|
| `design_brush` | `item/design_brush.json` (5 boxes, tintindex 0) | 3D in GUI, hand and ground (`ItemModelRenderer`); brush design tint |
| `guide` | `item/guide.json`, `guide_open1.json`, `guide_open2.json` (8 boxes) | 3D everywhere; open animation frames |
| `network_tool` | `item/network_tool.json` (4 boxes) | 3D everywhere |
| `portable_scanner` | `item/portable_scanner.json` (4 boxes) | 3D everywhere |
| `settings_card` | `item/settings_card.json` (4 boxes) | 3D everywhere |
| `wireless_terminal` | `wireless_terminal.json`, `_open1..4` (7/6 boxes) | 3D everywhere; open animation |
| `wireless_crafting_terminal` | `wireless_crafting_terminal.json`, `_open1..4` (7/6 boxes) | 3D everywhere; open animation |
| `wrench` | `wrench.json`, `wrench_spin1..3.json` (9 boxes) | 3D everywhere; spin frames |
| `stellar_drill` | `stellar_drill.json` + `gear3d/drill_*` (`separate_transforms`, multi-box base) | 3D in hand, ground and item frame; GUI flat icon as original; design tint |
| `stellar_blade` | `stellar_blade.json` + `gear3d/blade_*` (`separate_transforms`, multi-box base) | 3D in hand, ground and frame; GUI flat icon as original; design tint |
| `stellar_bow` | `stellar_bow.json` + `gear3d/bow_*` (`separate_transforms`, multi-box base) | 3D in hand, ground and frame; GUI flat icon as original; design tint |
| `star_shield`, blocking variant | `star_shield.json`, `star_shield_blocking.json` (`builtin/entity`, 2-box ShieldModel) | 3D in hand, first person, ground and item frame (`StarShieldRenderer`); GUI flat `star_shield_icon` as original |
| `facade` | `facade.json` (`builtin/entity`, 5-box `facade_frame.json` + 0.3125 block cube) | **repaired**: 3D frame + stamped cube in slot, hand, ground and frame; tint and alpha; blank = frame alone; see §8.1 |
| `chrono_dial` | `chrono_dial.json` (`builtin/entity`) | Not ported (Chrono Dial block/item absent) |
| `substance` | `substance.json` (`builtin/entity`) | Not ported (fluid/chemical pseudo-item absent) |
| `wormhole_remote` | `wormhole_remote.json` (4 boxes) | Not ported (Wormhole Gate/Remote absent) |

### Blocks

| Block (port registry) | Original model | Port |
|---|---|---|
| `cable` (and internal `cable_covered`) | `block/cable_item.json` (3 boxes), `cable_core/arm`, `cable_port_*` | `CableRenderer`: core + arms in the slot, core/arms/connectors/panels in world (3D) |
| `calculator_controller` | `block/calculator_controller(_active).json` (7 boxes) | full 3D cube with per-face active textures (`BlockCalculatorController.getIcon`); inset frame simplified |
| `item_storage`, `fluid_storage`, `energy_storage` (6 tiers each = 18 blocks) | `block/<kind>[_<tier>].json` (+ `_fill1..4`, `_top`, `_bottom`; 7 boxes) | full 3D cube with base/fill/top/bottom icons (`BlockVaultStorage.getIcon`); inset frame simplified. Chemical/source/soul storage and their models are not ported |
| `breaking_calculator` + 5 tiers | `block/breaking_calculator*.json` (13 boxes + active) | `BreakingCalculatorRenderer` 13 boxes with active textures |
| `interface` | `block/interface.json` (13 boxes) | full 3D cube with per-face icons; inset frame simplified |
| `requester` | `block/requester.json` (13 boxes) | full 3D cube with per-face icons; inset frame simplified |
| `constructor` | `block/constructor.json` (8 boxes) | full 3D cube with per-face icons; inset frame simplified |
| `destructor` | `block/destructor.json` (8 boxes) | full 3D cube with per-face icons; inset frame simplified |
| `redstone_emitter` | `block/redstone_emitter(_lit).json` (13 boxes) | `PartsBlockRenderer` 13 boxes |
| `toggle_bus` | `block/toggle_bus(_open).json` (13 boxes) | `PartsBlockRenderer` 13 boxes + cable arms |
| `item_collector` | `block/item_collector.json` (13 boxes) | `PartsBlockRenderer` 13 boxes |
| `storage_terminal` | `block/terminal.json` (13 boxes) | `TerminalBlockRenderer` 13 boxes |
| `crafting_terminal` | `block/crafting_terminal.json` (12 boxes) | `TerminalBlockRenderer` 12 boxes |
| `transfer_calculator` + 5 tiers | `block/transfer_calculator*.json` (13 boxes + active) | `TransferCalculatorRenderer` 13 boxes with active textures |
| `processing_calculator` + 5 tiers | `block/processing_calculator*.json` (22 boxes + active) | full 3D cube with per-face `getIcon` active textures; 22-box frame simplified |
| `network_antenna` | `block/network_antenna.json` (7 boxes) | `WirelessBlockRenderer` 7 boxes |
| `wireless_transmitter`, `wireless_receiver` | `block/wireless_*.json` (2 boxes + active) | `WirelessBlockRenderer` 2 boxes with active textures |
| `sky_harvester`, `big_sky_harvester`, `huge_sky_harvester` | `block/sky_harvester*.json` (12/13/13 boxes) | `SkyBlockRenderer` + `StarModel` original boxes; formed state hidden, TESR tower |
| `harvester_mast` | `block/harvester_mast.json` (21 boxes) | `SkyBlockRenderer` + `StarModel` 21 boxes; formed state TESR |
| `harvester_mirror` | `block/harvester_mirror.json` (10 boxes) | `SkyBlockRenderer` + `StarModel` 10 boxes; formed deck + frame ports |
| `star_anvil` | `block/star_anvil.json` (6 boxes) | `ForgeRenderer` 6 boxes |
| `star_forge` | `block/star_forge.json` (15 boxes) | `ForgeRenderer` + `StarModel` 15 boxes; formed state TESR |
| `star_forge_frame` | `block/star_forge_frame.json` (11 boxes) | `ForgeRenderer` + `StarModel` 11 boxes; formed frame ports |
| `focus_pylon` | `block/focus_pylon.json` (8 boxes) | `ForgeRenderer` + `StarModel` 8 boxes |
| `energizing_socket` | `block/energizing_socket.json` (9 boxes) | `SocketBlockRenderer` 9 boxes |
| `stellar_distributor` + 5 tiers | `block/stellar_distributor*.json` (9 boxes + active) | `DistributorRenderer` 9 boxes with active textures |
| `calculation_crafter` + 5 tiers | `block/calculation_crafter*.json` (7 boxes + active) | `CrafterRenderer` 7 boxes with active textures |
| `big_calculation_crafter` + 5 tiers, `huge_calculation_crafter` + 5 tiers | `block/great_crafter_*.json` (8 boxes; `_formed` 4 boxes) | `CrafterRenderer` 8/4 boxes + `GreatCrafterRenderer` effects |
| `crafter_lattice` | `block/crafter_lattice*.json` (3 boxes; formed 2) | `CrafterRenderer` 3/2 boxes |
| `crafter_spire` | `block/crafter_spire*.json` (5 boxes; formed 7) | `CrafterRenderer` 5/7 boxes |

Single-box models are outside the multi-box list and are also drawn as 3D boxes by
`PanelItemRenderer` / their ISBRH: `storage_connector`, `storage_monitor`,
`crafting_monitor`, `calculator_monitor`, `security_terminal`, `wall_terminal`,
`wall_crafting_terminal`, `wall_redstone_emitter`, `wall_transfer_calculator*`,
`wall_processing_calculator*`, and the single-box `starlight_lamp*` / `starlight_glass*` /
`starlight_path*` deco blocks. `star_quarry*` uses the vanilla full-cube
`orientable_with_bottom` model (plus its TESR); `starlight` is an invisible light block.
Unported original multi-box block families (planetarium, stellar cradle, wormhole gate,
EMC/matter/job links, chisel/reconstructor/gooey/transformation/logic calculators,
confinement coil, constellation pedestal, meteors, etc.) are not in the port.

### 8.1 Facade item renderer (`FacadeItemRenderer` in the original)

- **Frame**: the five boxes of `item/facade_frame.json` (top/bottom bars y 2.5..4 and
  12..13.5, side bars x 2.5..4 and 12..13.5 for y 4..12, all z 7.3..8.7; inner plate
  3.9..12.1 x 3.9..12.1 x 7.4..8.0), normalized /16 and loaded through `ModelLibrary` so
  UVs and display transforms are the original ones. Its 16x16 sheet uses only the two
  8x8 parts in the left half: side faces `[0,0,8,8]`, top/bottom and inner plate
  `[0,8,8,16]`.
- **Stamped block cube** (`FacadeCube`): from the original `FacadeItemRenderer.cube`
  transform `translate(0.34375, 0.34375, 0.3125)` and `scale(0.3125, 0.3125, 0.3125)`, i.e.
  normalized x/y `0.34375..0.65625`, z `0.3125..0.625`. All six faces are drawn, in block
  side order down/up/north/south/west/east, with `Block.getIcon(side, meta)` (so grass,
  leaves, glass, logs, furnaces, etc. use their own per-face icon), `Block.getRenderColor(meta)`
  tint (grass/leaves), alpha test for glass holes, no culling, and the block face shade
  factors `0.5/1/0.8/0.8/0.6/0.6`. Blank facades and blocks whose icon is null, incomplete
  or throws draw the frame alone.
- **Contexts**: the original `facade.json` display entries (`gui` 22/-28/-8, `ground`
  0/0/0 translation 0/3/0 scale 0.5, `fixed` 0/180/0, `thirdperson_righthand` 0/-90/25
  translation 0/4/2 scale 0.75, `firstperson_righthand` 0/-90/25 translation 1.13/3.2/1.13
  scale 0.68) come from `facade_frame.json` (identical to `facade.json`). `ModelNode`
  converts them to the 1.7.10 matrices used by the other catalog models for slot, first
  person, third person, ground and item frame.
- **Geometry checks** (`FacadeItemModelTest`): frame bounds and 120 vertices, every UV
  rectangle inside one of the two painted 8x8 sheet parts, combined frame + cube inside
  the 16x16 slot and centered within one pixel, cube bounds/placement and all six normals
  present; `FacadeIconTest` covers missing/throwing icons.
