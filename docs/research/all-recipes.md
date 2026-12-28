# All machine recipes of GTNH 2.9.3

This is the design and evidence record for the machine-recipe readers, the compact recipe
model, the refusal accounting, the table-recipe gaps and the optional-mod machine analysis.
No server was started for this work: numbers that came from the real pack are marked as
such (log or earlier probe snapshot); counts produced by the new readers are printed per
list in the log and aggregated by `/scc status`.

## Baseline measured on the real pack

`conta-receitas.txt` (probe run on the real 2.9.3 server) counted:

- 173 GregTech `RecipeMap` lists with **186,819** recipes.
- The old field scan of `gregtech.api.recipe.RecipeMaps` skipped **33** lists with **5,535**
  recipes (TecTech, GoodGenerator, BartWorks, Lanthanides, KubaTech, CropsNH, space).
- **10,186** recipes were decoration (`mFakeRecipe`).
- **191** recipes were hidden (`mHidden`). They are real: `RecipeMapBackend.filterFindRecipe`
  checks `mEnabled && !mFakeRecipe`, not `mHidden`; only `mFakeRecipe` is NEI-only decoration.
- **14,061** recipes give only a fluid; **5,299** old-readable item recipes also give a fluid.
- **378** recipes have no output.
- **3,490** were refused by the old reader for other reasons: chance-only outputs,
  alternative fluids, fluid amounts over the old limit, input chances and special
  requirements. Special requirements (`-100/-200/-300`) are now read instead of refused.
- **24,421** old-readable recipes have more than one guaranteed output.
- **488** real assembly-line recipes exist in `GTRecipe$RecipeAssemblyLine.sAssemblylineRecipes`;
  the separate `gt.recipe.fakeAssemblylineProcess` map has 488 visual fake recipes.
- Table recipes left out as unknown kinds in the earlier `receitas-fora.tsv` snapshot were
  2,926, of which the task-named ones are 66 BloodMagic orb recipes, 33 LogisticsPipes reset
  recipes and 76 Witchery recipes.

The new reader uses `RecipeMap.ALL_RECIPE_MAPS`, so the 33 lists are ordinary lists now.
Exact post-change counts are intentionally not hard-coded: each list is read lazily and its
`raw / item / targets / hidden / fluid / chance_only / multi / alternatives / left_out [reasons]`
line is logged, and `/scc status` shows the aggregate. Every raw recipe enters exactly one
accepted or refused bucket (`MachineRecipeStats.ListStats.balanced()`).

### The 33 previously unread lists

| list | total | old fake | old fluid-only | old other |
|---|---:|---:|---:|---:|
| `gt.recipe.fog_molten` | 2034 | 0 | 953 | 895 |
| `cropsnh.recipes.cropGeneExtractor` | 716 | 716 | 0 | 0 |
| `gt.recipe.electricimplosioncompressor` | 320 | 0 | 2 | 1 |
| `gt.recipe.researchStation` | 290 | 290 | 0 | 0 |
| `gt.recipe.spaceMining` | 232 | 0 | 0 | 217 |
| `cropsnh.recipes.seedGenerator` | 223 | 223 | 0 | 0 |
| `gt.recipe.fog_plasma` | 219 | 0 | 219 | 0 |
| `cropsnh.recipes.cropSynthesizer` | 179 | 179 | 0 | 0 |
| `cropsnh.recipes.cropBreeder` | 172 | 0 | 0 | 0 |
| `gg.recipe.componentassemblyline` | 142 | 0 | 0 | 0 |
| `gt.recipe.assemble-condensate` | 113 | 0 | 0 | 0 |
| `gtnhlanth.recipe.tc` | 112 | 0 | 0 | 0 |
| `gg.recipe.extreme_heat_exchanger` | 110 | 0 | 110 | 0 |
| `bw.recipe.biolab` | 106 | 55 | 0 | 32 |
| `bw.recipe.radhatch` | 104 | 104 | 0 | 0 |
| `bw.recipe.BacteriaVat` | 100 | 0 | 100 | 0 |
| `bw.recipe.cal` | 71 | 0 | 0 | 0 |
| `gt.recipe.eyeofharmony` | 43 | 0 | 0 | 43 |
| `gt.recipe.spaceAssembler` | 41 | 0 | 0 | 0 |
| `gtnhlanth.recipe.digester` | 40 | 0 | 0 | 0 |
| `gtnhlanth.recipe.disstank` | 33 | 0 | 0 | 4 |
| `gg.recipe.precise_assembler` | 24 | 0 | 0 | 0 |
| `bw.fuels.acidgens` | 20 | 0 | 0 | 0 |
| `gt.recipe.create-condensate` | 19 | 0 | 19 | 0 |
| `kubatech.defusioncrafter` | 17 | 0 | 5 | 0 |
| `gg.recipe.neutron_activator` | 12 | 0 | 4 | 3 |
| `kubatech.htgrrecipes` | 9 | 0 | 0 | 0 |
| `gg.recipe.naquadah_reactor` | 9 | 0 | 9 | 0 |
| `gg.recipe.naquadah_fuel_refine_factory` | 9 | 0 | 9 | 0 |
| `gtnhlanth.recipe.sc` | 7 | 0 | 0 | 1 |
| `gt.recipe.upgrade_costs` | 7 | 7 | 0 | 0 |
| `gt.recipe.fog_exotic` | 2 | 2 | 0 | 0 |
| (some of the 33 lists above have zero new other counts; the sum is 5,535) | | | | |

## GregTech reader and compact model

`GregTechRecipeReader` reads `GTRecipe` / `GTRecipe_WithAlt` through cached reflection:

- **All maps:** `RecipeMap.ALL_RECIPE_MAPS` is enumerated in `MachineRecipeCatalog`; the key for
  each list is `gregtech:<map.unlocalizedName>`, exactly what the machine's `getRecipeMap()`
  reports. Multi-mode multiblocks expose their current map's unlocalized name, so both modes
  match. A fallback to the old `RecipeMaps` fields exists only for an older GT without
  `ALL_RECIPE_MAPS`.
- **Hidden:** `mHidden=true` recipes are included; only `mFakeRecipe=true`, disabled recipes and
  malformed entries are refused. `hidden` is counted as an overlay so hidden real recipes are
  visible in the log/status.
- **One model per recipe:** `MachineRecipe` stores input slots (with per-choice alternatives),
  fluid inputs, all item/fluid outputs with chance 1..10000, flags and metadata. There is no
  copy of inputs per output. `MachineRecipeIndex` indexes references to the same model under
  every guaranteed output item and under every fluid output. `CraftRecipe`/`TaughtRecipe` views
  are materialized lazily for the output actually queried (`MachineRecipeViews`).
- **Multi-output:** every guaranteed (100%) item output is its own target; a target's count sums
  repeated output slots of the same item. The other guaranteed and chance outputs are stored in
  the model and appear as `RecipeByproduct` entries in the legacy/taught views. The target's
  `CraftRecipe` never promises a chance output.
- **Chance outputs:** chances are per 10,000. Outputs with chance < 10,000 are kept in the model
  and displayed as byproducts; they are never planner targets and chance fluid outputs are not
  put into `CraftRecipe.fluidOutputs`. A recipe whose only item outputs are chance outputs is a
  `chance_only` display model (counted, not indexed by an item). A recipe with only fluid
  outputs, sure or chance, is a `fluid_only` model.
- **Alternatives:** `GTRecipe_WithAlt.mOreDictAlt` item stacks and `mAltFluidInputs` fluid
  stacks become choice arrays in the model; `MachineRecipeViews` turns them into concrete
  combinations, so the planner sees each alternative and the engine receives the exact chosen
  item/fluid stack and amount. A model with more than 4,096 combinations is refused with
  `alternative_limit` instead of silently dropping alternatives.
- **Inputs with chance:** any item or fluid input with `mInputChances`/`mFluidInputChances`
  below 10,000 is refused (`input_chance`) because GT consumes it probabilistically.
- **Special requirements:** `mSpecialValue` -100/-200/-300 (low gravity / cleanroom) is kept in
  the model and the recipe is read, planned and validated instead of being refused. The planner
  does not model a cleanroom or low-gravity environment; the real multiblock checks its own
  environment at runtime.
- **Fluid amounts:** amounts above `RecipeFluid.MAX_AMOUNT` (1,000,000 mB) are refused
  (`fluid_amount`) rather than truncated.
- **No input / no output:** refused (`no_input`, `no_output`), never dropped silently.
- **Malformed:** any reflection/type failure is caught per recipe and counted (`malformed`).
- **Alternatives and multi-output memory:** the compact model + lazy views are benchmarked by
  `MachineRecipeScaleTest` with 190,000 generated `GTRecipe` objects (<=150 MB and <=3 s on the
  worker thread); measured on the full Gradle test run: **41.2 MB and 1,349.3 ms** (standalone
  JUnit run: 40.9 MB and 967 ms).

`MachineRecipeIndex` also keeps a fluid index (`fluidOutputKeys()`, `modelsForFluid(FluidKey)`)
containing fluid-only recipes and item+fluid recipes. The planner is deliberately unchanged;
a later fluid planner can use those models without re-reading GT or reimplementing the format.

### Fluid-only recipes

All 14,061 fluid-only recipes are read into `MachineRecipe` models and indexed by their fluid
output key (with `fluidOutput(0).chance()` keeping guaranteed and chance outputs distinct).
`MachineRecipeIndex.outputKeys()` stays item-only, so no fluid is promised to the current item
planner.

### Assembly line

The 488 real recipes in `GTRecipe$RecipeAssemblyLine.sAssemblylineRecipes` are **not** exposed as
targets. They are not ordinary `GTRecipe`s: the machine reads a data stick in the controller or
data-access hatch (`AssemblyLineUtils.findALRecipeFromDataStick` uses the document's `output`
NBT to find a recipe), requires one distinct stack in each ordered input bus
(`mInputBusses.size() >= mInputs.length`) and one fuel/fluid hatch per fluid input, and supports
`mOreDictAlt` per input. `GregTechMultiTarget` merges all input buses into one inventory and
has no data-stick or ordered-bus semantics; exposing the 488 visual map entries
(`gt.recipe.fakeAssemblylineProcess`) as real recipes would be wrong. Reading the visual map
counts its 488 entries as `fake` and records `assembly_line=488 assembly_supported=0` with the
reason in the log. A dedicated assembly-line target (data stick NBT lookup + per-bus slots,
research item check) is the future plan.

## Table recipe gaps

`OptionalRecipeKinds` is reflection-only and confirms every captured recipe with its own
`matches`/`getCraftingResult` before it enters the index. Existing handlers for AE2 shaped/
shapeless, DreamMaster shaped/shapeless universal and EFR Shulker NBT recipes remain. Added:

- **BloodMagic orb recipes** (`WayofTime.alchemicalwizardry.api.items.ShapedBloodOrbRecipe` and
  `ShapelessBloodOrbRecipe`, 66 in the snapshot). Their input list contains an `Integer` orb
  level instead of an item. The reader enumerates the item registry for items implementing
  `IBloodOrb` / exposing `getOrbLevel` and turns every orb at or above the required level into
  an accepted alternative for that slot; the fixed declared output is kept. Shaped and
  shapeless layouts are both confirmed against the real recipe class.
- **LogisticsPipes reset** (`logisticspipes.recipes.ShapelessResetRecipe`, 33). The declared
  output is fixed and the live class strips NBT and returns one clean module per matching
  module stack. One-item input/output is captured (per-item equivalent of the multi-stack
  behavior) and confirmed by the recipe itself. A configured module with NBT differs from the
  clean output key, but the current reserved planner self-consumption rule compares the clean
  template key and treats a clean module reset as zero net gain; NBT-aware input matching is
  needed before it is useful as a planner step. It is no longer an unknown kind.
- **Witchery recipes** (`RecipeShapelessRepair`, `RecipeAttachTaglock`,
  `RecipeShapelessAddColor`, `RecipeShapelessAddKeys`, `RecipeShapelessAddPotion`,
  `RecipeShapelessPoppet`; 76). Their `getRecipeOutput()` is null and `getCraftingResult`
  copies and mutates the input prototype/damage/NBT (repair damage, dye color, taglock entity,
  poppet data, potion). Their result depends on what is put in, so they stay refused and are
  counted in the unknown-kind report (as requested).

Other unknown classes in the snapshot (map cloning, cosmetic/colour/NBT-dynamic recipes,
backpack recipes, etc.) are left refused for the same input-dependent or unreadable reason;
the task-named fixed-result ones are covered above. The current `RecipeCache` report lists
every remaining unknown kind and count.

## EnderIO

Real GTNH startup log counts (`.minecraft/logs/fml-client-latest.log`, 11:10:48):

| machine | recipes | source/status |
|---|---:|---|
| SAG Mill | **1663** available (1706 valid config, 43 duplicate-rejected) | `CrusherRecipeManager.getRecipes()` |
| Alloy Smelter | **11** | `AlloyRecipeManager.getInstance().getRecipes()` |
| Slice'N'Splice | **7** | config/manager |
| Vat | **8** | `VatRecipeManager.getRecipes()` |
| Enchanter | **28** | `EnchanterRecipeManager` |
| Soul Binder | 6 default (+ Ender Rail if enabled) | `SoulBinderRecipeManager.addDefaultRecipes` |

Supported safely and implemented:

- **Alloy Smelter** (`enderio:alloy_smelter`): `TileAlloySmelter` extends `ISidedInventory`;
  slots 0..2 are inputs, slot 3 output, slot 4 capacitor. `EnderIoMachineTarget` wraps only
  those slots, leaves the capacitor alone and refuses the recipe when the machine mode is
  `FURNACE` (vanilla smelting is disabled in GTNH).
- **SAG Mill** (`enderio:sag_mill`): `TileCrusher` slots 0 input, 1 grinding ball, 2..5
  outputs, 6 capacitor. The target exposes slot 0 and outputs 2..5; the ball slot is left
  untouched and never filled by the engine. Only guaranteed outputs are targets; chance bonus
  outputs stay byproducts. Running without a ball works; a present ball may add extra chance/
  multiplied output, which the engine collects as extra output, never as a promised result.
- **Vat** (`enderio:vat`): recipes are fluid-only. The reader computes item multipliers and
  fluid input/output amounts (the XML documentation formula: input = IM * 1000, output =
  IM * fluidMultiplier * 1000) and stores one model per concrete item combination in the fluid
  index of `MachineRecipeIndex`. No item target is created; the current planner does not plan
  fluid targets, and the Vat is not handed to the generic inventory fallback.

Deliberately not targets (unsafe or no recipe list):

- **Slice'N'Splice**: requires axe and shears in tool slots and damages their durability on
  each craft; the engine's tool rule keeps tools indefinitely, so this would lose durability
  or break safety.
- **Enchanter**: output is the input item enchanted using XP drained from nearby obelisks;
  XP is not part of the item inventory and cannot be guaranteed.
- **Soul Binder**: requires stored XP (`ExperienceContainer`) and soul entity types; output
  depends on entity NBT/XP.
- **Powered Spawner, Farming Station, Painter, Crafter, Tanks etc.**: entity configs/crops/
  paint sources/crafting grids, not fixed machine recipe lists; no safe fixed-slot recipe.

All EnderIO classes are reached by reflection and class-name checks only; the mod starts
without EnderIO and `MachineTargets` returns null for every other `crazypants.enderio.machine.*`
tile instead of using the generic inventory fallback on the wrong slots.

## Railcraft

Config `.minecraft/config/railcraft`: `factory=true`, `steam=true`, coke oven/blast furnace/
rolling machine/steam oven enabled, `machine.alpha.rock.crusher=false`.

- **Rock Crusher**: `Game.isGTNH` skips its recipe registration in `ModuleFactory` and guards
  `TileRockCrusher` updates, so it has **0** active recipes and is not a target.
- **Coke Oven** (`railcraft:coke_oven`): fixed recipe 1 = coal -> coal coke + 500 mB creosote
  (1800 ticks); fixed recipe 2 = coal block -> coke block + 4500 mB creosote (16200 ticks);
  plus one recipe per `logWood`/`woodRubber` ore-dictionary entry -> charcoal + 250 mB creosote
  (1800 ticks; count is dynamic in GTNH's modded ore dictionary and is read live by the
  reader, not guessed here). `RailcraftRecipeReader` reads
  `RailcraftCraftingManager.cokeOven.getRecipes()` only when the list is requested.
  Target slots: 0 input, 1 output; container slots 2/3 are never touched; creosote is read
  through the tile's `IFluidHandler`. It must be the formed master block.
- **Blast Furnace** (`railcraft:blast_furnace`): 2 fixed recipes (coal -> coal coke 20 ticks;
  coal block -> coke block 180 ticks) plus one per `logWood`/`woodRubber` -> charcoal (20
  ticks). Target slots: 0 input, 1 fuel, 2 output. Fuel is validated by the tile's own
  `isItemValidForSlot` and filled through `MachineTarget`'s fuel-slot path
  (`ProcessingFuel`); formed master required.
- **Steam Oven**: 9 input + 9 output slots, consumes steam (8000 mB per 9-item batch) and uses
  vanilla `FurnaceRecipes`, already covered by the furnace target; not duplicated.
- **Rolling Machine**: a 3x3 crafting grid (copied vanilla/custom `IRecipe` list), not a fixed
  input-slot machine list; GTNH/CoreMod also add/remove rolling recipes for the crafting table.
  Not wrapped; a recipe would need shaped-grid handling and RF.

Supported Railcraft classes are found by class-name/superclass checks and reflection; no
compile-time Railcraft dependency. Every other `mods.railcraft.common.blocks.machine.*` tile
returns null instead of falling into the generic inventory wrapper. Unformed or non-master
blocks are unavailable and `refusal` names the multiblock reason.

## IC2

The real GTNH log (11:10:30) explicitly loads **0 out of 0** recipes for every IC2 machine map:
shaped, shapeless, blast furnace, block cutter, compressor, extractor, macerator, metal former
(cutting/extruding/rolling), ore washing and thermal centrifuge. GTNH uses GT machines
instead. No IC2 machine target is needed.

## Forestry and Thaumcraft (plan)

- **Forestry** machine recipes live in `forestry.api.recipes.RecipeManagers` (Carpenter,
  Squeezer, Fermenter, Still, Centrifuge, Thermionic Fabricator, Moistener, Bottler and
  others). A future reader can enumerate those public managers by reflection and count them
  per machine; safe targets would start with simple single-tank machines whose slots are fixed
  (Carpenter/Still/Bottler), while Centrifuge/Fermenter need chance/multiplier and multi-tank
  handling. Apiary genetics/circuit worktables are not fixed machine recipes. Not implemented
  in this change; no target is invented.
- **Thaumcraft** recipes use aspects/vis/essentia/warp rather than plain item+fluid slots
  (Crucible, Infusion Matrix, Arcane Workbench, Thaumatorium, Foci). Essentia jars/tubes and
  wands/research have no `ISidedInventory` recipe contract that the calculator can satisfy,
  and infusion instability/entropy is non-deterministic. Plan: display-only reader for
  research/arcane recipes if a future aspect/vis model exists; no machine target now.

## Other mods in the pack

- **Applied Energistics 2 Inscriber** is already supported (`Ae2InscriberTarget` +
  `Ae2InscriberRecipes`) through its public API; other AE2 machines use crafting/grid or
  network-only recipes.
- **GTNH-specific GregTech add-ons** (TecTech, GoodGenerator, BartWorks, Lanthanides, KubaTech,
  CropsNH, space) are covered automatically through `RecipeMap.ALL_RECIPE_MAPS`; assembly-line
  style add-on lists follow the same data-stick/ordered-bus limitation described above.
- **Tinkers' Construct Smeltery** is a multiblock with a shared molten-metal tank and alloying
  rules, not a fixed input/output inventory; no safe target without a custom fluid/multiblock
  target.
- **BuildCraft, Thermal Expansion, BloodMagic altars, Botania, Witchery altars, Galacticraft,
  Extra Utilities, Ender Storage** etc. either use crafting-grid/special GUI/ritual/energy
  rules, have no fixed machine recipe list, or are disabled/replaced in GTNH; they are listed
  here as not machine-plannable without dedicated models. Their table recipes are handled by
  the table-recipe reader where fixed and readable.

## Status and tests

`/scc status` (operators) and the per-list `Machine recipes <type>: ...` log lines report:
lists known/read, raw recipes, item recipes/targets, hidden included, fluid-only/chance-only,
alternatives, multi-output, and every left-out reason (`fake`, `disabled`, `no_input`,
`no_output`, `input_chance`, `fluid_amount`, `alternative_limit`, `malformed`), plus the
assembly-line count/supported count. Cleanroom/low-gravity special values are accepted, not
left out. Lists are only read on the
background worker when a machine type is on a network or requested; `/scc status` only reads
cached stats and the recipe-map registry.

Tests cover real `GTRecipe` objects (multi-output, chance outputs including chance on the target
item, hidden, fake/disabled, alternative items/fluids, input chance, accepted cleanroom/low
gravity special values, fluid amounts, fluid-only, chance-only, all refusal buckets, late map
and late recipe refresh, and a 190,000-recipe scale benchmark), EnderIO real recipe objects and
target slots, Railcraft readers/targets with headless fixtures, BloodMagic/LogisticsPipes/
Witchery table recipes, and the status command. A live game/server run is checked with
`docs/research/robots/ProvaCircuitoReal.java` on the reviewer's dedicated server.
