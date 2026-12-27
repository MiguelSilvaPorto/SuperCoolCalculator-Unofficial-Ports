# Stellar Distributor

Study of Super Cool Calculator 1.7.3 (MIT, XxRonaldxX) for the 1.7.10 port, plus the
GregTech 5.09.54.279 (GTNH 2.9.3) findings and the port's own decisions. Nothing from
newer versions of SCC was used; file names below refer to the 1.7.3 source tree
(`de/scc/calculator/...`) and resource tree (`x/assets/scc/...`, `x/data/scc/...`).

## 1. Block, tiers and registration

- One block family, six tiers: `stellar_distributor` (Basic), `stellar_distributor_red_dwarf`,
  `_yellow_star`, `_blue_giant`, `_neutron_star`, `_singularity`.
- `StellarDistributorBlock` extends `Block`; it has one boolean property `active`
  (`NetworkBlockEntity.ACTIVE`). The active state is set while the distributor works
  (delivery, charging, Source or an active source module) and drives the active textures and
  the light level.
- Block properties: `deviceProps().noOcclusion()`, strength 2.0 (hardness) and 6.0
  (explosion resistance in 1.20 terms), metal sound, light level 7 while active and 3 while
  idle (3 in 1.7.10 is not representable as a block light level; the port keeps the same
  `getLightValue`: 7 active, 3 idle).
- Right-click opens the window (`scc.gui.distributor.title`). Breaking the block drops the
  four module stacks (see section 8) as well as the block itself.
- Model (`x/assets/scc/models/block/stellar_distributor*.json`): a frame of a top plate
  (y 13..16), a bottom plate (y 0..3), four corner posts (x/z 0..3 and 13..16, y 3..13), an
  emissive core (3..13 cubed) and a core cap + spike on top (y 16..21). Textures per tier:
  `stellar_distributor_<tier>` (sides), `_active`, `_top`, `_top_active`, `_bottom`,
  `_core`, `_core_active` (the last two with `.mcmeta` animations). The six tiers are
  identical in shape; only colours and textures differ.

## 2. Range

- Slot 0 holds one range upgrade stack:
  - empty: 16 blocks;
  - Range Upgrade, stack of 1..8: 32 blocks per upgrade (up to 256), slot limit 8;
  - Infinite Range Upgrade: the whole current dimension (`range() == -1`);
  - Dimensional Upgrade: every dimension (`range() == -2`).
- Range is a cube around the distributor: `|dx|, |dy|, |dz| <= range`. Only loaded chunks
  count; the distributor never loads a chunk. A linked block whose dimension or chunk is
  unloaded is listed as "not loaded" (status 5), and a linked block out of range as
  "out of range" (status 6).
- `NetworkUpgradeItem.distributorRange` in the port: 0 -> 16, n -> `min(8, n) * 32`.

## 3. Rates, limits and loss

Server settings (`SccServerConfig`, defaults in the 1.7.3 data):

| Tier | `distRate` (FE/t) | `distTargets` |
|---|---:|---:|
| Basic | 2,000 | 16 |
| Red Dwarf | 8,000 | 32 |
| Yellow Star | 32,000 | 64 |
| Blue Giant | 128,000 | 128 |
| Neutron Star | 512,000 | 256 |
| Singularity | 0 = unlimited | 1,024 |

- The rate is the *throughput* shared by FE delivery and charging (charging players) per
  second; the tile works in 10-tick runs (`EVERY = 10`): budget = `rate * 10`, deliveries are
  reported divided by 10 as FE/t.
- Target limit: `maxTargets()` is 1..1024 per tier; the nearest blocks win when more are in
  range and the rest are listed as "over limit" (status 3).
- Base cost and target cost: `distBaseCost = 400`, `distTargetCost = 10` in hundredths of
  FE/t, i.e. 4 FE/t base + 0.1 FE/t per supplied block/source, multiplied by the controller
  `powerFactor / 100` (`SccPower.rawCost` returns `distributor.powerCost()`); this is billed
  by the controller on top of the energy handed out.
- Transfer loss (`lossTo`): same dimension uses the Euclidean distance:
  - 0 % up to `distLossFree = 16` blocks;
  - 1 % per `distLossStep = 16` blocks beyond that, rounded up (`ceil`), capped at
    `distLossMax = 10 %`;
  - beyond 256 blocks (Infinite Range) `distInfiniteLoss = 15 %`;
  - another dimension (Dimensional) `distDimensionalLoss = 25 %`.
- Loss arithmetic (`ItemCharging`): `afterLoss(amount, loss) = amount * (100 - loss) / 100`
  (rounded down), `withLoss(amount, loss) = ceil(amount * 100 / (100 - loss))`. The network
  pays `withLoss(received)` and the target receives `afterLoss(offered)` so energy is never
  created.

## 4. Area mode and linked mode

- **Area mode** (default, `linked == false`): scans loaded chunks in range for blocks that
  take FE. The scan is done every 100 ticks (5 s) and cached; `dirty` forces an immediate
  rescan after settings/upgrades change. Blocks encountered:
  - `scc` blocks are ignored ("SCC block", status 8) — they already belong to the network;
  - blocks tagged `scc:distributor_never` are never supplied (e.g. Powah reactors);
  - blocks tagged `scc:distributor_ignored` (other-network entry points: Flux Plug, Flux
    Accessor, Quantum Entangloporter; pack makers can add more) are listed as "other
    network" (status 9);
  - blocks that can give power out are "batteries" (status 2) and skipped unless Include
    batteries is switched on;
  - the nearest `maxTargets` remaining blocks are targets, others are "over limit" (3).
- Exclusion: in Area mode the x at the right of a row toggles the block in `excluded`
  (persisted, max 1024, status 10 "excluded", with a + button to include it again). Clear
  exclusions removes all. A Network Tool bound to the distributor toggles the same set in the
  world.
- **Linked mode** (`linked == true`): only the positions in `links` (persisted, max 1024) are
  supplied. Each linked entry is checked: missing dimension or unloaded chunk -> status 5
  "not loaded"; out of range -> status 6 "out of range"; SCC block -> status 8; no FE on any
  side -> status 4 "no FE"; consumed -> status 9; battery -> status 2 unless Include
  batteries; over limit -> status 3; otherwise supplied. Every row has a small x that removes
  the link, also when the block is gone or unloaded.
- Clear links clears `links` in Linked mode and `excluded` in Area mode.

## 5. Batteries, buffers and exclusions (original)

`DistributorScan.check` probes the energy capability on all six sides plus null:
- a side that can receive is remembered; a side that both receives and extracts counts as
  `sameSidesBothWays`; a block whose buffers only extract is a battery candidate;
- `namedStorage` matches the block or block-entity id against words: battery, batteries,
  batterybox, battery_buffer, cell(s), powercell, energycell, capacitor(s), accumulator(s),
  energy cube, induction, flux storage, energy storage, power storage, energy core, energy
  pylon, power bank, energy bank; `MTEBasicBatteryBuffer` and `MTELapotronicSuperCapacitor`
  are named storage in the port list;
- known machine storages (Titanium `EnergyStorageComponent`, Just Dire Things
  `MachineEnergyStorage`, FTB Stuff & Things `EmittingEnergy`; port also treats
  Industrial Foregoing, Garden Cloche and any tile with items/fluids as machines) are
  consumers, never batteries;
- a block with a battery/source capability on one side and receive on another is a battery;
- tags `scc:distributor_battery` / `scc:distributor_consumer` / `scc:distributor_never` /
  `scc:distributor_ignored` override the heuristic. 1.7.10 has no block tags, so the port
  replaces tags with a config list and a window button (section 9).
- `DistributorScan` caches per chunk for 100 ticks (`QUIET = 600`, `KNOWN = 300`, memo by
  block entity identity), shares chunk results in a per-dimension map, clears on chunk unload
  and level unload; scanning never loads chunks (`getChunkNow`). Results are sorted by
  dimension (current first) and squared distance.

## 6. Links with the Network Tool and beams

- Shift-right-click a distributor with the Network Tool: the tool is bound to it (NBT
  `SccDistributor` with dimension and position). Message `scc.msg.distributor.bound` in
  Linked mode, `scc.msg.distributor.bound.area` in Area mode.
- Shift-right-click another block with the bound tool: toggles link (Linked mode) or
  exclusion (Area mode), unless the block is an SCC block (ignored) or the distributor is
  gone/not loaded. Messages: `scc.msg.distributor.linked/unlinked/excluded/included/range/full/own/never/gone`.
- Shift-right-click the air undoes the binding (`scc.msg.distributor.unbound`).
- Tooltip on the bound tool: `scc.tip.network_tool.bound` with coordinates.
- Beams (`DistributorOverlay`): while the distributor window is open, or the window was
  "pinned" with Show links, or the player holds a Network Tool bound to a distributor in the
  same dimension, thin ribbons are drawn from the distributor to every entry with status 0
  (supplied, gold `0xFFD0AE`), 1 (full, dim gold) or 7 (Source, violet). Same-dimension
  entries only; at most 200. Beams animate along their length. The "Show range" button draws
  the range cube (only for finite range > 0) in the world (original reused the Item Collector
  overlay: cyan box for collectors, orange `1.0,0.78,0.18` breathing box for the
  distributor).

## 7. Window

- 176 x 222 px, title `scc.gui.distributor.title`, tier-coloured star frame and tier badge.
- Top: four module slots at x = 8, 32, 50, 68, y = 20 (Range, FE, Source, Charging). Empty
  slots show a ghost icon of the module. Below the range slot: `scc.gui.distributor.slot.0`
  and the range text (blocks / whole dimension / all dimensions).
- Right of the slots: a 81 x 44 stage (`STAGE_X=88, STAGE_Y=18`) drawn with the star
  background: distributor core in the middle-left, pulsing beams to up to 5 entries with
  their block icons and status rings, `+N` if more, hover tooltip with range and tier line
  (`scc.tip.distributor.tier`: rate and target limit).
- Status line (y 66): state dot + text: idle, working (`Delivers %s FE/t (draws %s)`),
  offline, reserve, no power, no module, no targets.
- Counts line (y 80): `%s powered, %s Ars, %s players`, or the tier limit text when a row
  has status 3.
- List (y 92, height 44, 4 rows of 11 px, scroll wheel, scrollbar): icon + block name +
  status word at the right; hover row highlights; a small x unlinks (Linked mode) or
  toggles exclusion (Area mode, + when excluded). Tooltip: block name, position (and
  dimension when different), status explanation, transfer loss % if > 0, list reason.
- Left rail buttons (16x16, step 18): mode (Area/Linked), Include batteries, Keep reserve
  (cycles off, 10, 25, 50, 75 %), Refill tanks (with Charging module), gap, Show range,
  Show links, Clear links/exclusions. Tooltips are the corresponding
  `scc.gui.distributor.*.tip` strings.
- Player inventory at y 140 (3x9) and y 198 (1x9); slot quick-move moves modules into
  matching module slots on shift-click.

## 8. Modules

| Slot | Item | Stack | Effect |
|---|---|---|---|
| 0 | Range Upgrade / Infinite Range Upgrade / Dimensional Upgrade | 8 / 1 / 1 | Range (section 2). |
| 1 | FE Module (`fe_module`, stack 16) | 16 | Wireless FE delivery to machines in range / linked blocks. |
| 2 | Source Module (`source_module`, stack 16) | 16 | Ars Nouveau blocks in range draw the network's Source; in 1.7.10 GTNH Ars Nouveau does not exist. |
| 3 | Charging Module (`charging_module`, stack 16) | 16 | Charges permitted players' gear (and, with Refill tanks, their carried tanks). |

- FE Module: pushes FE from the network into every target. Rate/loss/limits as in section 3.
  Blocks that give power out are batteries and skipped unless Include batteries.
- Source Module: scans for Ars Nouveau Source providers in range; not applicable in 1.7.10
  GTNH (no Ars Nouveau); the port keeps the item and slot, with the original's
  `Requires Ars Nouveau` warning tooltip and no recipe (the original recipe was also
  conditional on `ars_nouveau` loaded).
- Charging Module: in the original it charges gear of every player in range allowed to take
  from the network (security rights), inventory and Curios, at most 6 items per pass, plus
  optional tank refill. The port maps gear to Stellar Gear (`GearEnergy`,
  `GearWirelessCharging`), at most 6 items per pass every 5 ticks; tank refill is not
  included in the 1.7.10 fluid system (button omitted / not shown when Charging module is
  not available); Source is not implemented because the mod does not exist in GTNH.

## 9. Port additions for 1.7.10 / GTNH

- **No block tags.** Classification can be overridden per block or per mod with a rule:
  `always machine` / `always battery` / `never`:
  - config file `config/scc_distributor.cfg`, category `classify`, entries like
    `mod:gregtech=always battery` and `block:gregtech:gt.blockmachines=always machine`;
    block rules win over mod rules, both win over the heuristic;
  - a button in the window opens a small editor/cycles the selected row's block or mod rule
    (shift-click for mod rule), and chat messages confirm the change.
- **GregTech.** See section 11. Each GT target receives exactly its voltage and up to its
  amperage from `IBasicEnergyContainer`/`IEnergyConnected.injectEnergyUnits(side, voltage,
  amperage)`, which returns the number of amperes taken; the network pays only for amperes
  actually taken, rounded up at the pack's EU-to-RF rate. GT battery buffers, transformers,
  cables and dynamo hatches are classified as batteries/generators (never fed by default);
  wireless hatches are left alone.
- **SCC network receives GT power.** GT cables connect to CoFH `IEnergyReceiver` blocks when
  `mOutputRF=true` (the GTNH pack has `outputRF=true`); GT delivers
  `EU * mEUtoRF / 100` RF/FE through `NodeEnergyReceiver`. The Controller, Energy Storage and
  Star Quarry already implement `IEnergyReceiver`; tests verify connectivity for every GT
  cable voltage, conversion without loss, no explosion with the pack's
  `RFExplosions=false`, and filling the largest (Singularity, unlimited) Energy Storage with
  `long` arithmetic without int overflow.
- **Known bugs of the original fixed in the port:**
  - the kind of a block never depends on its fill level; a machine with its own buffer is a
    consumer (never a battery) even when it can also extract;
  - a linked block is always a consumer whatever it exposes, and a block that is a source of
    the network is not also fed in the same tick (no loop); a source battery only ever
    loses power;
  - a linked machine is topped up every tick it can accept power, not only after it ran
    empty; full targets are skipped briefly and asked again within a few ticks;
  - every linked row has the x, also for blocks that are gone;
  - a machine with a buffer that also outputs power is not misclassified when Include
    batteries is on.

## 10. Recipes and texts

Crafting table (`x/data/scc/recipe`):

- `stellar_distributor`: ` A / RSR / IGI` -> 1. A = Network Antenna, R = redstone block,
  S = Energy Storage (Basic), I = iron ingot, G = gold ingot.
- `fe_module`: `IGI / RBR / IGI` -> 1 (I iron, G gold, R redstone, B redstone block).
- `charging_module`: `IGI / LBL / IGI` -> 1 (L = lightning rod; 1.7.10 has no lightning rod,
  port substitutes `ingotCopper` with gold ingot fallback as elsewhere in the port).
- `source_module`: `IGI / SBS / IGI` (S = Ars Nouveau source gem/block), only when Ars
  Nouveau is loaded; not craftable in 1.7.10 GTNH.

Star Forge (`x/data/scc/recipe/forging/stellar_distributor*.json`): each tier upgrades the
previous one with 2 tier matter (4 dark matter for Singularity): red dwarf ember, sun core,
blue plasma, neutronium, dark matter; energy 20,000 / 80,000 / 320,000 / 1,280,000 /
5,120,000 FE; events normal, normal, normal, supernova, collapse.

Texts (both `en_US` and `pt_BR`, lifted from `x/assets/scc/lang/en_us.json` and
`pt_br.json`): block and item names, `scc.tip.*`, `scc.gui.distributor.*`,
`scc.msg.distributor.*`, `scc.tip.network_tool.bound`, `scc.guide.energy.dist` and
`scc.guide.distributor.*`. The full list is in `src/main/resources/assets/scc_distributor/lang/`.
`scc.gui.distributor.st.<0..10>` and `scc.gui.distributor.state.<idle|working|offline|reserve|nopower|nomodule|notargets>`
are complete in both languages.

## 11. GregTech 5.09.54.279 findings (read with `javap` from the pack jar)

- `gregtech.api.interfaces.tileentity.IBasicEnergyContainer implements IEnergyConnected`:
  `getStoredEU()`, `getEUCapacity()`, `getInputVoltage()`, `getInputAmperage()`,
  `getOutputVoltage()`, `getOutputAmperage()`, `injectEnergyUnits(side, voltage, amperage)`.
- `BaseMetaTileEntity` implements `IEnergyConnected`; `injectEnergyUnits(side, v, a)`:
  - returns 0 if not electric / no input on that side / stored >= capacity / a <= 0 / v <= 0;
  - **explodes** (and returns 0) when `v > getInputVoltage()` (`maxEUInput`);
  - clamps amperes to `maxAmperesIn() - mAcceptedAmperes` and to
    `1 + (capacity - stored) / v`, multiplies `v * amps`, adds it to storage, returns the
    number of amperes taken;
  - `mAcceptedAmperes` resets each GT tick, which is why one call per tick with the full
    available amperage is the right behavior.
- `getInputVoltage()` returns `mMetaTileEntity.maxEUInput()` (0 when not electric/no input),
  `getInputAmperage()` returns `mMetaTileEntity.maxAmperesIn()`. Typical values: single
  machines 1 A at tier voltage (ULV 8, LV 32, MV 128, HV 512, EV 2048, IV 8192, LuV 32768,
  ZPM 131072, UV 524288, UHV 2097152, UEV 8388608, UIV 33554432, UMV 134217728,
  UXV 536870912, MAX 2147483648); energy hatches 2 A (`MTEHatchEnergy.maxAmperesIn = 2`);
  multi-amp hatches (`MTEHatchEnergyMulti.maxAmperesIn = Amperes + Amperes/4`,
  `maxWorkingAmperesIn = Amperes`) and laser/tunnel hatches
  (`MTEHatchEnergyTunnel` extends the multi hatch, `isEnetInput() == false`,
  `ConnectionType.LASER`); `MTEHatchEnergyTunnel` can be filled through
  `injectEnergyUnits(UNKNOWN, ...)` because the base checks only `inputEnergyFrom(UNKNOWN)`
  (always true) and `maxEUInput`/`maxAmperesIn`.
- Dynamo hatches (`MTEHatchDynamo`, `MTEHatchDynamoMulti`, `MTEHatchDynamoTunnel`,
  `MTEHatchDynamoBuffer`, `MTEHatchWirelessDynamoMulti`) output power and must be treated as
  generators/batteries, never fed by default. Wireless hatches (`MTEWirelessEnergy`,
  `MTEHatchWirelessDynamoMulti`) are left alone (ignored/never).
- Battery buffers (`MTEBasicBatteryBuffer`), transformers (`MTETransformer`), cables
  (`MTECable`) count as batteries: `MTEBasicBatteryBuffer` is both `isEnetInput` and
  `isEnetOutput`, `MTETransformer` transforms between voltages and outputs, `MTECable` is a
  pipe; none should be fed by default.
- EU/RF conversion is configured in `GregTechAPI.mEUtoRF` (RF gained per 100 EU, set from
  `gregtech.common.config.OPStuff.howMuchRFWith100EUInInput`, default 360; GTNH 2.9.3
  `GregTech/OverpoweredStuff.cfg` has 360 -> **1 EU = 3.6 FE**) and `mRFtoEU`
  (`howMuchEUWith100RFInInput`, default 20/100 in GT, pack has 100). `MTETransformer` and
  `NodeEnergyReceiver` use `mEUtoRF / 100`. Rate conversion in the port reads
  `GregTechAPI.mEUtoRF` reflectively; without GT it defaults to 360, and when GT is absent
  no GT class is loaded.
- GT cable receiving: `MTECable.canConnect` accepts `cofh.api.energy.IEnergyReceiver` when
  `GregTechAPI.mOutputRF` is true and `receiver.canConnectEnergy(side)`; the power graph
  wraps it in `NodeEnergyReceiver`, which computes `rfPerAmp = EU * mEUtoRF / 100`
  (`GTUtility.safeInt`), keeps a remainder, calls `receiveEnergy(side, amount, true/false)`
  and explodes only when `mRFExplosions && sMachineExplosions` and the receiver is full and
  `getMaxEnergyStored(side) < rfPerAmp * 600`. The pack sets `RFExplosions=false`.

### Classifier check against the pack's real energy blocks

GTNH 2.9.3 pack jars checked (read-only, `unzip -l` and `javap`):

| Mod | Real classes / names | Kind |
|---|---|---|
| GregTech | `MTEBasicMachine*`, `MTEBasicMachineWithRecipe`, `MTEMultiBlockBase` controllers, `MTEHatchEnergy`, `MTEHatchEnergyMulti`, `MTEHatchEnergyTunnel` | machine |
| GregTech | `MTEBasicBatteryBuffer`, `MTELapotronicSuperCapacitor`, `MTETransformer*`, `MTECable`/`GTPPMTECable`, `MTEHatchDynamo*`, `MTEHatchDynamoBuffer`, `MTEHatchDynamoTunnel`, `MTEEnergyBuffer`-style storages | battery (never fed by default) |
| GregTech | `MTEWirelessEnergy`, `MTEHatchWirelessDynamoMulti` | never/ignored (left alone) |
| EnderIO | `TileCapBank` (`crazypants/enderio/machine/capbank/TileCapBank`), `TileCapBank` subclasses, `TilePowerMonitor` | battery |
| EnderIO | `TileCombustionGenerator`, `TileEntityStirlingGenerator`, `TileZombieGenerator`, `TilePhotovoltaicPanel` and other `AbstractGeneratorEntity` | battery/generator |
| EnderIO | `TileAlloySmelter`, `TileSagMill`, `TileCrusher`, `TileFurnace`, `AbstractMachineEntity`, `AbstractPoweredMachineEntity`, `AbstractPoweredTaskEntity` | machine |
| IC2 | `TileEntityElectricBatBox`, `TileEntityElectricCESU`, `TileEntityElectricMFE`, `TileEntityElectricMFSU`, `TileEntityChargepad*`, `TileEntityInduction` | battery |
| IC2 | `TileEntityGenerator`, `TileEntityGeoGenerator`, `TileEntitySolarGenerator`, `TileEntityWindGenerator`, `TileEntityWaterGenerator`, `TileEntityStirlingGenerator`, `TileEntitySemifluidGenerator`, `TileEntityRTGenerator`, `TileEntityKineticGenerator`, `TileEntity*HeatGenerator`, `TileEntityElectricKineticGenerator`, `TileEntityNuclearReactorElectric` | battery/generator |
| IC2 | `TileEntityElectricMachine`, `TileEntityStandardMachine`, `TileEntityMacerator`, `TileEntityCompressor`, `TileEntityExtractor`, `TileEntityElectricFurnace`, `TileEntityMetalFormer`, `TileEntityBlastFurnace`, `TileEntityCanner`, `TileEntityCentrifuge`, `TileEntityElectrolyzer`, `TileEntityMiner`, `TileEntityPump`, `TileEntityTeleporter`, `TileEntityMatter`, `TileEntityReplicator` | machine |
| Railcraft | `TileBatteryBox`-style battery/energy blocks, `TileBoxCapacitor` (signal capacitor, not FE), `TileElectricFeeder*` | battery (energy cells/batteries), machine for feeders |
| Railcraft | `TileEngine*` (`TileEngineSteam*`, `TileEngine`, `TileSteamTurbine`) | battery/generator |
| Thermal/CoFH style | `thermalexpansion.block.cell.TileCell`, `TileEnergyCell`, `TileCapacitor`, `TileDynamo*` | battery/generator |
| Thermal/CoFH style | `thermalexpansion.block.machine.TileMachineBase`, `TileFurnace`, `TilePulverizer`, `TileSawmill`, `TileSmelter`, `TileInductionSmelter`, `TileFluidTransposer`, `TileMagmaticEngine` (engine = generator) | machine / generator |
| BuildCraft | `TileEngineBase`, `TileEngineIron`, `TileEngineStone`, `TileEngineWood`, `TileEngineCreative` | battery/generator |
| BuildCraft | `TileMachineBase`, `TileAutoWorkbench`, `TileMiningWell`, `TileQuarry`, `TileLaser`, `TileAssemblyTable` (MJ consumers) | machine |

The port's classifier uses class/id words (`battery`, `batterybuffer`, `capacitor`,
`lapotronic`, `energystorage`, `energy_cell`, `mfe`, `mfsu`, `cesu`, `batbox`, `generator`,
`dynamo`, `engine`), machine words (`tileentitymachine`, `electricmachine`, `standardmachine`,
`machineenergy`, `industrialforegoing`, `gardencloche`, plus `TileMachine` machine classes)
and structural rules: items/fluids or `machineStorage` class -> machine; both ways on the
same side with a small buffer (<= 25,000) -> machine; extract-only -> battery; receive-only ->
machine; otherwise a battery if it can extract and is named storage. 1.7.10 packs can add
`always machine` / `always battery` / `never` per block or per mod in the config and window.

## 12. How to try it in the real GTNH pack

1. Build the jar with `./gradlew spotlessApply build` in `versions/1.7.10`, copy
   `build/libs/scc_unofficial-*.jar` into the pack's `mods` folder (together with GTNH's
   normal mods), start a world.
2. Craft the Stellar Distributor (Network Antenna + redstone block + Energy Storage + iron +
   gold), place it next to a powered network (cable/connector + Controller/Energy Storage).
3. Put an FE Module in slot 1 (range slot empty = 16 blocks). Place a GregTech LV machine
   (e.g. Basic Macerator) and a GT battery buffer nearby, feed a GT generator/cable into a
   battery buffer connected to an SCC Energy Storage via a Storage Connector, or use the
   Controller buffer.
4. Open the window: the list shows the machine as supplied (after the 5 s scan) and the
   battery buffer as battery; turn Include batteries on to feed the buffer too. Put a Range
   Upgrade in slot 0 for 32 blocks per upgrade, Infinite Range for the whole dimension or
   Dimensional for every dimension; use the Network Tool (shift-right-click) in Linked mode
   to pick machines and see beams.
5. Check with a GT multiblock and its energy hatch (2 A), a multi-amp hatch (4/16 A) and a
   laser/tunnel hatch; the machine keeps its buffer full, no explosion. Connect a GT cable to
   the SCC Controller/Energy Storage/Star Quarry and check that EU turns into FE at 3.6
   (360 per 100 EU) with no loss. Break/restart/unload chunks and confirm links, modules and
   settings survive and the distributor never loads a chunk.

## 13. What was built in the 1.7.10 port

- **Package.** `io.github.miguelsilvaporto.sccport.distributor`, registered by its own
  `DistributorMod` (`scc_distributor`, GUI id 0, own packet channel and own config file
  `config/scc_distributor.cfg`). `BlockStellarDistributor` (six tiers), `TileEntityStellarDistributor`,
  `DistributorItems` (FE, Source, Charging modules), `DistributorContainer`,
  `client/GuiStellarDistributor`, `client/DistributorRenderer` and
  `client/DistributorOverlay`; shared edits are limited to `NetworkBlocks`,
  `ControllerHooks.rawCost`, `ForgeRecipes` (Star Forge tiers), `ItemNetworkTool` (binding)
  and the license file.
- **Engine and GT.** `DistributorEngine` / `DistributorClassifier` implement the rules and
  fixes in section 9. `EuEnergyEndpoint` offers exactly `getInputVoltage()` and at most
  `getInputAmperage()` per tick through reflection on `injectEnergyUnits`, trusts the
  returned amperes and charges `ceil(EU * mEUtoRF / 100)`; `EuStorageEndpoint` caps output
  per tick and restores its output allowance when the next target refuses a packet;
  `GregTechPower` reads `GregTechAPI.mEUtoRF` reflectively (360 without GT).
  `RfEnergyEndpoint` tries every side that accepts power and reads storage from the side
  that answers. `TileEntityStellarDistributor` draws from the SCC network through
  `SkyPower.draw` and uses `NetworkBlocks`/`NetworkCache` to join the cable graph.
- **Scanner and tick.** Scans loaded chunks every 100 ticks (`ChunkProviderServer.chunkExists`
  + chunk tile maps; never calls a loading lookup), separates area and linked modes, applies
  exclusions, limits and distance loss, and keeps the list in a 200-row synced view.
  Delivery runs every tick; full/refusing targets are skipped with a hashed stagger of at
  most 7 ticks, so 500 full targets cost a small fraction of the endpoint calls per tick.
  State changes update block metadata (active textures and light 7/3).
- **Window, overlay and tool.** The 176 x 222 window follows the layout in section 7 with
  rail buttons for Area/Linked, Include batteries, Keep reserve, Show range, Show links,
  Clear and Classification (click cycles block rule, Shift-click cycles mod rule; saved to
  the config file). The world overlay draws gold/dim-gold/violet beams and the breathing
  orange range cube. The Network Tool binds with shift-right-click (`SccDistributor` NBT),
  toggles links or exclusions on blocks and unbinds on shift-right-click air.
- **Deliberate port limits.** Ars Nouveau does not exist in 1.7.10 GTNH: the Source Module
  item/slot and texts remain (tooltip says it requires Ars Nouveau) but there is no recipe
  and no Source targets (status 7 is unused). Tank refill with the Charging Module is not
  implemented (button and its text are omitted); Charging Module charges Stellar Gear of
  players in range (6 single items per pass, every 5 ticks). Block tags are replaced by the
  `classify.rules` config list and the window rule button. The distributor's own cost
  (base + 0.1 FE/t per supplied block) is billed by the Controller through
  `ControllerHooks.rawCost`, as in the original `SccPower.rawCost`.
- **Tests.** `DistributorEngineTest` (rules, GT voltages ULV..MAX / 1,2,4,16 A / losses,
  pack names, performance, mutations), `GregTechReceivingTest` (Controller/Energy
  Storage/Star Quarry `IEnergyReceiver`, long Singularity storage, GT conversion),
  `DistributorContentTest` (blocks/items/modules/NBT/container/drop/config/recipes/
  network tool/action bytes), `DistributorScanTest` (fake loaded-chunk world: nearest
  limit, exclusions, loss, linked reasons, rule cycles, client sync) and
  `DistributorIntegrationTest` (window actions and Network Tool in a fake world).
