# Super Cool Calculator 1.7.3 — cable gaps at non-full network blocks

This document lists every block of the network that is not a full cube in the 1.7.10 port
or in the 1.7.3 assets, its shape in each facing direction, and whether a cable touching
each of its six sides visibly reaches it. It is the reference for the cable-gap repair
(`CableWires`, `CableWireRenderer`).

Original facts come from the supplied 1.7.3 tree:
`C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator`
and its assets under `.../scc/x/assets/scc`. Source paths below are relative to
`de/scc/calculator/`; asset paths to `x/assets/scc/`. The 1.7.3 code is for a modern
NeoForge tree and has `BlockState`/`VoxelShape`; the 1.7.10 port uses metadata, tile
entities and `RenderBlocks`/`ISimpleBRH`.

Conventions:

- Directions use the ForgeDirection order `down, up, north, south, west, east` (`0..5`).
- Model/shape values are pixels (1/16 block) unless stated.
- **Port before** is the visible geometry of `versions/1.7.10` before this repair. A
  side **touches** when a drawn box reaches the block border there and covers the cable
  arm's 4x4 centre `[6..10]`; a **gap** is when no drawn box does.
- `CableLinks.shape(base, state)` (1.7.3 `network/CableLinks.java`) returns `base` plus
  one `CableLinks.ARMS` box (`[6,6,0]-[10,10,6]` rotated) for every true link property;
  `WallPanel.shape(state)` returns `CableWiring.CORE` (`[6,6,6]-[10,10,10]`) + the plate
  + `WallPanel.neck(facing)` + the same arms. `CableLinks.withLinks`/`update` accepts an
  excluded facing direction for many blocks, so a link property on the plate side is false
  in 1.7.3; the port's `CableWiring` has no such exclusion and computes links live from
  neighbour blocks. The ports' wire helper therefore skips the plate face (`wiresBehind`),
  exactly as the port's connector fix did.

## 1. Table of network blocks

Contact before the repair is shown as six characters in the order
`D U N S W E` (`t` = a drawn box touches the border over the cable centre, `-` = gap).
For blocks that turn with metadata, the table gives the shape as a function of the
facing `F`; `opp(F)` is the opposite side and `turn(up, F)` is the world side the model's
top face turns to for that facing (same turn table as `BlockModelRenderer.turn`).

| Port block (class) | 1.7.3 model / blockstate | 1.7.3 shape | Port shape before (per facing) | Contact D U N S W E before | Repair |
|---|---|---|---|---|---|
| Network Cable (`BlockCable`) | `cable_core` + `cable_arm` multipart; `cable_bus.json` same | `CableWiring.cableShape`: core + arm per link; `COVERED` -> full block | Core `[6,6,6]-[10,10,10]` + arm `[6,6,0]-[10,10,6]` rotated on each linked side | `t` on linked sides, `-` on unlinked sides | Already correct; arms follow live links and covered neighbour reaches its face |
| Storage Connector (`BlockStorageConnector`) | `storage_connector` `[1,1,0]-[15,15,3]` + `part_neck_3` `[6,6,3]-[10,10,6]` when `neck` | `CableLinks.shape(SHAPES[F])`: plate + plug `[5,5,3]-[11,11,11]` + arms; facing link excluded | Plate on `F`; before 553e84df no core/neck/arms | `F`: `t` (plate reaches border z=0); other 5: `-` | Already drawn since 553e84df; now through `CableWires`/`CableWireRenderer` (core + `part_neck_3` + arms except `F`) |
| Wall Terminal (`BlockTerminalPanel(false)`) | `wall_terminal` `[2,2,0.2]-[14,14,2]` + `part_neck_2` `[6,6,2]-[10,10,6]` when `neck` | `WallPanel.shape`: core + plate + neck + arms | Plate on `F`; plate starts 0.2 px from border | `F`: `t` (0.2 px inset); other 5: `-` | Core + `part_neck_2` + arms except `F`; collision/selection gain the same arms/core/neck when linked |
| Wall Crafting Terminal (`BlockTerminalPanel(true)`) | `wall_crafting_terminal` same boxes + `part_neck_2` | `WallPanel.shape` | Same as Wall Terminal | `F`: `t`; other 5: `-` | Same as Wall Terminal |
| Security Terminal (`BlockSecurityTerminal`) | `security_terminal` `[2,2,0.2]-[14,14,2]` + `part_neck_2` when `neck` | `WallPanel.shape` (`CableWiring` all six links) | Plate on `F` | `F`: `t`; other 5: `-` | Core + `part_neck_2` + arms except `F` |
| Storage / Crafting / Calculator Monitor (`BlockMonitor`) | `storage_monitor`/`crafting_monitor`/`calculator_monitor` plate `[0,0,0]-[16,16,3]` + `part_neck_3` `[5,5,3]-[11,11,11]` when `neck` | `CableLinks.shape(BODY[F])`: plate + neck + arms (facing link excluded) | Plate on `F` + neck `[5,5,3]-[11,11,11]` (port draws neck always) | `F`: `t`; other 5: `-` | Core + arms except `F` through helper (existing neck stays; core is inside it); collision/selection include the arms when linked |
| Redstone Emitter (`BlockRedstoneEmitter`) | `redstone_emitter`/`_lit` 13 boxes `[3,3,3]-[13,13,13]` + `cable_port_3` on every true link | `CableLinks.shape(BODY)`: 3..13 body + arms; no facing exclusion | 3..13 open cube; no ports | all 6: `-` (3 px to body) | Core + arms on every linked side |
| Wall Redstone Emitter (`BlockWallRedstoneEmitter`) | `wall_redstone_emitter`/`_lit` `[2,2,0.2]-[14,14,2]` + `part_neck_2` when `neck` | `WallPanel.shape` | Plate on `F` | `F`: `t`; other 5: `-` | Core + `part_neck_2` + arms except `F` |
| Network Antenna (`BlockNetworkAntenna`) | `network_antenna` boxes `[3,0,3]-[13,1.5,13]`, mast `[7.2,1.4,7.2]-[8.8,15,8.8]`, crossbars, top `[7,14.6,7]-[9,16,9]`, core `[6.4,5,6.4]-[9.6,11,9.6]`; `cable_port_6_4` on N/E/S/W | `CableLinks.shape(BODY)`: BODY + arms | Original boxes; no ports | `D`: `t` (base 3..13 at y=0); `U`: `t` (top 7..9 crosses x/z 6..10 at y=16); N/S/W/E: `-` (2-3 px) | Core + arms on linked horizontal sides; vertical sides already touch |
| Wireless Receiver (`BlockWirelessReceiver`) | `wireless_receiver`/`_active` base `[5,0,5]-[11,11,11]` + mast `[2,4,7]-[14,16,9]`; `cable_port_5` on N/E/S/W/UP | `CableLinks.shape(BODY)`: BODY + arms | Base + mast; no ports | `D`: `t` (base at y=0); `U`: `t` (mast 7..9 z crosses 6..10 at y=16); N/S/W/E: `-` | Core + arms on linked horizontal sides; vertical sides already touch |
| Wireless Transmitter (`BlockWirelessTransmitter`) | `wireless_transmitter`/`_active` same boxes as receiver; `cable_port_5` on N/E/S/W/UP | `CableLinks.shape(BODY)` | Base + mast; no ports | `D`: `t`; `U`: `t`; N/S/W/E: `-` | Same as receiver |
| Item Collector (`BlockItemCollector`) | `item_collector` 13 boxes 3..13 + `cable_port_3` on all true links | `CableLinks.shape(BODY)` | 3..13 open cube; no ports | all 6: `-` | Core + arms on every linked side |
| Toggle Bus (`BlockToggleBus`) | `toggle_bus`/`_open` 13 boxes 3..13 + `cable_port_3` on all true links | `CableLinks.shape(BODY)` | 3..13 body + original `cable_port_3` stem `[6,6,0]-[10,10,2]` and collar `[5,5,2]-[11,11,3]` on every linked side | linked sides: `t` (port touches border and body at 3); unlinked sides: `-` | Already complete; kept using its original `cable_port_3` ports (not doubled by the helper) |
| Constructor / Destructor (`BlockPartMachine`) | `constructor`/`destructor` 8 boxes: body `[0,0,2]-[16,14,16]`, front frame `z=0..2`, top frame `y=14..16`; front and top centre recessed 2 px; variants model only | `BODY = Shapes.block()` (no arms) | Port renders a standard full cube texture with `getIcon`; no recess model | all 6: `t` | No gap in port; left untouched |
| Interface / Requester (`BlockInterface`, `BlockRequester`) | `interface`/`requester` same 13-box terminal frame as `terminal.json`; variants model only | default full block shape | Standard full cube with per-face icons | all 6: `t` | No gap in port; left untouched |
| Vaults (`BlockVaultStorage`: item/fluid/energy/chemical/creative, all tiers) | `item_storage*`, `fluid_storage*`, `energy_storage*`, `chemical_storage*`, `creative_storage`: top slab `y=13..16`, bottom `y=0..1`, corner posts, centre cube `[3,1,3]-[13,13,13]`; variants by `fill`/tier, no ports | default full block shape (`SccStorageBlock` has no custom shape) | Port uses standard full cube textures (`renderAsNormalBlock`/`isOpaqueCube` true) | all 6: `t` | No gap in port; left untouched (1.7.3 open model noted) |
| Stellar Distributor (`BlockStellarDistributor`) | `stellar_distributor*` 7 frame boxes (top `y=13..16`, bottom `y=0..3`, corner posts, centre cube 3..13) + cap `[5.5,16,5.5]-[10.5,17,10.5]` + spike `[7,17,7]-[9,21,9]`; variants active/tier, no ports | default full block shape; selection extends to `y=21/16` | Frame + cap/spike | `D`: `t`; `U`: `t`; N/S/W/E: `-` (3 px to centre cube) | Core + arms on linked horizontal sides; top/bottom already touch |
| Gravity Lift (`BlockGravityLift`) | `gravity_lift` single box `[0,0,0]-[16,16,16]`, bright top; variant model only | default full block shape; collision full except pass-through | Full cube (renderer draws full cube with bright top) | all 6: `t` | No gap; left untouched |
| Energizing Socket (`BlockEnergizingSocket`) | `energizing_socket` 9 boxes: base `y=0..4`, four corner pillars `y=4..12`, rim `y=12..16` ring leaving hole `x/z=4..12`; variant model only | `Shapes.block()` (collision/selection full cube) | Base + pillars + rim; no core | `D`: `t` (base at y=0); `U`: `-` (hole 4..12); N/S/W/E: `-` (center empty above y=4) | Core + neck down to base + arms on linked gap sides; collision untouched (original full block) |
| Storage Terminal / Crafting Terminal (`BlockStorageTerminal`, `BlockCraftingTerminal`) | `terminal`/`crafting_terminal` 13 boxes `[0,0,2]-[16,14,14]` + front/back frame (z=0..2 and z=14..16) + top frame (y=14..16) with centre holes; variants by facing (no `neck`/ports) | default full block shape | Same 13 boxes rotated by facing | `F` (front), `opp(F)` (back), `turn(up,F)` (top): `-` (2 px recess); sides and down: `t` | Core + arms on the recessed linked sides; collision untouched (original full cube) |
| Transfer Calculator (`BlockTransferCalculator`) | `transfer_calculator*` 13-box frame (same boxes as terminal), active variants; variants by facing (no ports) | default full block shape | Same 13 boxes rotated by facing | `F` (front), `opp(F)` (back), `turn(up,F)` (top): `-`; other three: `t` | Core + arms on those linked recessed sides; collision untouched (full cube) |
| Wall Transfer Calculator (`BlockWallTransferCalculator`) | `wall_transfer_calculator*` plate `[2,2,0.2]-[14,14,2]` + `part_neck_2` when `neck` | `WallPanel.shape` | Plate on `F` | `F`: `t`; other 5: `-` | Core + `part_neck_2` + arms except `F`; collision/selection updated when linked |
| Processing Calculator (`BlockProcessingCalculator`) | `processing_calculator*` full block model; variants no ports | default full block shape | Standard full cube (`isOpaqueCube`/`renderAsNormalBlock` true) | all 6: `t` | No gap; left untouched |
| Wall Processing Calculator (`BlockWallProcessingCalculator`) | `wall_processing_calculator*` plate `[2,2,0.2]-[14,14,2]` + `part_neck_2` when `neck` | `WallPanel.shape` | Plate on `F` rendered with `RenderBlocks` bounds; no wires | `F`: `t`; other 5: `-` | Dedicated wall renderer draws the plate + core + `part_neck_2` + arms except `F`; collision/selection updated when linked; item form kept via the old bounds renderer |
| Breaking Calculator (`BlockBreakingCalculator`) | `breaking_calculator*` 13-box frame, active variants; variants by horizontal facing (no ports) | default full block shape | Same 13 boxes rotated by facing | `F`, `opp(F)`, `turn(up,F)`: `-`; other three: `t` | Core + arms on the recessed linked sides; collision untouched |
| Logic Calculator (`BlockLogicCalculator`) | `logic_calculator` 13-box frame, variants by horizontal facing (no ports) | default full block shape | Same 13 boxes rotated by facing | `F`, `opp(F)`, `turn(up,F)`: `-`; other three: `t` | Core + arms on the recessed linked sides; collision untouched |
| Calculator Controller (`BlockCalculatorController`) | `calculator_controller*` 7-box frame (top/bottom slabs, corner posts, centre cube); active variants, no ports | default full block shape | Standard full cube with controller icons | all 6: `t` | No gap in port; left untouched |
| Calculation Crafter / Great Crafter (`BlockCalculationCrafter`, `BlockGreatCrafter`) | `calculation_crafter*`: 7 boxes (top `y=13..16`, bottom `y=0..3`, corner posts, centre cube 3..13); `big_/huge_calculation_crafter*` unformed/formed models (base, body, posts, cap); variants active/tier, no ports | default full block shape | Same models; open frame | Calculation: N/S/W/E `-` (3 px), D/U `t`; Great unformed: N/S/W/E `-`, D/U `t`; Great formed: N/S/W/E and U `-`, D `t` | Core + arms on the linked gap sides; collision untouched |
| Crafter Lattice / Spire (`BlockCrafterLattice`, `BlockCrafterSpire`) | `crafter_lattice` (base+inner+top; formed base `y=0..6`), `crafter_spire` (`x/z=4..12`, formed extends below); no ports | default full block shape; network node only formed in port | Same models; only formed is a network node | Lattice formed: D `t`, U and N/S/W/E `-` (above y=6); Spire: D/U `t` (centre covered), N/S/W/E `-` (4 px) | For formed parts: core + arms on the linked gap sides; collision untouched |
| Sky Harvester (`BlockSkyHarvester`) | `sky_harvester` 12 boxes (base `y=0..4`, cross fins, body `[2,4,2]-[14,11,14]`, top `[3,13,3]-[13,16,13]`); `big_sky_harvester`/`huge_sky_harvester` variants; blockstate `hidden` when formed, TESR draws structure | `SHAPE` / `FORMED_SHAPE` boxes (base + body + top; no arms) | Unformed: respective JSON model; formed: TESR structure | Unformed: D `t` (full base), U `t` (top cap covers 6..10 at y=16), N/S/W/E `-` (2 px to body); formed: D `t`, U `t` (body 2..14 to y=16), N/S/W/E `-` (2 px) | Core + arms on linked horizontal sides in `SkyBlockRenderer` |
| Star Quarry (`BlockStarQuarry`) | `star_quarry*` full block model (orientable front/side/top/bottom); variants by facing/active, no ports | default full block shape | Standard full cube with tier icons + TESR star/frame | all 6: `t` | No gap in port; left untouched |

Notes:

- Port `NetworkBlocks.isNetworkBlock` includes all blocks above except the non-network
  marble parts; `CableWiring.connects` therefore links cables to every of their six sides
  (and the render helper uses the same live `armMaskForRender`, so an unlinked side never
  gets a wire).
- In 1.7.3, the models of the flat plate blocks (`wall_terminal`, `wall_crafting_terminal`,
  `security_terminal`, `wall_redstone_emitter`, `wall_transfer_calculator`,
  `wall_processing_calculator`, monitors and the connector) only draw the plate and
  optional `part_neck_2`/`part_neck_3`; the arms exist only in their `VoxelShape`
  (`WallPanel.shape`/`CableLinks.shape`). The port's connector repair drew those missing
  arms, and this repair generalizes it through one helper for every block in the table.
- The 1.7.3 blockstate of the open 3..13 machines (`redstone_emitter`, `item_collector`,
  `toggle_bus`) additionally draws `cable_port_3` on every true link, `network_antenna`
  draws `cable_port_6_4` on N/E/S/W and the wireless parts draw `cable_port_5` on
  N/E/S/W/UP. Only Toggle Bus in the port already drew its port stem/collar; the other
  ports were missing and are replaced here by the shared cable arm so all blocks look
  consistent.

## 2. The shared wire geometry and drawing

`block/CableWires.java` is the single geometry source. For a block, metadata and world
position it computes:

- the block's own drawn `bodyBoxes` (and the existing Toggle Bus ports when linked),
- the live network link mask (`CableWiring.armMaskForRender`),
- which sides the body already touches over the cable centre (computed from the body
  boxes, with a 0.25 px tolerance for the 0.2 px wall-model inset),
- a `WirePlan` with the linked sides that need an arm, the plate facing and neck depth
  (connector 3 px, wall panels/security/wall emitter/wall calculators 2 px, monitor
  none because its neck is already drawn, socket 4 px to its base),
- the world-oriented drawn boxes: cable core `[6,6,6]-[10,10,10]`, the neck box, and one
  `[6,6,0]-[10,10,6]` arm per arm side, rotated to the side.

The plate face is excluded (`CableWiring.wiresBehind`) so no arm is drawn through a
plate; the plate itself reaches that border (0.2 px inset in the JSON model). If a linked
side already has body geometry touching the border over the cable centre (antenna base or
top, socket base, distributor/top slab, frame side, etc.) no arm is drawn there, avoiding
coplanar faces and z-fighting; the existing body box satisfies the contact.

`client/CableWireRenderer.java` is the one drawing helper called by every world renderer
for the missing wires: `TerminalPanelRenderer` (wall terminal, wall crafting terminal,
Security Terminal), `MonitorBlockRenderer`, `PartsBlockRenderer`
(Redstone Emitter, Item Collector, wall Redstone Emitter; Toggle Bus keeps its original
ports), `WirelessBlockRenderer` (antenna, receiver, transmitter),
`TransferCalculatorRenderer` (full frame and wall plate), `TerminalBlockRenderer`,
`LogicCalculatorRenderer`, `BreakingCalculatorRenderer`, `CrafterRenderer` (calculation
crafters, lattice, spire), `DistributorRenderer`, `SocketBlockRenderer`,
`SkyBlockRenderer` (harvester) and `processing/client/WallProcessingRenderer` (new
renderer for the wall Processing Calculator, also registered in `ClientProxy`). It draws
the plan with the cable icon and the original `cable_core`/`cable_arm`/`part_neck_2`/
`part_neck_3` UVs, uses `BlockIcons.cable`, tessellator brightness passed from the owning
renderer (`block.getMixedBrightnessForBlock` or the renderer's already-set brightness),
and the normal shading table. The standalone connector already draws the same geometry
from commit 553e84df and keeps that renderer (left untouched here); its geometry is
still in `CableWires` for collision/selection and the gap tests. Inventory rendering is
never changed: all wire calls are in the world render path only; the wall processing
renderer's inventory path reproduces the old `RenderBlocks` plate/turn/face-icon item
form.

## 3. Covered cables

A `BlockCableCovered` extends `BlockCable`, so `NetworkBlocks.isNetworkBlock` and
`CableWiring.connects` treat it as a network node in the same way as a plain cable. The
plain cable beside a covered cable therefore has the arm on that side (`armMaskForRender`
bit set) and the arm box reaches the border of its own block, which is the face of the
covered full-cube facade. The new `CableWires` helper sees the covered cable as a linked
neighbour in the same mask, so a plate block beside a covered cable also draws its arm
to the facade face.

## 4. Tests

- `block/CableGapsTest`: `everyLinkedSideHasADrawnBoxTouchingTheBorderAndJoinedToTheBody`
  covers all cases in section 1 and all six directions, including crossed framed
  orientations, formed/unformed crafters and all sky harvester sizes;
  `noLinkedNeighbourDrawsNoWire` checks no wires without a real link;
  `wireArmsTouchTheBorderOnlyOnTheirLinkedSide` checks the arm geometry itself;
  `coveredCableNeighbourIsLinkedAndReachesItsFace` checks the covered-cable link and a
  wall panel arm reaching the covered face;
  `collisionAndSelectionIncludeTheOriginalArmsWhenLinked` checks every block whose 1.7.3
  shape had arms; `fullCubeBlocksStillTouchEverySideWithoutWires` and
  `fullCubeSelectionAndCollisionStayAFullBlock` check untouched full cubes.
- `block/CableWireRenderTest`: `everyWireRendererDrawsThePlannedWires` calls each world
  renderer on the whole case list and requires extra vertices when a gap side is linked;
  `plainCableDrawsArmToTheFaceOfACoveredNeighbour` reads the tessellator buffer and
  checks the plain cable vertex at the covered block's face (`x = 1`).
