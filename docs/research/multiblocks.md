# Multiblocks in GT: New Horizons — Processing Calculator study

This note records what the pack's multiblocks are, how they expose recipes and inputs, and
whether this port could add its own hatch to a GregTech multiblock without making GregTech a
compile dependency. It is a study only: it describes the design used by the Processing
Calculator, not an implementation of a new hatch.

The reference jar was `gregtech-5.09.54.279.jar` (GT5-Unofficial) and
`Railcraft-9.17.39.jar` from the GTNH 2.9.3 instance. No game was started; class names,
fields and methods below were read from the jar with `javap -p -c`. Paths are class names.

## 1. Common GregTech multiblock shape

A processing multiblock extends `gregtech.api.metatileentity.implementations.MTEMultiBlockBase`
and is held by a `BaseMetaTileEntity` (the block in the world). The controller lists its parts
in public/protected arrays stored on the controller meta tile:

- `mInputBusses` (`ArrayList<MTEHatchInputBus>`), `mInputHatches` (`MTEHatchInput`),
  `mOutputBusses` (`MTEHatchOutputBus`), `mOutputHatches` (`MTEHatchOutput`),
  `mEnergyHatches` (`MTEHatchEnergy`), `mExoticEnergyHatches` (`List<MTEHatch>`),
  `mMaintenanceHatches` (`MTEHatchMaintenance`), `mDualInputHatches` (`IDualInputHatch`).
- `mMachine` is true only while the structure is formed. `mUpdate` and `mStructureChanged`
  change when the structure is rechecked. `mProgresstime`/`mMaxProgresstime` are the current
  recipe progress. `mInventory[]` is the controller's own item inventory (inherited from
  `CommonMetaTileEntity`). `mInventory` is also exposed through `IMetaTileEntity`, which
  extends `ISidedInventory` and `IFluidHandler`.
- Hatches are `MTEHatch` subclasses and keep their own `mInventory[]` and tanks. A formed
  machine orders each list in the order the structure build added hatches, so the list index
  (1-based for players) is the bus/hatch number.
- The controller is recipe-map driven (`getRecipeMap()` / `getAvailableRecipeMaps()`).
  `MTEEnhancedMultiBlockBase` adds maintenance and coil/cleanroom checks. Many machines read
  `GTRecipe.mSpecialValue`: positive values are minimum coil heat (compared with the
  controller's `mHeatingCapacity`), `-200` is a cleanroom requirement, and `-100`/`-300` are
  low-gravity shapes.

`MTEMultiBlockBase` also exposes `getTrueParallel()`/`getMaxParallelRecipes()`, input voltage
helpers (`getMaxInputVoltage`, `getAverageInputVoltage`, `getMaxInputAmps`, `getMaxInputEu`),
and machine mode methods (`supportsMachineModeSwitch`, `getMachineMode`, `setMachineMode`).
Only a subset of machines override modes or parallel; the base returns the safe defaults.

## 2. Pack processing multiblocks and input mode

| Machine family (examples) | Recipe source | Item/fluid feed | Special requirements |
|---|---|---|---|
| Electric Blast Furnace (`MTEElectricBlastFurnace`) | its recipe map | normal input buses/hatches | heat from coils (`mHeatingCapacity` + positive `mSpecialValue`), energy hatch, maintenance, muffler |
| Large Chemical Reactor (`MTELargeChemicalReactor`) | chemical reactor recipe map | normal buses/hatches | energy, maintenance, optional cleanroom recipes (`-200`), parallel |
| Distillation Tower (`MTEDistillationTower`), Vacuum/Freezer, Implosion Compressor, Pyrolyse Oven, Oil Cracking, etc. | their own recipe map or the single-block map | normal buses/hatches | energy, maintenance where enabled, some coil/cleanroom/mode rules |
| `MTEIndustrial*` / `MTEProcessingArray` line | copy/aggregate single-block maps | normal buses/hatches in the controller | energy, maintenance; parallel/mode may select the underlying machine |
| Assembly Line (`MTEAssemblyLine`) and Advanced Assembly Line (`ggfab.mte.MTEAdvAssLine`) | `assemblylineVisualRecipes` for display; the work is done from `GTRecipe$RecipeAssemblyLine` | **ordered**: input bus slot `i` corresponds to ingredient slot `i`; input hatch `j` to fluid slot `j`; one stack per bus | data stick in controller `mInventory[1]` or a data access hatch (`MTEHatchDataAccess.getAssemblyLineRecipes()`) |
| Component Assembly Line, Circuit Assembly Line, Precise Assembler | ordinary recipe maps of their own | normal, any order | casing tier, imprint in the controller slot, two modes; see below |
| Steam multiblocks (`MTESteamMultiBlockBase`) | the single block maps | normal, but buses are in `mSteamInputs`/`mSteamOutputs` | steam hatch in `mSteamInputFluids` instead of an energy hatch; recipes up to `getTierRecipes()` |
| GregTech Coke Oven (`MTECokeOven`) | `getRecipeMap()` (coke oven map) | controller slots 0 (input)/1 (output), controller `fluid` tank (`drain(UNKNOWN, int, boolean)`, capacity 64000) | formed `mMachine`; no buses/hatches |
| Bricked Blast Furnace (`MTEBrickedBlastFurnace`) | `getRecipeMap()` (blast furnace map) | controller `mInventory[0..2]` inputs, `mInventory[3..5]` outputs | formed `mMachine`; no energy/maintenance; no tools/circuits |
| Railcraft Coke Oven (`mods.railcraft...TileCokeOven`) | Railcraft coke oven recipe manager | master inventory slot 0 (input), slot 1 (output), slots 2/3 liquid I/O; tank via `TankManager`, capacity 64000; `IFluidHandler` | master block / `isStructureValid()`; no energy/maintenance |
| Railcraft Blast Furnace (`mods.railcraft...TileBlastFurnace`) | Railcraft blast furnace recipe manager | master slot 0 input, slot 1 fuel, slot 2 output; `ISidedInventory` | master block / `isStructureValid()`; fuel filter |
| Cleanroom (`MTECleanroom`) | not a recipe processor | controller structure itself | checks walls/doors/casings and reports `getCleanness()`/`isValidCleanroom()`; receivers hold a `CleanroomReference` |
| Boilers, turbines, engines, drills, pumps, air filters, etc. | not recipe-map processors (or produce power/resources) | no recipe ingredients in the calculator sense | outside the recipe planner |

The calculator therefore has three feed shapes:

1. **Normal controller multiblocks** (`MTEMultiBlockBase` with buses/hatches): all recipe items
   are placed in one usable input bus (the one that fits the whole round) and each input fluid
   in its own usable input hatch. Outputs are read from every usable output bus/hatch.
2. **Ordered assembly-line multiblocks**: ingredients stay in GT input-bus order, including
   equal ingredients in different slots (their counts are never merged), and alternatives from
   the data-stick/held recipe carry their own count. A recipe is only usable when a held data
   stick recipe, or a recipe in a controller data access hatch, matches the exact ordered
   recipe. Tools/circuits cannot be ordered into an assembly line and are refused.
3. **Hatchless multiblocks**: GT bricked blast furnace, GT coke oven and Railcraft coke/blast
   furnaces use their controller slots/tanks/fuel slot, with the master block resolved through
   `getMasterBlock()`/`isMaster()` for Railcraft.

ME hatches (`MTEHatchInputBusME`, `MTEHatchOutputBusME`, `MTEHatchInputME`,
`MTEHatchOutputME`, `MTEHatchCraftingInputME`) and void hatches (`MTEHatchVoidBus`,
`MTEHatchVoid`) are still GregTech hatches in the same structure lists. They are not ordinary
inventories/tanks for the calculator: `GregTechMultiTarget` ignores them for placement and
collection (ME/crafting and void are reported in refusals such as
`no_input_bus_only_me`/`no_output_bus_only_me`). The Calculator never binds an AE2 network.

### Which machines need an order

Of all classes in the jar only `MTEAssemblyLine` and `MTEAdvAssLine` refer to
`GTRecipe$RecipeAssemblyLine` and call `getItemConsumptionAmountArray`, which compares input bus `i`
with ingredient `i`. `MTEComponentAssemblyLine`, `MTECircuitAssemblyLine` and `MTEPreciseAssembler`
return an ordinary `RecipeMap` and work through `ProcessingLogic`, which does not know an order.
The words "assembly line" in a class or map name prove nothing.

### All multiblocks with a recipe map

Made from the bytecode of the jar: every class below `MTEMultiBlockBase` whose `getRecipeMap()` or
`getAvailableRecipeMaps()` names a map directly. "normal" means input buses and hatches in any order.
The last column holds only what can be read from class structure (coils, mode change, steam, base
class). Rules inside `checkProcessing()` of a machine (nanochip modules, purification units, fusion
start energy, casing tiers and so on) are **not** listed; those machines may refuse items although the
calculator found nothing missing. Machines whose map comes from somewhere else (for example the
processing array) are missing here.

| Class | Recipe maps | Input | Seen in the code |
|---|---|---|---|
| `MTEAdvAssLine` | `assemblylineVisualRecipes` | sequence | data stick or data access hatch |
| `MTEAdvDistillationTower` | `distillationTowerRecipes`, `distilleryRecipes` | normal | mode change |
| `MTEAdvEBF` | `blastFurnaceRecipes` | normal | coils |
| `MTEAdvFusionMk4` | `fusionRecipes` | normal | - |
| `MTEAdvFusionMk5` | `fusionRecipes` | normal | - |
| `MTEAdvImplosionCompressor` | `implosionRecipes` | normal | - |
| `MTEAdvImplosionCompressorLegacy` | `implosionRecipes` | normal | - |
| `MTEAlgaePond` | `algaePondRecipes` | normal | - |
| `MTEAlgaePondBaseLegacy` | `algaePondRecipes` | normal | - |
| `MTEAlloyBlastSmelter` | `alloyBlastSmelterRecipes` | normal | - |
| `MTEAmazonPackagerLegacy` | `packagerRecipes`, `unpackagerRecipes` | normal | mode change |
| `MTEAssemblyLine` | `assemblylineVisualRecipes` | sequence | data stick or data access hatch |
| `MTEAssemblyMatrixModule` | `nanochipAssemblyMatrixRecipes` | normal | - |
| `MTEAutoCrafter` | `assemblerRecipes` | normal | - |
| `MTEBECAssembler` | `condensateAssemblingRecipes` | normal | TecTech base |
| `MTEBECGenerator` | `condensateGeneratorRecipes` | normal | TecTech base |
| `MTEBECIONode` | `condensateAssemblingRecipes` | normal | TecTech base |
| `MTEBeamCrafter` | `beamcrafterRecipes` | normal | - |
| `MTEBioVat` | `bacterialVatRecipes` | normal | - |
| `MTEBiologicalCoordinationModule` | `nanochipBiologicalCoordinator` | normal | - |
| `MTEBlackHoleCompressor` | `compressorRecipes`, `neutroniumCompressorRecipes` | normal | - |
| `MTEBoardProcessorModule` | `nanochipBoardProcessorRecipes` | normal | - |
| `MTEChemicalPlant` | `chemicalPlantRecipes` | normal | coils |
| `MTECircuitAssemblyLine` | `circuitAssemblyLineRecipes`, `circuitAssemblerRecipes` | normal | imprint in controller, mode change |
| `MTECokeOven` | `cokeOvenRecipes` | main block | - |
| `MTEComponentAssemblyLine` | `componentAssemblyLineRecipes` | normal | - |
| `MTECryogenicFreezer` | `vacuumFreezerRecipes` | normal | - |
| `MTECuttingChamberModule` | `nanochipCuttingChamber` | normal | - |
| `MTECyclotron` | `cyclotronRecipes` | normal | - |
| `MTEDecayWarehouse` | `isotopeDecay` | normal | mode change |
| `MTEDieselEngineLegacy` | `dieselFuels` | normal | - |
| `MTEDigester` | `digesterRecipes` | normal | coils |
| `MTEDissolutionTank` | `dissolutionTankRecipes` | normal | - |
| `MTEDistillationTower` | `distillationTowerRecipes` | normal | - |
| `MTEElectricBlastFurnace` | `blastFurnaceRecipes` | normal | coils |
| `MTEElectricImplosionCompressor` | `electricImplosionCompressorRecipes` | normal | - |
| `MTEElectricImplosionCompressorLegacy` | `electricImplosionCompressorRecipes` | normal | - |
| `MTEElementalDuplicator` | `replicatorRecipes` | normal | - |
| `MTEEncasementWrapperModule` | `nanochipEncasementWrapper` | normal | - |
| `MTEEndothermicFridge` | `vacuumFreezerRecipes` | normal | - |
| `MTEEntropicProcessor` | `entropicProcessing` | normal | - |
| `MTEEtchingArrayModule` | `nanochipEtchingArray` | normal | - |
| `MTEExoFoundry` | `fluidSolidifierRecipes`, `foundryFakeModuleCostRecipes` | normal | - |
| `MTEExothermicHearth` | `blastFurnaceRecipes` | normal | coils |
| `MTEExoticModule` | `godforgeExoticMatterRecipes` | normal | TecTech base |
| `MTEExtremeCombustionEngine` | `extremeDieselFuels` | normal | - |
| `MTEExtremeDieselEngineLegacy` | `extremeDieselFuels` | normal | - |
| `MTEExtremeHeatExchanger` | `extremeHeatExchangerFuels` | normal | TecTech base |
| `MTEEyeOfHarmony` | `eyeOfHarmonyRecipes` | normal | TecTech base |
| `MTEFluidShaper` | `fluidSolidifierRecipes` | normal | - |
| `MTEForgeOfGods` | `godforgeFakeUpgradeCostRecipes` | normal | TecTech base |
| `MTEFrothFlotationCell` | `flotationCellRecipes` | normal | - |
| `MTEFrothFlotationCellLegacy` | `flotationCellRecipes` | normal | - |
| `MTEFuelRefineFactoryLegacy` | `naquadahFuelRefineFactoryRecipes` | normal | TecTech base |
| `MTEFusionComputer1` | `fusionRecipes` | normal | - |
| `MTEFusionComputer2` | `fusionRecipes` | normal | - |
| `MTEFusionComputer3` | `fusionRecipes` | normal | - |
| `MTEHIPCompressor` | `compressorRecipes` | normal | coils |
| `MTEImplosionCompressor` | `implosionRecipes` | normal | - |
| `MTEIndustrialAlloySmelter` | `alloySmelterRecipes` | normal | coils |
| `MTEIndustrialArcFurnaceLegacy` | `arcFurnaceRecipes` | normal | mode change |
| `MTEIndustrialBendingMachine` | `benderRecipes` | normal | - |
| `MTEIndustrialBrewery` | `brewingRecipes` | normal | - |
| `MTEIndustrialCentrifuge` | `centrifugeNonCellRecipes` | normal | - |
| `MTEIndustrialCentrifugeLegacy` | `centrifugeNonCellRecipes` | normal | - |
| `MTEIndustrialChemicalBath` | `chemicalBathRecipes` | normal | - |
| `MTEIndustrialChisel` | `industrialChiselRecipes` | normal | - |
| `MTEIndustrialCokeOven` | `industrialCokeOvenRecipes` | normal | coils |
| `MTEIndustrialCokeOvenLegacy` | `industrialCokeOvenRecipes` | normal | - |
| `MTEIndustrialCompressor` | `compressorRecipes` | normal | - |
| `MTEIndustrialCuttingMachine` | `cutterRecipes` | normal | - |
| `MTEIndustrialCuttingMachineLegacy` | `cutterRecipes` | normal | - |
| `MTEIndustrialDehydrator` | `vacuumFurnaceRecipes`, `chemicalDehydratorNonCellRecipes` | normal | coils, mode change |
| `MTEIndustrialElectrolyzer` | `electrolyzerNonCellRecipes` | normal | - |
| `MTEIndustrialElectrolyzerLegacy` | `electrolyzerNonCellRecipes` | normal | - |
| `MTEIndustrialElectromagneticSeparator` | `polarizerRecipes`, `electroMagneticSeparatorRecipes` | normal | mode change |
| `MTEIndustrialExtractor` | `extractorRecipes` | normal | - |
| `MTEIndustrialExtruder` | `extruderRecipes` | normal | - |
| `MTEIndustrialExtruderLegacy` | `extruderRecipes` | normal | - |
| `MTEIndustrialFishingPond` | `fishPondRecipes` | normal | - |
| `MTEIndustrialFishingPondLegacy` | `fishPondRecipes` | normal | - |
| `MTEIndustrialFluidHeater` | `fluidHeaterRecipes` | normal | - |
| `MTEIndustrialForgeHammer` | `hammerRecipes` | normal | - |
| `MTEIndustrialForgeHammerLegacy` | `hammerRecipes` | normal | - |
| `MTEIndustrialFormingPress` | `formingPressRecipes` | normal | - |
| `MTEIndustrialLaserEngraver` | `laserEngraverRecipes` | normal | - |
| `MTEIndustrialMacerator` | `maceratorRecipes` | normal | - |
| `MTEIndustrialMaceratorLegacy` | `maceratorRecipes` | normal | - |
| `MTEIndustrialMixer` | `mixerNonCellRecipes` | normal | - |
| `MTEIndustrialMixerLegacy` | `mixerNonCellRecipes` | normal | - |
| `MTEIndustrialMolecularTransformer` | `molecularTransformerRecipes` | normal | - |
| `MTEIndustrialMolecularTransformerLegacy` | `molecularTransformerRecipes` | normal | - |
| `MTEIndustrialPackager` | `packagerRecipes`, `unpackagerRecipes` | normal | mode change |
| `MTEIndustrialPlatePressLegacy` | `formingPressRecipes`, `benderRecipes` | normal | mode change |
| `MTEIndustrialRockBreaker` | `multiblockRockBreakerRecipes` | normal | - |
| `MTEIndustrialRockBreakerLegacy` | `multiblockRockBreakerRecipes` | normal | - |
| `MTEIndustrialSifter` | `sifterRecipes` | normal | - |
| `MTEIndustrialSifterLegacy` | `sifterRecipes` | normal | - |
| `MTEIndustrialThermalCentrifuge` | `thermalCentrifugeRecipes` | normal | coils |
| `MTEIndustrialThermalCentrifugeLegacy` | `thermalCentrifugeRecipes` | normal | - |
| `MTEIndustrialVacuumFreezerLegacy` | `vacuumFreezerRecipes` | normal | - |
| `MTEIndustrialWashPlantLegacy` | `oreWasherRecipes`, `simpleWasherRecipes`, `chemicalBathRecipes` | normal | mode change |
| `MTEIndustrialWireMill` | `wiremillRecipes` | normal | - |
| `MTEIndustrialWireMillLegacy` | `wiremillRecipes` | normal | - |
| `MTEIsaMill` | `millingRecipes` | normal | - |
| `MTELargeBoilerBronze` | `largeBoilerFakeFuels` | normal | - |
| `MTELargeBoilerBronzeLegacy` | `largeBoilerFakeFuels` | normal | - |
| `MTELargeBoilerSteel` | `largeBoilerFakeFuels` | normal | - |
| `MTELargeBoilerSteelLegacy` | `largeBoilerFakeFuels` | normal | - |
| `MTELargeBoilerTitanium` | `largeBoilerFakeFuels` | normal | - |
| `MTELargeBoilerTitaniumLegacy` | `largeBoilerFakeFuels` | normal | - |
| `MTELargeBoilerTungstenSteel` | `largeBoilerFakeFuels` | normal | - |
| `MTELargeBoilerTungstenSteelLegacy` | `largeBoilerFakeFuels` | normal | - |
| `MTELargeChemicalReactor` | `multiblockChemicalReactorRecipes` | normal | coils |
| `MTELargeCombustionEngine` | `dieselFuels` | normal | - |
| `MTELargeFluidExtractor` | `fluidExtractionRecipes` | normal | coils |
| `MTELargeFusionComputer1` | `fusionRecipes` | normal | TecTech base |
| `MTELargeFusionComputer2` | `fusionRecipes` | normal | TecTech base |
| `MTELargeFusionComputer3` | `fusionRecipes` | normal | TecTech base |
| `MTELargeFusionComputer4` | `fusionRecipes` | normal | TecTech base |
| `MTELargeFusionComputer5` | `fusionRecipes` | normal | TecTech base |
| `MTELargeHadronCollider` | `largeHadronColliderRecipes` | normal | mode change |
| `MTELargeNaquadahReactor` | `naquadahReactorFuels` | normal | TecTech base |
| `MTELargeNeutralizationEngine` | `acidGenFuels` | normal | - |
| `MTELargeRocketEngine` | `rocketFuels` | normal | - |
| `MTELargeSemifluidGenerator` | `semiFluidFuels` | normal | - |
| `MTELargeTurbineGas` | `gasTurbineFuels` | normal | - |
| `MTELargeTurbineGasLegacy` | `gasTurbineFuels` | normal | - |
| `MTELargeTurbinePlasma` | `plasmaFuels` | normal | - |
| `MTELargeTurbinePlasmaLegacy` | `plasmaFuels` | normal | - |
| `MTELargerTurbineGasLegacy` | `gasTurbineFuels` | normal | - |
| `MTELargerTurbinePlasmaLegacy` | `plasmaFuels` | normal | - |
| `MTELatex` | `cableRecipes` | normal | - |
| `MTEMassFabricator` | `recyclerRecipes`, `multiblockMassFabricatorRecipes` | normal | mode change |
| `MTEMassSolidifier` | `fluidSolidifierRecipes` | normal | - |
| `MTEMegaAlloyBlastSmelter` | `alloyBlastSmelterRecipes` | normal | coils |
| `MTEMegaChemicalReactor` | `multiblockChemicalReactorRecipes` | normal | - |
| `MTEMegaDistillationTower` | `distillationTowerRecipes`, `distilleryRecipes` | normal | mode change |
| `MTEMegaOilCracker` | `crackingRecipes` | normal | coils |
| `MTEMoltenModule` | `godforgeMoltenRecipes` | normal | TecTech base |
| `MTEMultiAutoclave` | `autoclaveRecipes` | normal | coils |
| `MTEMultiCanner` | `cannerRecipes` | normal | - |
| `MTEMultiFurnace` | `furnaceRecipes` | normal | coils |
| `MTEMultiLathe` | `latheRecipes` | normal | - |
| `MTEMultiNqGeneratorLegacy` | `naquadahReactorFuels` | normal | TecTech base |
| `MTENanoForge` | `nanoForgeRecipes` | normal | - |
| `MTENanochipAssemblyComplex` | `nanochipConversionRecipes` | normal | - |
| `MTENaquadahFuelRefinery` | `naquadahFuelRefineFactoryRecipes` | normal | TecTech base |
| `MTENeutronActivator` | `neutronActivatorRecipes` | normal | TecTech base |
| `MTENeutroniumCompressor` | `neutroniumCompressorRecipes` | normal | - |
| `MTENuclearReactor` | `liquidFluorineThoriumReactorRecipes` | normal | - |
| `MTENuclearSaltProcessingPlant` | `nuclearSaltProcessingPlantRecipes` | normal | - |
| `MTEOilCracker` | `crackingRecipes` | normal | coils |
| `MTEOpticalOrganizerModule` | `nanochipOpticalOrganizer` | normal | - |
| `MTEOreWashingPlant` | `oreWasherRecipes`, `simpleWasherRecipes` | normal | mode change |
| `MTEPCBFactory` | `pcbFactoryRecipes` | normal | - |
| `MTEPartProcessorModule` | `nanochipPartProcessorRecipes` | normal | - |
| `MTEPlasmaForge` | `plasmaForgeRecipes` | normal | coils |
| `MTEPlasmaModule` | `godforgePlasmaRecipes` | normal | TecTech base |
| `MTEPreciseAssembler` | `preciseAssemblerRecipes`, `assemblerRecipes` | normal | mode change |
| `MTEPurificationUnitBaryonicPerfection` | `purificationParticleExtractionRecipes` | normal | - |
| `MTEPurificationUnitClarifier` | `purificationClarifierRecipes` | normal | - |
| `MTEPurificationUnitDegasser` | `purificationDegasifierRecipes` | normal | - |
| `MTEPurificationUnitFlocculation` | `purificationFlocculationRecipes` | normal | - |
| `MTEPurificationUnitOzonation` | `purificationOzonationRecipes` | normal | - |
| `MTEPurificationUnitPhAdjustment` | `purificationPhAdjustmentRecipes` | normal | - |
| `MTEPurificationUnitPlasmaHeater` | `purificationPlasmaHeatingRecipes` | normal | - |
| `MTEPurificationUnitUVTreatment` | `purificationUVTreatmentRecipes` | normal | - |
| `MTEPyrolyseOven` | `pyrolyseRecipes` | normal | coils |
| `MTEPyrolyseOvenLegacy` | `pyrolyseRecipes` | normal | coils |
| `MTEQuantumComputer` | `quantumComputerFakeRecipes` | normal | TecTech base |
| `MTEQuantumForceTransformer` | `quantumForceTransformerRecipes` | normal | - |
| `MTERefinery` | `fissionFuelProcessingRecipes` | normal | - |
| `MTEResearchStation` | `scannerFakeRecipes`, `researchStationFakeRecipes` | normal | TecTech base, mode change |
| `MTESmeltingModule` | `furnaceRecipes`, `blastFurnaceRecipes` | normal | TecTech base |
| `MTESolarFactory` | `solarFactoryRecipes` | normal | - |
| `MTESolarTower` | `solarTowerRecipes` | normal | - |
| `MTESourceChamber` | `sourceChamberRecipes` | normal | - |
| `MTESpargeTower` | `spargeTowerRecipes` | normal | - |
| `MTESpinmatron` | `centrifugeNonCellRecipes` | normal | - |
| `MTESteamAlloySmelter` | `alloySmelterRecipes` | normal | steam hatch |
| `MTESteamCentrifuge` | `centrifugeRecipes` | normal | steam hatch |
| `MTESteamCompressor` | `compressorRecipes` | normal | steam hatch |
| `MTESteamForgeHammer` | `hammerRecipes` | normal | steam hatch |
| `MTESteamFurnaceMulti` | `furnaceRecipes`, `efrBlastingRecipes`, `efrSmokingRecipes` | normal | steam hatch |
| `MTESteamMacerator` | `maceratorRecipes` | normal | steam hatch |
| `MTESteamMixer` | `mixerNonCellRecipes` | normal | steam hatch |
| `MTESteamWasher` | `simpleWasherRecipes`, `oreWasherRecipes` | normal | steam hatch, mode change |
| `MTESuperconductorSplitterModule` | `nanochipSuperconductorSplitter` | normal | - |
| `MTETargetChamber` | `targetChamberRecipes` | normal | - |
| `MTEThermalBoiler` | `thermalBoilerRecipes` | normal | - |
| `MTEThermalBoilerLegacy` | `thermalBoilerRecipes` | normal | - |
| `MTETranscendentPlasmaMixer` | `transcendentPlasmaMixerRecipes` | normal | - |
| `MTETreeFarm` | `treeGrowthSimulatorFakeRecipes` | normal | - |
| `MTETreeFarmLegacy` | `treeGrowthSimulatorFakeRecipes` | normal | - |
| `MTEUniversalChemicalFuelEngine` | `rocketFuels`, `dieselFuels`, `gasTurbineFuels` | normal | TecTech base |
| `MTEUniversalChemicalFuelEngineLegacy` | `rocketFuels`, `dieselFuels`, `gasTurbineFuels` | normal | TecTech base |
| `MTEVacuumFreezer` | `vacuumFreezerRecipes` | normal | - |
| `MTEWindmill` | `maceratorRecipes` | normal | - |
| `MTEWireTracerModule` | `nanochipWireTracer` | normal | - |
| `MTEXLTurbineGas` | `gasTurbineFuels` | normal | - |
| `MTEXLTurbinePlasma` | `plasmaFuels` | normal | - |
| `TileEntityModuleManager` | `spaceProjectFakeRecipes` | normal | TecTech base |
| `TileEntityModuleResearch` | `spaceResearchRecipes` | normal | TecTech base |

## 3. Recipe reading and validation

- Normal recipes come from the controller's `RecipeMap` (or the static assembly-line list for
  the fake assembly map). `GregTechRecipes.convert` reads deterministic item/fluid inputs,
  deterministic main item output, byproducts (including chance) and fluid outputs, tools,
  programmed circuits, `mSpecialValue`, `mEUt` and `mDuration`. Alternative fluid inputs,
  low-gravity special values (`-100`/`-300`), non-deterministic main outputs and invalid shapes
  are skipped. Cleanroom `-200` is kept and checked before an order.
- `GTRecipe.RecipeAssemblyLine` stores `mInputs[]`, `mFluidInputs[]`, `mOutput`,
  `mDuration`, `mEUt` and `mOreDictAlt[][]`. The converter keeps slot order and gives the
  primary stack plus each alternative its own count. The persistent recipe key is the exact
  ordered inputs/alternatives/output, so a data stick holding a reordered or different recipe
  is refused (`recipe_not_held`).
- Before anything is moved from storage, the calculator checks formed/disabled/maintenance/
  energy-hatch/cleanroom/heat/voltage/mode, input bus and hatch room/filters, output bus and
  hatch room (including byproducts and fluids), ordered data stick/data hatch, and ordered
  first-stack limits. It validates item/fluid placement against GregTech's own
  `FindRecipeQuery` when the map supports it (`GregTechValidation`).

## 4. Structure resolution and caching

`MultiblockStructure` resolves a touched tile in one of two ways:

- The touched tile is a controller meta (`mMachine` and the list fields exist): use it
  directly.
- The touched tile is a hatch/bus: GregTech registers the controller in `MTEHatch.watchers` of every
  input/output bus and hatch it lists (`addIfSmartInput`), so no search is needed. Energy,
  maintenance and data hatches have no watcher; they are found when the controller was seen before.
  Only a controller that lists the part **now** and that the world still uses counts. Two of them mean
  a shared hatch (`shared_hatch`), none means an orphan (`hatch_not_attached`). Neither is ever treated
  as a chest.

The map is made anew when `mMachine`, `mUpdate`, `mStructureChanged`, a listed part or a part tile
changes. It is only weakly remembered: it holds its controller, and a strong reference would keep
unloaded worlds in memory.

Two facts of the bytecode decide about lost and doubled items:

- `checkStructure` calls `clearHatches()` first. While a structure is broken **all lists are empty**
  and after the repair the numbers may differ. Ledger entries are therefore looked up by their place in
  the world, not by role and number.
- After a chunk reload the world has **new tile entity objects**; `isInvalid()` of the old ones stays
  false. Putting into an old object loses the items, taking out of it doubles them. Every part is
  compared with the object the world uses (`LiveTiles`), and an order whose machine was replaced is
  bound to the new object exactly as after a restart.

An order waits while the controller or any part is in an unloaded chunk. When the controller is
removed the order ends; what lies in buses that still stand is taken back.

## 5. Placement, rollback and the persisted ledger

A structured round is planned completely before storage is touched:
`RoundPlan` contains the exact bus/hatch `PartRef` and per-slot `ItemRequest`/`FluidRequest`
lists, including whether an ordered request must be the first stack. Placement works only on
the planned buses/hatches; any partial failure (for example a hatch that accepted less than
requested during the real fill) rolls back everything already placed in that round, and the
engine returns it to storage. If a bus does not give something back, that part stays in the ledger
and is not returned as well, so it cannot exist twice.

Every placed item/fluid is recorded in `StructuredTarget.StructuredLedger` with role, 1-based
part number, coordinates, key, tool flag and amount. The ledger is written to the engine's NBT
along with owned inputs/fluids/tools and ghost/mode restoration state, so a chunk reload, world
restart or saved order can reconcile what is still in each exact part. Tools are kept between
rounds according to the Lock setting and real circuits are returned at the end; the ghost
programmed circuit and machine mode are restored on release/cancel. Cancelling recovers exact
ledger entries part by part; if the chunk is unloaded, cancellation waits (`CANCELLING`) with
the ledger intact and finishes after reload.

Outputs are simulated across all usable output buses/hatches before input placement, so
multiple output buses share room and filtered/locked parts are respected. Output collection
reads every usable output bus/hatch and records main output, item byproducts and fluid
outputs. A full network (`STORAGE_FULL`) holds pending returns/items without loss until room
returns. Byproducts are collected only up to their recipe limit; void/ME output parts are
ignored and reported when they are the only outputs.

## 6. Mode, heat, cleanroom and repeat-parallel

- Mode-capable machines (`supportsMachineModeSwitch`) are switched to the recipe's required
  mode before planning/placement and restored when the task is released (including cancel and
  restart). A machine that cannot switch is refused with `needs_mode`.
- Coil heat is checked against `mHeatingCapacity`/`getHeatingCapacity()` for positive
  `gtSpecialValue`; cleanroom recipes (`-200`) require a `cleanroomReference` whose cleanroom
  reports `isValidCleanroom()` and non-zero `getCleanness()`. Voltage is checked against
  `getMaxInputEu()` or input voltage × amps. Missing energy hatches (including exotic energy
  hatches) and missing power are refused/reported before moving items.
- `ProcessingSettings.repeatSame` (default off) is the window's Repeat button. Off requests one
  run per structured round; on requests up to the machine's real parallel
  (`getTrueParallel()`/`getMaxParallelRecipes()`), limited by remaining planned runs and stock.
  The executor still lets GregTech consume the placed stacks; the calculator does not
  reimplement GT processing.

## 7. Window information and look-at HUD

The window has an always-visible Info tab showing the controller block name, structure state
(formed/not formed/disabled/maintenance/unloaded or refusal reason) and every resolved part
with translated role, 1-based number and coordinates, with unusable/ME/void/crafting flags and
mouse-wheel scrolling. The server sync snapshot carries only this small structure list;
the client rebuilds the lines. The main tab's machine name prefers the controller block over
the touched bus/hatch name.

While the player holds a Processing Calculator block item or the Network Tool and looks at a
controller/hatch/bus belonging to a multiblock, a crosshair HUD line shows its role and number
(or a shared/orphan/not-formed reason). The client sends a throttled server probe for the
looked-at block; the server resolves it through the same controller/hatch cache (never scans
or loads chunks), validates tool, distance and loaded chunk, and replies with a bounded
role/number/state key. This also works before any calculator has touched that multiblock.

## 8. Could this port have its own hatch? (study only)

**Question.** Could the calculator ship a block that is accepted as a GregTech multiblock
input/output hatch (feeding directly from the cable network) without depending on GregTech at
compile time?

**How GregTech accepts hatches.** GT's structure checks are tied to `BaseMetaTileEntity` block
metas and `MTEHatch` subclasses, not to a generic capability. `MTEMultiBlockBase` stores typed
lists (`ArrayList<MTEHatchInputBus>`, `MTEHatchInput`, `MTEHatchOutputBus`, `MTEHatchOutput`,
...), and `addToMachineList` casts/validates each structure member as the expected
`MTEHatch` subtype; its check recipe/consumption code calls methods such as
`MTEHatchInputBus.removeResource`, `MTEHatchInput.drain`, output `storePartial`, and
`MTEHatchCokeOven` modes. `MTEHatch` itself extends `MTEBasicTank`/`MTETieredMachineBlock`
and carries GT's `mInventory`, tank, watcher list, NBT, texture/sync and structure element
identity. `IHatchElement`/`HatchElement` build-time registration is also part of the GT meta
registration and structure definitions.

**How ME hatches do it.** `MTEHatchInputBusME`, `MTEHatchOutputBusME`, `MTEHatchInputME` and
`MTEHatchOutputME` are ordinary GT hatches (same superclass and structure registration) that
also bring an AE2 grid proxy and implement `storePartial`/`drain` by pushing/pulling from the
AE2 network. They get numbered, validated, saved and ticked by GT because they are shipped
inside the GT jar as real `MTEHatch` subclasses. `MTEHatchDataAccess` lives in GT as well and
is added to `MTEAssemblyLine.mDataAccessHatches`; its recipe list is read through
`getAssemblyLineRecipes`. Void hatches (`MTEHatchVoid`, `MTEHatchVoidBus`) are similarly real
GT classes overriding only the transaction/store path.

**Why an external own hatch is not practical in this port.**

- A foreign block's tile cannot be cast to `MTEHatch` or `MTEHatchInputBus`. Reflection
  cannot create a JVM subclass of a GT class at runtime without bytecode generation, and Java
  generic erasure does not remove the `checkcast` in `MTEMultiBlockBase` methods. A generic
  `IInventory`/`IFluidHandler` block would never enter `mInputBusses`/`mInputHatches` and GT
  would not validate it in the structure pattern.
- Shipping a class that `extends MTEHatchInputBus` requires GT at compile time (or a
  compile-only stub and careful classloading). GT is an optional mod in this port; loading an
  integration class in a pack without GT, or with a different GT meta API version, would fail
  at class load or structure check. It would also tie the port to GT internals (constructors,
  `addToMachineList`, `MTEHatch` slots, NBT and texture registration), which change between
  GTNH releases.
- Even if a fake GT meta were registered only when GT is present, it would need a GT
  `BaseMetaTileEntity` block/metadata registration, GT structure element registration, GT's
  `setBaseMetaTileEntity`/sync lifecycle and every `MTEMultiBlockBase` check to recognize it.
  That is a separate GT addon/mod, not a calculator feature.
- Feeding existing hatches is already sufficient: the calculator can target any controller or
  hatch, resolve the shared structure safely, place exact all-or-nothing stacks into real
  GT buses/hatches (or controller slots for hatchless machines), and expose its network
  storage to GT's own recipe/hatch logic without touching GT's classes. The ME/void path is
  deliberately ignored rather than emulated, so items are never silently voided or sent into
  an unloaded AE2 grid.

**Conclusion.** Do not add an own multiblock hatch to the core port. The safe integration
surface is the existing hatch/bus/controller structure (with structural-map caching and
resolution from watchers), optional target adapters, and the Processing Calculator block
itself. If a future optional GT-only addon wants a direct network hatch, it should compile
against GT (or ship a separate integration jar) and implement a real `MTEHatchInputBus` /
`MTEHatchInput`/`MTEHatchOutput*` subclass, register it as a GT meta, and test against the
pack's exact GT version; that is outside this port's optional-reflective design.
