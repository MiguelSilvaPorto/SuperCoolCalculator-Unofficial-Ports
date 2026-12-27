# Worn 3D Exo armour and Star Wings (SCC 1.7.3 → 1.7.10 Forge)

Study of the worn Exo armour model and the Star Wings of Super Cool Calculator
**1.7.3** (MIT, XxRonaldxX) and how the 1.7.10 port maps them. Only the
following 1.7.3 sources were read:

- `de/scc/calculator/client/gear/ExoArmorModel.java`
- `de/scc/calculator/client/gear/ExoModelClient.java`
- `de/scc/calculator/client/gear/StarWingsClient.java`
- what those call: `gear/StellarExoItem.java`, `gear/GearDesign.java`,
  `gear/StellarGear.java` (wings/tier helpers), `gear/ExoEvents.java` (wings
  readiness/flight state), `client/gear/GearHologram.java` (the only other
  caller of `ExoArmorModel`, which shows the two texture layers and their
  tints), and `net.minecraft.client.model.ElytraModel` from the 1.21.1 client
  called by `StarWingsClient` (geometry/UV/animations).
- assets: `x/assets/scc/exo3d/<tier>.json` (6 files),
  `x/assets/scc/textures/models/armor/stellar_exo3d_<tier>[_design].png`,
  `x/assets/scc/textures/entity/star_wings.png` and `star_wings_glow.png`.

Every part and every box of all six tiers is listed as numbers in the data
file `versions/1.7.10/src/test/resources/worn-armour-parts.tsv`, copied
digit-for-digit from the original JSON files. The port's model is loaded from
the original JSON files copied to
`assets/scc_unofficial/exo3d/<tier>.json`, and the test compares the loaded part
table (names, parents, slots, pivots, rotations, every box UV/size/inflation,
glow, animations, texture size, pulse) against that TSV.

## 1. Model data (original `ExoArmorModel.java` + `exo3d/*.json`)

### 1.1 File layout

Each tier has one JSON file at `assets/scc/exo3d/<tier>.json`:

```json
{
  "_comment": "Erzeugt von tools/make_exo3d.py - nicht von Hand aendern.",
  "texture": [128, 128],
  "pulse": [0.88, 0.05],
  "parts": [
    {
      "name": "helm", "parent": "head", "slot": "head",
      "pivot": [0, 0, 0], "rot": [0, 0, 0],
      "boxes": [[0, 0, -4, -8, -4, 8, 8, 8, 0.6, 0.6, 0.6]]
    }
  ]
}
```

| Tier | id / file | texture W×H | pulse `[min, speed]` | parts | boxes |
|---:|---|---|---|---:|---:|
| 0 | `base.json` | 128×128 | 0.88, 0.05 | 91 | 95 |
| 1 | `red_dwarf.json` | 128×128 | 0.72, 0.09 | 119 | 132 |
| 2 | `yellow_star.json` | 128×128 | 0.84, 0.06 | 130 | 137 |
| 3 | `blue_giant.json` | 128×128 | 0.78, 0.12 | 126 | 132 |
| 4 | `neutron_star.json` | 128×128 | 0.62, 0.31 | 146 | 147 |
| 5 | `singularity.json` | 128×256 | 0.75, 0.05 | 122 | 129 |

The inflated `texture` pair is passed to `LayerDefinition.create(mesh, w, h)`.
`singularity` is the only tier whose texture is double height (128×256); all
other tiers use 128×128. Every texture (`<tier>.png` and
`<tier>_design.png`) exists in the asset folder with exactly the declared
size. The design textures are greyscale masks (RGB ≈ grey 107..255, alpha
0/255) occupying the same UV pieces as the base texture; the base textures
are already coloured per tier (with bright glow pixels).

### 1.2 Part fields

| JSON field | meaning | 1.7.10 `ModelRenderer` equivalent |
|---|---|---|
| `name` | unique part name | part name for tests / map key |
| `parent` | one of the six roots `head`, `body`, `right_arm`, `left_arm`, `right_leg`, `left_leg`, or another part (animated hub such as `core_spin`, `bh`, `r_wing`, …) | child of `bipedHead` / `bipedBody` / `bipedRightArm` / `bipedLeftArm` / `bipedRightLeg` / `bipedLeftLeg` or of that part |
| `slot` | `head`, `chest`, `legs` or `feet`: only parts of the worn piece's slot are visible | `showModel = slot.equals(pieceSlot)` |
| `pivot` | `[x, y, z]` in model pixels, relative to parent's pivot | `rotationPointX/Y/Z` |
| `rot` | `[x, y, z]` degrees, rotation before children | `rotateAngleX/Y/Z` in radians (`deg * π/180`) |
| `boxes` | array of `[u, v, x, y, z, w, h, d, growX, growY, growZ]` | one custom box per entry, own UV offset and own 3-axis inflation (see §4.2) |
| `glow` | optional boolean: part is drawn at full brightness with pulsing tint | golden list, second render pass |
| `spin` | optional `[x, y, z]` additive rotation in degrees per unit of age | added to base `rotateAngle` each frame |
| `bob` | optional `[amplitude, speed, phase]` | added to base pivot Y |
| `sway` | optional `[x, y, z, speed, phase]` | additive rotation `sway[axis] * sin(age*speed+phase)` |

Roots are created empty with the vanilla `HumanoidModel` coordinates, which
are the same as 1.7.10 `ModelBiped`'s rotation points:
`head (0,0,0)`, `body (0,0,0)`, `right_arm (-5,2,0)`, `left_arm (5,2,0)`,
`right_leg (-1.9,12,0)`, `left_leg (1.9,12,0)`. There is also an unused empty
`hat` root in the original; it has no parts in any tier.

### 1.3 Boxes, texture offsets, size and 3-axis inflation

A box entry is `[u, v, x, y, z, w, h, d, growX, growY, growZ]`:

- `u, v`: texture offset (integer pixels) in the tier texture. A part may have
  several boxes, and **different boxes of the same part can have different
  `(u, v)`**. Example: `r_pauldron` in `base.json` has boxes at `(75,67)` and
  `(0,40)`; `singularity` has parts with up to 3 boxes.
- `x, y, z`: minimum corner in parent pixels (Y down like all Minecraft
  models: negative Y is up).
- `w, h, d`: integer box dimensions in pixels.
- `growX, growY, growZ`: per-axis `CubeDeformation` in pixels (e.g. `0.6,0.6,0.6`
  for the helmet shell, `0.75,0.2,0` for the brow, `-0.3,0,-0.1` for a heel
  wing). Inflate subtracts `grow*` from the minimum corner and adds it to the
  maximum corner, independently on each axis. UVs use the original `w, h, d`,
  not the inflated size.
- UV layout is the standard Minecraft box layout: total width `2(w+d)`, height
  `d+h`. Within a box, the faces are: side faces left/front/right/back in a
  row starting at `v+d` (`u..u+d`, `u+d..u+d+w`, `u+d+w..u+d+w+d`,
  `u+d+w+d..u+2w+2d`, height `h`), top at `(u+d,v)..(u+d+w,v+d)`, bottom at
  `(u+d+w,v)..(u+d+2w,v+d)`. All boxes of all tiers fit inside the declared
  texture (`maxU <= 128`, `maxV <= 129` for singularity's 256; worst other
  tier: 121).
- Some parts are **empty boxes** (pivot/rotation hubs whose glow children carry
  the geometry): `core_spin` (all tiers starting red_dwarf), `r_wing`/`l_wing`
  (yellow_star), `halo` (blue_giant), `r_beamspin`/`l_beamspin`/`r_aring`/
  `l_aring`/`r_gring`/`l_gring` (neutron_star), `bh`/`bh_tilt`/`r_orbit`/
  `l_orbit` (singularity). They still rotate/animate and parent visible parts.

### 1.4 Which parts show for which piece

`slot` is the only visibility criterion. Every part of a tier is loaded, and
for a worn piece of slot `S`, `part.visible = (part.slot == S)`. The four
pieces are the same for every tier; the counts are:

| Tier | head (helmet) parts / boxes / glow / anim | chest (chestplate) | legs (leggings) | feet (boots) |
|---|---:|---:|---:|---:|
| base | 15 / 15 / 3 / 0 | 43 / 45 / 8 / 0 | 15 / 17 / 5 / 0 | 18 / 18 / 6 / 0 |
| red_dwarf | 16 / 16 / 3 / 0 | 66 / 75 / 19 / 9 | 17 / 21 / 7 / 0 | 20 / 20 / 8 / 0 |
| yellow_star | 24 / 24 / 8 / 0 | 67 / 68 / 23 / 3 | 17 / 21 / 7 / 0 | 22 / 24 / 8 / 0 |
| blue_giant | 26 / 25 / 13 / 1 | 63 / 66 / 25 / 1 | 17 / 21 / 7 / 0 | 20 / 20 / 8 / 0 |
| neutron_star | 22 / 20 / 7 / 2 | 69 / 70 / 31 / 3 | 17 / 21 / 7 / 0 | 38 / 36 / 24 / 2 |
| singularity | 16 / 18 / 3 / 0 | 69 / 70 / 27 / 4 | 17 / 21 / 7 / 0 | 20 / 20 / 8 / 0 |

(`parts / boxes / glow parts / animated parts` for that piece; hidden parts
are still in the model but never drawn. No part's parent has a different slot
from the child in any tier.)

The common base set has 91 parts (helm, torso, sleeves, hips, pants, boots,
head details, chest plates, pauldrons, gauntlets, belt, leg/feet plates, glow
lines). Higher tiers replace/add tech parts and remove `antenna`:
red_dwarf adds `core_spin*`, `sink0/1`, back fins, etc.; yellow_star adds core
rays and wing edges; blue_giant adds halo and lenses; neutron_star adds
antennas, pulsars, beam spin rings and arm/leg rings; singularity adds horns,
black-hole parts and orbiting fragments. The exact rows are in
`worn-armour-parts.tsv`.

Glow parts per tier (all slots):

- **base**: `visor`, `r_earlight`, `l_earlight`, `core`, `spine_line`,
  `r_exhaust`, `l_exhaust`, `r_ventlight`, `l_ventlight`, `r_armline`,
  `l_armline`, `buckle_light`, `r_kneelight`, `l_kneelight`, `r_seam`,
  `l_seam`, `r_shinline`, `l_shinline`, `r_heelglow`, `l_heelglow`,
  `r_soleglow`, `l_soleglow`.
- **red_dwarf / yellow_star / blue_giant / neutron_star / singularity**:
  the base glow parts plus, per tier, the new glow parts:
  - red_dwarf: `core_spin0..3`, `r_pec_c`, `l_pec_c`, `back_plate_c`,
    `r_pauldron_c`, `l_pauldron_c`, `r_gauntlet_c`, `l_gauntlet_c`,
    `r_thigh_c`, `l_thigh_c`, `r_shin_c`, `l_shin_c` (the `_c` parts exist in
    all higher tiers).
  - yellow_star: `ray0_tip..ray4_tip`, `r_wing_hi_edge`, `r_wing_lo_edge`,
    `l_wing_hi_edge`, `l_wing_lo_edge`.
  - blue_giant: `halo0..9`, `r_lens`, `l_lens`, `spinelight0..3`.
  - neutron_star: `core_spin0..3`, `r_pulsar`, `l_pulsar`, `r_beam`, `l_beam`,
    `r_aring0..5`, `l_aring0..5`, `r_gring0..7`, `l_gring0..7`, and `_c`.
  - singularity: `core_spin0..3`, `bh_photon`, `bh_disk`, `r_frag0..2`,
    `l_frag0..2`, and `_c`.

### 1.5 Animations (`spin`, `bob`, `sway`)

`ExoModelClient.setupModelAnimations(..., float ageInTicks, ...)` stores the
rendered entity's age in `model.age` (the `ageInTicks` parameter in 1.21;
in 1.7.10 this is the `ageInTicks` argument of `setRotationAngles`/`render`,
i.e. `ticksExisted + partialTicks`). Every frame `animate()` first restores the
part's base pose and then applies:

- `spin`: `part.xRot += spin[0] * age * π/180`, same for Y and Z.
- `bob`: `part.y += bob[0] * sin(age * bob[1] + bob[2])`.
- `sway`: `t = sin(age * sway[3] + sway[4]) * π/180`; `part.xRot += sway[0]*t`,
  Y with `sway[1]`, Z with `sway[2]`.

Animated parts (all are visible only for their slot):

- red_dwarf: `core_spin` (spin Z 6), `r_backfin0..3` / `l_backfin0..3`
  (sway Y ±4, speed 0.12, phases 0, .7, 1.4, 2.1).
- yellow_star: `core_spin` (spin Z 6), `r_wing` / `l_wing` (sway Z ±5, speed
  0.06, phase 0).
- blue_giant: `core_spin` (spin Z 6), `halo` (spin Z 1.6).
- neutron_star: `core_spin` (spin Z 6), `r_beamspin` / `l_beamspin` (spin Y
  ±14), `r_aring` / `l_aring` (spin Y ±5), `r_gring` / `l_gring` (spin Y ±4).
- singularity: `core_spin` (spin Z 6), `bh_disk` (spin Y 2.2), `r_orbit` /
  `l_orbit` (spin Y ±3 and bob `0.6 * sin(age*0.11 + phase)`, phases 0 and
  1.7, pivot Y moves from -6.4 by bob).
- base: none.

### 1.6 Glow, pulse, colour and energy

- **Layers and textures** (1.21): `StellarExoItem` has an armour material with
  two layers, `stellar_exo_base` (no tint, colour `-1`/white) and
  `stellar_exo_design` (dyeable). `getArmorTexture` appends `_design` when the
  layer texture path contains `stellar_exo_design`, and otherwise returns
  `textures/models/armor/stellar_exo3d_<tier>.png`. `ExoModelClient`
  `getArmorLayerTintColor(itemStack, entity, layer, layerIndex, color)` returns
  `-1` (no tint) for layer index 0 and `GearDesign.color(stack)` (`0xFF000000 |
  colour`) for layer index 1; when no design is painted `GearDesign.color`
  returns `-1`, and the original returns `0` (transparent black, so the design
  layer is invisible). `GearHologram.armor` shows the same two passes: base
  texture with colour `-1`, then, only if `GearDesign.color >= 0`, the
  `_design` texture with `0xFF000000 | colour`.
- **Glow pass** (`ExoArmorModel.renderToBuffer`):
  1. `animate()`.
  2. Hide all glow parts; render the model normally (solid non-glow parts,
     normal lighting and layer tint).
  3. Show glow parts again; if the model has glow parts, set `skipDraw` on all
     solid parts, compute
     `pulse = pulseMin + (1 - pulseMin) * (0.5 + 0.5 * sin(age * pulseSpeed))`
     and render again with packed light `15728880` (`0xF000F0`, full bright)
     and the layer tint colour RGB scaled by `pulse` (`scale(argb, pulse)`
     scales only R/G/B, alpha unchanged). Then clear `skipDraw`.
  - Glow parts therefore always appear at full bright, pulsing between
    `pulseMin` and 1.0 of the tint; solid parts never appear in the glow pass.
  - A model with no glow parts for the piece skips the second pass.
- **Energy**: neither `ExoArmorModel` nor `ExoModelClient` nor
  `StarWingsClient` reads FE/energy. The worn 3D model, its pulse animation
  and its glow always render, even when the piece has 0 FE. FE only controls
  the other Exo systems (`ExoEvents`: star hull, plasma shield, flight, night
  vision, solar skin, gravity boots, event horizon; `ExoClient` shield HUD
  draws off/on diamonds from `StellarGear.energy`). The port keeps this rule:
  no energy check and no extra allocation in the model.
- **Design colour** is stored per stack (`GearDesign.color`), not in the
  model; the port passes the current stack's design colour to the shared model
  instance on each `getArmorModel` call (no per-frame allocation) and renders
  the design layer itself when a design is set.

## 2. Star Wings (`StarWingsClient.java` + vanilla `ElytraModel` 1.21.1)

- `StarWingsClient.WingsLayer` is added to every `PlayerRenderer`. In
  `render` it reads the chest stack and renders only if
  `StellarGear.wingsElytra(chest)` (wings installed: `MODE_WINGS` bit 128, and
  elytra mode bit 256; installing Star Wings via the Star Anvil sets both
  bits).
- Textures: `scc:textures/entity/star_wings.png` (64×32) and
  `scc:textures/entity/star_wings_glow.png` (64×32). Both have their pixels
  only in the box UV area `u=22..45, v=0..21`. The base wing pass uses
  `RenderType.armorCutoutNoCull(TEXTURE)` with the player's enchantment foil
  buffer (no tint). The glow pass uses `RenderType.eyes(GLOW)` at light
  `15728880` (full bright). It does **not** pulse in the original.
- Before rendering, the layer translates the pose stack by `(0, 0, 0.125F)`
  (2 pixels behind the player in model space), copies properties from the
  player model (`copyPropertiesTo`, i.e. `attackTime`, `riding`, `young`),
  calls `ElytraModel.setupAnim(entity, limbSwing, limbSwingAmount,
  ageInTicks, netHeadYaw, headPitch)`, renders the base texture, renders the
  glow texture, and pops the pose.
- Vanilla 1.21.1 `ElytraModel.createLayer()` geometry (this is what the
  original renders):
  - `left_wing`: box `(-10, 0, 0)` size `10×20×2`, `texOffs(22, 0)`, **inflate
    1 on all axes** (`CubeDeformation(1)`), pivot `(5, 0, 0)`, initial
    rotation `(x=0.2617994, y=0, z=-0.2617994)` rad (15°, 0, -15°), no mirror.
  - `right_wing`: box `(0, 0, 0)` size `10×20×2`, `texOffs(22, 0)`, inflate 1,
    **mirrored**, pivot `(-5, 0, 0)`, rotation `(0.2617994, 0, 0.2617994)`.
  - texture size 64×32.
- Vanilla `ElytraModel.setupAnim`:
  - defaults `f = 0.2617994` (left xRot), `f1 = -0.2617994` (left zRot),
    `f2 = 0` (left y offset), `f3 = 0` (left yRot).
  - if `isFallFlying()`: `f4 = 1`; if velocity Y < 0, `f4 = 1 - (-normalizedY)^1.5`;
    `f = f4*0.34906584 + (1-f4)*f`; `f1 = f4*(-π/2) + (1-f4)*f1`.
  - else if `isCrouching()`: `f = 0.6981317` (40°), `f1 = -0.7853982` (-45°),
    `f2 = 3.0` (translate wings down 3 px), `f3 = 0.08726646` (5°).
  - `left_wing.y (offset) = f2`.
  - For `AbstractClientPlayer`, the values are smoothed with a factor 0.1
    from `elytraRotX/Y/Z` fields on the player: `elytraRotX += (f -
    elytraRotX)*0.1`, `elytraRotY += (f3 - elytraRotY)*0.1`,
    `elytraRotZ += (f1 - elytraRotZ)*0.1`; wing rotation =
    `(xRot=elytraRotX, yRot=elytraRotY, zRot=elytraRotZ)`.
  - For other living entities: `left_wing.xRot = f`, `left_wing.zRot = f1`,
    `left_wing.yRot = f3`.
  - Right wing copies: `yRot = -left.yRot`, `y = left.y`, `xRot = left.xRot`,
    `zRot = -left.zRot`.
  - Thus folded (standing; slightly swept back), crouched (folded down), and
    gliding/flying (spread, computed from vertical velocity) are all states of
    the same `ElytraModel`; there is no separate creative-flying branch in
    vanilla `ElytraModel`.

## 3. 1.7.10 mapping (differences and decisions)

### 3.1 Model class, cache and textures

- The port implements `client.gear.ExoArmorModel extends ModelBiped`, one
  shared instance per `(tier 0..5, piece 0..3)` in a static cache
  (`CACHE[6][4]` + `FAILED[6][4]`, with a `clearCache()`). `getArmorModel`
  returns that instance for the item's tier and the 1.7.10 armour pass slot
  `0=head, 1=chest, 2=legs, 3=boots` (the same order as `ItemArmor.armorType`
  and the Forge `slot` argument of `Item.getArmorModel`).
- The JSON files are copied to `assets/scc_unofficial/exo3d/<tier>.json` and
  parsed lazily once per tier (Gson from the Minecraft classpath), not on the
  render thread per frame. All part geometry/boxes (fixed) is created once per
  7.10 model instance; the four piece models of a tier are built from the same
  parsed definitions but each has its own renderer state/visibility because
  `getArmorModel` is per piece. Per-frame rendering reuses those objects and
  never allocates lists or model boxes; only GL state fields are touched.
- 1.7.10 `getArmorTexture(stack, entity, slot, type)`:
  - `type == null` or `""`: `scc_unofficial:textures/models/armor/stellar_exo3d_<tier>.png`.
  - `"overlay"`: `scc_unofficial:textures/models/armor/stellar_exo3d_<tier>_design.png`.
  - It ignores `slot` (the original returns the same 3D texture for all four
    pieces) and does not create a new path per frame? It builds the string
    from the tier and design; the model itself caches `ResourceLocation`s for
    rendering. `getArmorTexture` with `"overlay"` returns the design texture
    for that tier even when no design is painted (the original layer exists
    for every tier); the model only draws it when a design colour is present.
- `StellarExoItem` overrides `getArmorModel(EntityLivingBase, ItemStack, int)`
  (`@SideOnly(Side.CLIENT)`) and returns `ExoArmorModel.get(tier, slot)` or
  `null` on load failure. The model's design colour/current stack state is set
  from the stack in this call (shared instance, no allocation). No client
  classes are referenced by common code; `getArmorModel` is annotated
  `@SideOnly(Side.CLIENT)` and the model lives in `client.gear`.

### 3.2 Axes, boxes, UVs, texture size, mirror

- 1.21 `ModelPart` coordinates are pixels with Y down and rotation order
  `Z,Y,X` (`Quaternionf.rotationZYX`). 1.7.10 `ModelRenderer` uses the same
  pixel coordinates (scaled by `0.0625` at render time), `rotateAngleX/Y/Z`
  in radians, and applies `glRotatef` Z, Y, X in that order; the conversion is
  direct: `rotationPoint = pivot`, `rotateAngle = rot * π/180`. Root points
  match `ModelBiped` defaults, so the model attaches its parts under the
  existing `bipedHead/body/arms/legs`.
- `ModelRenderer.addBox(x,y,z,w,h,d,inflation)` only supports **one** scalar
  inflation and one `(u,v)` texture offset per `ModelRenderer`. Both are
  insufficient: the original has independent `growX/growY/growZ` and multiple
  boxes per part with different `(u,v)`. The port therefore uses a custom
  `ExoPart extends ModelRenderer` with a list of `ExoBox`es; each box builds
  its own six `TexturedQuad`s from the 1.7.10 `ModelBox` layout with the three
  inflations applied to the minimum/maximum corners independently, and UVs
  computed with `u,v,w,h,d` divided by the tier's declared `textureWidth/Height`
  (`setTextureSize(128,128)` or `(128,256)` on every part). The display list is
  compiled lazily like `ModelRenderer.compileDisplayList` (`Tessellator`,
  one quad list draw per face) and reused every frame.
- Mirroring is implemented in the box builder (swap min/max X and flip quad
  faces), as in `ModelBox`; no Exo JSON part sets `mirror` (the Star Wings
  right wing does, see §3.6).
- The design texture is a grayscale mask; the port renders the base layer
  untinted (white) and, when `GearDesign.color(stack) >= 0`, the design layer
  with `0xFF000000 | colour` (same tint rule as original layer 1), including
  glow pixels. The base texture pass is drawn first; the design pass second.

### 3.3 Pose fields in 1.7.10 (`ModelBiped`)

1.7.10 Forge calls `Item.getArmorModel(entityLiving, stack, slot)` from
`RenderPlayer.shouldRenderPass` and `RenderBiped.shouldRenderPass` (used by
zombies/skeletons and by other mods' armour stands based on `RenderBiped`).
The renderer copies only `onGround`, `isRiding` and `isChild` from the main
model to the model returned by `getArmorModel` before rendering; it sets
`isSneak`, `heldItemRight`, `aimedBow` and `heldItemLeft` only on its own
vanilla `ModelBiped` fields (`modelArmor`, `modelArmorChestplate`,
`modelBipedMain`), not on our custom instance. In addition, `onGround` in
`ModelBase` is not the entity's ground flag in 1.7.10: it is the swing progress
(`renderSwingProgress`) used by `ModelBiped.setRotationAngles`.

The port's `ExoArmorModel.setRotationAngles` therefore copies **all** pose
fields from the entity on every call before calling `super.setRotationAngles`:

- `isSneak = entity.isSneaking()` (all entities, players/zombies/stands).
- `isRiding = entity.isRiding()`, `isChild = entity instanceof EntityLivingBase
  && ((EntityLivingBase) entity).isChild()` (also re-derived, so a renderer
  that forgot to copy them still gets the right pose).
- `heldItemRight`: 1 if `EntityLivingBase.getHeldItem() != null`; for
  `EntityPlayer` using an item with `EnumAction.block`, 3 (vanilla RenderPlayer
  rules). `heldItemLeft = 0` (1.7.10 has no off-hand).
- `aimedBow`: for `EntityPlayer` with `getItemInUseCount() > 0` and the used
  stack's `getItemUseAction() == EnumAction.bow`; false otherwise.
- `onGround` (swing progress) is left as the renderer copied it so the walk
  swing and attack swing arms work; `ModelBiped.setRotationAngles` then
  applies the normal 1.7.10 sneak/riding/item/bow limb rotations.

All Exo parts are children of the six biped roots and the `ExoPart` renderer
walks children inside the parent transform; therefore every part receives the
full root pose (sneaking shifts/rotates body/head/arms/legs, riding rotates
legs/arms, held item raises the arm, bow aims both arms, child scaling is
reproduced by the model's own `render` following `ModelBiped.render`'s 0.5
child branch). `render` is overridden instead of calling `ModelBiped.render`
so the base/design/glow passes can be controlled without changing the pose
fields per pass.

### 3.4 Rendering passes and GL state

1.7.10 has fixed-function GL rather than `RenderType`/`VertexConsumer`:

- `ExoArmorModel.render(Entity, limbSwing, limbSwingAmount, ageInTicks,
  headYaw, headPitch, scale)` sets `age = ageInTicks`, copies pose fields,
  calls `super.setRotationAngles`, applies animations to the visible part
  pose, then renders:
  1. Normal base solid pass using the caller's bound base texture, current
     GL colour and normal lightmap (only non-glow visible parts).
  2. Base glow pass for glow parts: saves current lightmap
     (`OpenGlHelper.lastBrightnessX/Y`), sets full bright
     (`OpenGlHelper.setLightmapTextureCoords(lightmapTexUnit, 240, 240)`),
     saves current GL colour, multiplies RGB by the pulse factor, draws only
     glow parts, then restores lightmap and colour.
  3. Design pass if `GearDesign.color(stack) >= 0` and the design texture is
     bound: binds the design texture (using a cached `ResourceLocation`),
     draws solid parts tinted `design colour` (multiplied by any caller colour
     for hurt flash? normal passes caller white), draws glow parts with
     full-bright pulse × design colour, and restores the base texture.
  4. All passes restore the caller's GL colour, lightmap coordinates, texture
     binding and render phase; matrices are pushed/popped inside parts.
- The model detects non-normal passes when invoked by vanilla's other render
  passes: if `GL_TEXTURE_2D` is disabled (hurt flash) or the bound texture is
  not the model's base texture (enchantment glint), it draws all visible
  parts once with the current caller texture/colour and does not rebind or
  retint textures; vanilla's glint and hurt overlay therefore keep working.
- `GL11.glGetFloat(GL_CURRENT_COLOR, ...)` uses one static scratch
  `FloatBuffer`; no per-frame heap allocation occurs in the model.

### 3.5 Energy, animation and visibility in the port

- Visibility: every parsed part gets `showModel = slot.equals(piece)`;
  hidden parts stay in the hierarchy for pivot/parent relationships, glow
  lists only contain glow parts of the piece, solid lists only non-glow parts
  of the piece with boxes.
- Animations: the same formulas as §1.5, applied once per `setRotationAngles`
  (each frame) using `ageInTicks`, after resetting the part to its base pivot
  and rotation (so frames never accumulate). Empty-box hubs animate and carry
  their glow children.
- Glow: same pulse formula and full brightness as §1.6; `FULL_BRIGHT` is the
  1.7.10 lightmap pair 240,240 (equivalent to packed 15728880 / `0xF000F0`).
- Energy is not checked, matching the original model (see §1.6).

### 3.6 Star Wings in 1.7.10

There is no `ElytraModel` or elytra render layer in 1.7.10, so the port adds
`client.gear.StarWingsModel` (two custom boxes, same UV layout, inflate 1,
mirror on the right wing, same pivots/rotations and texture size 64×32) and
`StarWingsRenderer`, registered by `GearClient` on
`MinecraftForge.EVENT_BUS` as a `RenderPlayerEvent.Specials.Post` handler
(this event runs in the same player model space as vanilla cape/helmet
rendering, after `RendererLivingEntity` has applied the yaw/scale/translate
and before the model matrix is popped). For every player:

- Show the wings only if `StellarGear.wingsElytra(chest)` (installed via
  `MODE_WINGS` and elytra mode `MODE_WINGS_ELYTRA`, exactly as original).
- Translate `(0, 0, 0.125F)` (2 model pixels behind the body; same as vanilla
  cape in 1.7.10 and the original layer), render the base
  `star_wings.png` at normal lighting, then `star_wings_glow.png` at full
  bright (`240,240`) with the same geometry; restore GL colour, lightmap,
  bound texture and matrix.
- Pose (mapping of 1.21 `isFallFlying`/`isCrouching` on 1.7.10):
  - **folded** (standing, default) uses the vanilla default angles
    `xRot = 0.2617994`, `zRot = ±0.2617994`, y offset 0;
  - **crouching/sneaking** uses the vanilla crouch pose
    (`xRot=0.6981317`, `zRot=∓0.7853982`, y offset +3, yRot ±0.08726646);
  - **gliding** (airborne, not on ground, not creative/Exo flying) maps to
    the vanilla fall-flying formula from vertical velocity (normalized motion
    vector below 1.21 `Vec3`; horizontal components are used for `f4` exactly
    like `1 - (-v.y/|v|)^1.5`);
  - **flying** (`player.capabilities.isFlying` or an active Exo flight flag)
    uses the spread gliding wing pose (the 1.7.10 port has no
    `isFallFlying()` flag/elytra item; this is the documented mapping of
    flying with Star Wings).
  - Player smoothing (`elytraRotX/Y/Z` lerp 0.1) is kept in per-player state
    (a small map keyed by entity id, cleared on logout/client reset) or, if
    rendered from a player tick, can be stored on the player entity data; no
    allocation per frame.
- Colours: original 1.7.3 `StarWingsClient` itself does not reference
  `GearDesign`; its base and glow textures are the fixed purple/white wing
  textures. The port applies the chestplate's design colour as an RGB tint
  when a design is painted (`GearDesign.color(stack) >= 0`), so the wings
  follow the design colour as requested for the worn set; with no design the
  textures render untinted exactly as original. (Glow pass also uses full
  bright and design tint.)

## 4. Test plan against the original

- `worn-armour-parts.tsv` is the small data file created from the original
  1.7.3 JSONs. Tests read it (test classpath) and compare every tier's parsed
  `ExoArmorModel` parts: names, parent names, slot, glow flag, pivot, rotation
  (converted back to degrees), spin/bob/sway arrays, every box's `u,v,x,y,z,
  w,h,d,growX,growY,growZ`, texture size and pulse.
- Each of the 6 tiers × 4 pieces is checked for exact visible part names (all
  data rows with `slot == piece`), hidden part names (the rest), glow/solid
  lists and empty-box hubs; the static cache returns the same instance for
  repeated calls and different instances for different pieces.
- Texture checks: every tier's base and design PNG exists, has the declared
  dimensions (`128×128`, singularity `128×256`), every box UV rectangle fits
  inside the texture, and `StellarExoItem.getArmorTexture` returns the base /
  `_design` paths for every piece, tier and painted design. Wings textures
  exist at 64×32.
- Pose checks: a fake living entity/player is posed (sneak, held item, bow
  use, riding, child, swing) and the model's copied fields and effective
  root rotations are checked; every visible part's ancestor chain is verified
  to reach a posed root and its computed model-space transform is checked to
  change with the pose. Star Wings checks verify geometry/UV constants from
  1.21.1, folded/crouch/glide/fly poses, visibility by wings bits, and design
  colour use.
