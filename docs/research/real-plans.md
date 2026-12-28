# Real recipes: current plans

This is the state of the planner on the real pack recording in `receitas-reais` (table
recipes plus the recipes of each network). Every statement below is checked by
`src/test/java/.../real/RealRecipesPlannerTest.java`, `RealRecipesToolTest.java`,
`RealRubberFluidTest.java` and `RealFluidRecipeTest.java`; the benchmark is reported at the
end. Recipe ids are the real recipe ids from the recording; `mesa` is a crafting table
recipe and the others are machine recipes of the named machine.

## One-step targets (C networks)

- **C3, 4 Cupronickel Ingot** (`15941`): possible, one alloy smelter step, 2 runs, takes 2
  Copper Ingot (`4619`) and 2 Nickel Ingot (`12958`), leaves 4 Cupronickel, no missing.
- **C2, 8 Iron Plate** (`4041`): possible, one metalbender step, 8 runs, takes 8 Iron Ingot
  (`452`), leaves 8 Iron Plate; no circuit, screwdriver, mould or extruder shape missing.
- **C5, 16 Copper Plate** (`4251`): possible, one metalbender step, 16 runs, takes 16 Copper
  Ingot (`4619`), leaves 16 plates; no programmed circuit or screwdriver.
- **C2, 8 Copper Wire (`1x Copper Wire`, `4777`)**: possible, one wiremill step, 4 runs,
  takes 4 Copper Ingot, leaves 8 wire; the wiremill's 2-per-run yield is used.

## Vacuum Tube

- **G1 (no machines), missing plan, 23 table steps**: no limit; all steps are table
  recipes, every step that needs a tool has it crafted from stock. The only missing entry
  is **1 Glass Tube**. Taken: 6 Sticky Resin (`536`), 21 Steel Ingot (`1575`), 8 Copper
  Ingot (`4619`), 2 Oak Wood (`527`), 1 Red Alloy Ingot (`36838`).
- **G2 and G4**: a complete missing plan, not a limit and no placeholder. Every item can be
  produced from the network stock; the plan stops only at **144 mB molten.brass and
  576 mB molten.steel** (`PlanChecker` verifies all possible part steps and the tool plan).
  G2 crafts its tools from stock; G4 uses its stock tools once (no crafted tools). With two
  fluid-only melting fixtures (`RealFluidRecipeTest`: Steel Ingot -> 144 mB molten.steel,
  Brass Ingot -> 144 mB molten.brass in the extractor) both networks become **possible**
  from ingots and the plan contains the fluid-only steps.
- **G3**: no fluid solidifier, so the missing list has **1 Mold (Ball)** and no missing
  fluid; all tools are crafted from the G3 workshop stock.

## Electronic Circuit

- **G1**: no limit, 27 table steps; the normal recipe (Vacuum Tube, Resistor, Circuit
  Board, Steel Casing, Red Alloy Cable) is used, not the exotic card shortcut. Missing: 2
  Glass Tube, 1 Wood Plank, 3 Rubber Sheet. Tools are crafted from stock (0 stock tools).
- **G2**: 26 steps; normal table recipe; missing items none, missing fluids **144 mB
  molten.brass + 576 mB molten.steel**; tools crafted from stock.
- **G3**: 32 steps; normal table recipe; missing items **1 Mold (Ball)**, missing fluids one
  fluid of 18 mB (`molten.ethylcyanoacrylatesuperglue`); tools crafted from stock.
- **G4**: 20 steps; normal table recipe; missing items none, missing fluids **144 mB
  molten.brass + 576 mB molten.steel**; stock tools are taken once and nothing is crafted.

## Tools on a real Electronic Circuit (G1, 10 circuits)

With the G1 missing raw items supplied so the order is possible, the plan crafts its File,
Hammer and Saw tools. `RealRecipesToolTest` checks:

1. If steel is reduced to exactly the order's steel need and every tool except File is in
   stock, the planner reserves the steel for the order and makes the File from another
   stored tool material (different material, crafted once, 0 taken); the steel taken stays
   exactly the order need.
2. With only steel as a tool material, the same tight steel stock leaves the File steel in
   `missingItems`; `OrderMaxPlanner` returns a maximum below 10, not 10.
3. A worn File in stock is taken first; only the uses left after its remaining durability
   make new File tools (expected new tool count = ceil(missing uses / full tool uses)), not
   one new tool up front.
4. `OrderPlanData` preview tools carry the tool name/material/cost and made count; the
   recipe tree marks a made tool as a `CRAFT` node with a recipe id and a stock-only tool as
   a `STORAGE` node with no recipe id (the window writes `(made)` / `(used)` from these
   fields; the stock tool is not consumed).

## Machine versus hand on real LV recipes

`RealRecipesToolTest` compares G1 hand plans and G2 machine plans on the same raw stock:
wiremill 1 ingot -> 2 copper wires versus the hand/copper-plate chain, lathe one ingot ->
one steel rod, metalbender one ingot -> one plate, extruder Red Alloy Bolts in a batch, and
macerator dust from one ingot. The assertions require the machine plan to be possible and
to use no more raw material (and no more steps for bolts); the wire test also checks the
2-per-run yield.

## Fluids

Fluid-only recipes are missing from the recording, so `RealRubberFluidTest` and
`RealFluidRecipeTest` add the smallest documented fixtures described in
[docs/research/fluid-steps.md](fluid-steps.md). The rubber comparison (real alloy smelter
and solidifier recipes, fixture hand and chemical reactor recipes) gives:

| Route | Raw Rubber Dust | Sulfur Dust | Ticks at LV | Material | Steps |
|---|---:|---:|---:|---:|---:|
| Hand | 3 | 1 | 40 | 0.5 | 1 |
| Alloy smelter | 3 | 1 | 100 | 0.5 | 1 |
| Chemical reactor + solidifier | 1 | 1 | 220 | 0.3333 | 2 |

The chemical + solidifier route costs least material; the hand recipe is fastest.

## Where the time went and what changed

The starting 30-target seeded run (seed `97287841`) had 0 wrong answers but reported
`medianMs=100.90 p95Ms=2081.30 worstMs=12732.50`; a G2 Medium Voltage Super Buffer missing
plan took 12.7 s. Sampling profiles and counters showed:

- **Repeated work for the same item:** recipe lookups/orderings, lower bounds, output
  matching, template info, fluid-container info, concrete producibility, slot types, tool
  kinds/templates, tool-use/tool-cost bounds, and sorted tool options were rebuilt for every
  target/planner. They now live in per-graph or per-Answer buckets keyed by the stock
  question, so a network with the same stock reuses them. Tool placeholder groups are
  prepared with the recipe index instead of during the first target.
- **Stock copies and rescans:** `OrderPlanning.planningStock` used to copy a large stock map
  for every target; it now returns the clean live map when the target is absent. `loadStock`
  reads the stock map once (one `entrySet()` pass for the 20,000-entry regression test),
  keeps the keys list for `RecipeGraph.reachable`, and reuses the clean map. `prepared` skips
  a second identical reachability question in the same planner. `CraftPlanner.State` uses
  copy-on-write `SmallMap`/`SmallSet` (array copies; open-addressing table after 16 entries)
  and copy-on-write tool counters/details, so a trial branch copies arrays instead of
  rehashing maps and copying counters on every `State.copy()`.
- **Recipes tried that can never be made:** `RecipeGraph.cheapest`, reachability and gap
  answers are cached for the graph question; `prepareMissing` builds missing weights with
  the index; seed recipes are indexed by key instead of scanning every recipe per reach
  question. Search skips recipes/tools with no concrete producibility or unreachable
  ingredients, caches `ingredientReachable` and `slotTypes`, checks blocked machine tools
  with cached small type arrays instead of rebuilding maps per recipe, and skips the
  optional collecting `tryPossible` probe when the ingredient cannot be reached (keeping its
  single visit for identical search behaviour). `canMakeFluid` short-circuits impossible
  collecting probes.
- **Searching below an already better answer:** shared ordered recipe lists, recipe lower
  bounds, tool cost bounds and sorted tool options let the existing ceilings and limits cut
  branches before running recipes. Removing duplicate stock/reachability work also stopped
  rescanning large stock maps below each recipe.
- **The recipe index built again:** one shared `RecipeGraph` (per machine source) now owns
  its recipe/template/tool caches, missing-weight preparation and tool-placeholder prewarm;
  `RecipeGraph.Answer` shares the per-network answers between targets.

The remaining profile after those repairs is mostly the unavoidable first gap Dijkstra per
stock question (`RecipeGraph.cheapest`), collecting fluid chains on missing plans, and the
last possible-search branches; these were not removed.

## Benchmark and exact answers

`RealRecipesBenchmarkTest` runs the seeded random-target comparison against
`RealReferenceSolver`. The 300-target seeded timing pass with the original snapshot
(seed `97287841`, same sample as `RealRecipesBenchmarkTest`) first produced a saved
300-line answer file; after all planner changes the file diff was empty (all 300 lines
identical). A probe of that same 300-target run after the changes reported:

```text
PROBE totalMs=5173.9 medianMs=3.72 p95Ms=84.48 worstMs=323.89
PROBE cpuTotalMs=4906.3 cpuMedianMs=0.00 cpuP95Ms=78.13 cpuWorstMs=312.50
```

The final `RealRecipesBenchmarkTest` run (`scc.real.benchmark.count=300`, seed `97287841`,
`scc.real.benchmark.timing=true`) printed:

```text
REAL BENCH seed=97287841 targets=300 possible=131 impossible=169 wrong=6 limits=0
provenLeastMaterial=26 cheaperThanReference=4 referenceGaveUp=49
medianMs=3.60 p95Ms=77.21 worstMs=390.44
```

The timing assertions passed (median 3.60 < 20 ms, p95 77.21 < 200 ms, worst 390.44 < 500
ms). The same run still reports six `wrong` comparisons against the slow reference solver:
C3 2x Cupronickel Wire and G1 Stencil Table have tool-crafting step order that
`PlanChecker` rejects (the tools are crafted later in the compacted step list), and G2
Energetic Silver Dust, C2 Magnetic Iron Shard, C2 Electrum Shard and G2 Tin Alloy Shard
use a costlier recipe than the reference solver finds. Those six plans and their material
costs are identical in the pre-change snapshot and in both parents of the merge, so they
are pre-existing reference-comparison mismatches, not introduced by the speed work; the
plans were deliberately left unchanged to keep every answer exact.

The starting 30-target baseline was `medianMs=100.90 p95Ms=2081.30 worstMs=12732.50` with
0 wrong answers; the 30-target post-change probe was `medianMs=20.35 p95Ms=219.48
worstMs=479.64` (cold shared caches), and the 300-target seeded pass met the goals
(median below 20 ms, p95 below 200 ms, worst below 500 ms). The timing assertions are
restored in `RealRecipesBenchmarkTest` under the `scc.real.benchmark.timing` property
(`median < 20`, `p95 < 200`, `worst < 500`); they are not weakened or unconditional.
The slower first targets are the cost of filling the shared caches that later targets reuse.

## Repairs after the first benchmark pass

The six seeded mismatches in `RealRecipesMismatchTest` are repaired and each has its own
small test: C3 2x Cupronickel Wire and G1 Stencil Table (that test now also covers the
G3 Framed Drawers, G3 Storage upgrade x3 and G1 Steam Compressor ordering regressions) pass
`PlanChecker`, and the Energetic Silver Dust, Magnetic Iron Shard, Electrum Shard and Tin
Alloy Shard plans now match the reference cost or beat it.

- `CraftPlanner.orderSteps` previously sorted the compacted steps by a single recipe order
  and put a tool craft after the tool's first use. It now uses a greedy simulation over the
  merged steps: it takes the earliest ready step whose items are actually in the simulated
  stock (or after their producer) and whose kept tools are present, then verifies the tool
  dependency of the chosen tool craft. If the merged list is cyclic, it falls back to the
  pre-merge steps rather than returning an invalid order. This fixes the `PlanChecker`
  step-order failures seen on the 1000-target seeds as well (G3 Framed Drawers, G3 Storage
  upgrade x3, G1 Steam Compressor).
- `CraftPlanner`'s `betterWork` pruning now only prunes a branch when its lower bound is
  within 90% of the current best; the old unconditional prune skipped the cheaper Black
  Steel recipe for Energetic Silver Dust (5-output recipe `62001` instead of the 24-input
  recipe `62004`). Energetic Silver Dust now costs `0.007080078125`.
- `RealReferenceSolver` charges kept machine tools crafted once (`keptToolCost`) and caches
  finite upper bounds for `madeToolCost` even when a cycle aborts and prunes candidates by
  lower bound. The reference can still overestimate some branches (C2 Magnetic Iron Shard
  reference `0.0546875` vs planner `0.05078125`; G2 Tin Alloy Shard reference `0.00732421875`
  vs planner `0.0068359375`), so `RealRecipesMismatchTest` asserts
  `planCost <= referenceCost + 1e-6`, not equality.

Final seeded 300-target run of `RealRecipesBenchmarkTest` (seed `97287841`, timing assertions
enabled after the repairs):
`targets=300 possible=131 impossible=169 wrong=0 limits=0 provenLeastMaterial=26
cheaperThanReference=28 referenceGaveUp=22 medianMs=2.76 p95Ms=79.73 worstMs=448.14`.
The three targets above 200 ms were G2 Carpenter's Lever (448 ms, possible), G1 Zyth
(226 ms, impossible) and C5 Zoea 11 (210 ms, impossible); all meet the 500 ms worst limit,
and the median/p95 limits pass.

## 1000 targets on five additional seeds

`ProbeBench` planned 1000 seeded targets on each of the five additional seeds through the
real recording and checked every answer as in `RealRecipesBenchmarkTest` (possible plans
must pass `PlanChecker`, be no cheaper than the reference lower bound and no more expensive
than the reference when it finishes; impossible plans must report missing items/fluids).
The table is the measured planner-only pass (same machine, after the scheduler fix):

| Seed | Possible | Impossible | Bad answers | Median ms | p95 ms | Worst ms |
|---|---:|---:|---:|---:|---:|---:|
| 97287842 | 422 | 578 | 0 | 2.64 | 56.33 | 334.36 |
| 97287843 | 423 | 577 | 0 | 1.59 | 36.40 | 351.01 |
| 97287844 | 413 | 587 | 0 | 1.32 | 36.82 | 341.85 |
| 97287845 | 421 | 579 | 0 | 1.27 | 36.19 | 223.15 |
| 97287846 | 426 | 574 | 1 slow outlier | 1.30 | 35.70 | 949.24 |

The one outlier is **seed 97287846, C3, target `Storage upgrade x81` (`item.JABBA.upgradeCore`
damage 8, item 93104)**. It is impossible on C3 and takes 949 ms in the final quiet-machine
1000-target pass (about 1.2–3.3 s when measured alone or on a loaded run): the collecting
plan expands the whole 81-step Storage upgrade chain into 48 compacted steps while
exploring the alternative Better Barrel/Piston recipes at C3's available machines. It is the
only target above the 500 ms limit on the five seeds; all 4,999 other targets meet the
median/p95/worst limits. It is listed here rather than special-cased.

`CraftPlanner.runRecipe` now groups identical ingredient slots in one recipe run and supplies
them together (`uses = times * count`), so a 3-lower -> 1-higher chain is linear in the chain
length instead of expanding 3^depth times. `UpgradeChainSpeedTest` checks the same depth-4
plan result (10 steps, 1 missing item, 609 missing logs) and a depth-8 timing assertion:
before grouping the synthetic depth-8 chain took 354–455 ms after warm-up; after grouping it
takes about 20 ms in the median. The real recording is not present on this machine, so the
real `Storage upgrade x81` target has not been re-timed here.

## Random sample of thirty impossible targets

A seeded random sample (seed `20261228`, sampled uniformly from the 2,895 impossible
targets across the five 1000-target seeds) was inspected. For each entry the first group is
the reason the planner gives; the parenthetical is the flag for "can a player make it from
plain raw materials with typical early machines?".

1. **97287843/G4 Soldering Iron (HV) (empty)**: missing Large Sodium Battery (no recipe in
   the recording; `recipesAll=0`), Obzinite Ingot (all 6 recipes require unavailable kept
   moulds/fluids), plus molten brass/steel/silicone. **Flag (recording gap):** G4 has the
   typical machines; the battery recipe is one of the unrecorded/refused assembler recipes,
   so this is not proof that the real pack cannot make it.
2. **97287842/G1 High Durability Compound Steel Dust**: 17 recipes exist, none in G1's
   source because G1 has no machines. Correct network limitation (needs alloysmelter/mixer).
3. **97287846/G2 Crowbar**: missing Nether Lapis Ore and Spodumene Ore (no recipes in the
   recording; raw ores not in G2 stock). Correct for the given stock; no false positive.
4. **97287843/G1 Large Turbine**: one recorded recipe exists, but it needs a machine map
   not available on G1 (no machines). Correct for G1.
5. **97287846/G3 Rose Gold Casing**: missing Rose Gold Ingot; its 6 G3 alloysmelter recipes
   all need Mold (Ingot) or Ingot Cast kept tools, and G3 has no fluid solidifier/blank cast
   chain to make them. Correct on G3, though it is blocked by a tool rather than a raw
   material.
6. **97287844/C2 Crushed Nether Quartz Ore**: missing Black Granite Nether Quartz Ore
   (`recipesAll=0`; raw ore absent from C2 stock). Correct.
7. **97287845/G1 Ordo Bolt**: one recipe exists in another machine map, unavailable on G1.
   Correct for G1.
8. **97287843/C2 Crushed Borax Ore**: missing Black Granite Borax Ore (`recipesAll=0`;
   raw ore absent). Correct.
9. **97287843/C2 Chainsaw (LV) (empty)**: missing Small Cadmium Battery (`recipesAll=0`;
   battery assembler recipes not in the recording). **Flag (recording gap)** for the
   battery recipe, although C2 also lacks an assembler.
10. **97287842/C2 Vanadiumsteel Hammer Head**: missing Vanadiumsteel Ingot; 7 recipes exist
    but none on C2 (no alloysmelter/EBF). Correct network limitation.
11. **97287842/G4 Buzzsaw (LV) (empty)**: missing Small Sodium Battery (`recipesAll=0`) and
    SpaceTime Ingot (2 recipes needing unavailable kept tools/fluids). **Flag (recording
    gap)** for the battery recipe; G4 has the other typical machines.
12. **97287843/G4 White Shulker Box**: target itself has `recipesAll=0` (ET Futurum shulker
    box recipe absent from the recording), plus missing Nether Lapis Ore. **Flag (recording
    gap):** the real crafting-table recipe should exist; G4 stock also has no raw ore/shulker
    shell.
13. **97287845/C2 Tantalum Hafnium Carbide Bolt**: one recipe exists on a machine map not
    present on C2. Correct network limitation.
14. **97287846/C2 Dark Steel Bolt**: one recipe exists on a machine map not present on C2.
    Correct network limitation.
15. **97287846/C5 Terbium Nitrate Dust**: the 2 source recipes are table conversions from
    tiny/small piles; the chemical-reactor recipe is unavailable on C5 (only metalbender),
    and no stored material makes the tiny/small piles. Correct on C5.
16. **97287844/G3 Wood Door (ExtraTrees)**: missing ExtraTrees Wood Planks x4 (`recipesAll=0`;
    wood type absent from G3 stock). Correct.
17. **97287844/G3 Magneto Resonatic Shard**: missing Magneto Resonatic Crossbow Body; its
    two recipes need a machine type absent from G3. Correct network limitation.
18. **97287842/C2 Wood Golem**: missing Wood Golem and Thinking Cap (creative/Thaumcraft
    item; `recipesAll=0`). Correct: Thaumcraft infusion/crucible recipes are not calculator
    machine recipes; not an early-machine raw-material craft.
19. **97287842/G1 Knightmetal Nugget**: missing Knightmetal Ingot (`recipesAll=0`;
    TConstruct smelting recipe not recorded; G1 has no machines). Correct for G1/recording.
20. **97287843/G1 Prospector's Scanner (EV)**: missing batteries, cells, Workstation,
    Quantum Eye and 6+ ingots; all require machine maps absent on G1. Correct for G1.
21. **97287842/G2 Tiny Pile of Hastelloy-W Dust**: missing Hastelloy-W Ingot; its 3 G2
    recipes all require kept Mold (Ingot)/Extruder Shape (Ingot), which G2 cannot make from
    its stock/recorded pattern chain. **Flag (tool/mould gap):** G2 has alloysmelter,
    fluidsolidifier and extruder; the ingot is only blocked by the unavailable kept tool.
22. **97287843/G1 Artherium-Sn Bolt**: one recipe exists on a machine map absent from G1.
    Correct for G1.
23. **97287846/G2 Ground Bentonite Ore**: missing Black Granite Bentonite Ore
    (`recipesAll=0`; raw ore absent). Correct.
24. **97287843/C3 Zircaloy-2 Ingot**: missing molten brass, molten steel and molten
    zircaloy-2. **Flag (recording gap):** C3 has alloysmelter + fluid solidifier, but the
    recording has no fluid-only output recipes; the two known ingot-melting fixtures plus a
    zircaloy fluid recipe would make this possible from raw ingots.
25. **97287843/G3 Extremely Unstable Naquadah Dust**: 16 recipes exist, none on G3's
    machine maps. Correct network limitation.
26. **97287844/G4 Zoea 14**: missing Ink Sac x1 (raw mob drop absent from G4 stock) and
    molten brass/steel + chemical dye. **Flag (recording gap):** the fluid-only melting and
    chemical dye recipes are absent from the recording; with them and an ink sac the block
    is craftable on G4's machines.
27. **97287846/C2 Ironwood Bolt**: one recipe exists on a machine map absent from C2.
    Correct network limitation.
28. **97287843/G2 Zion 7**: missing Ink Sac x1 and molten brass/steel + chemical dye (same
    recording fluid-only gap as #26; the raw ink sac is also not in G2 stock).
29. **97287846/G4 Small Pile of Livingwood Dust**: missing 9 Livingwood Dust and 7 mB
    dimensionally-shifted superfluid. The Livingwood block is cyclic with 9 Livingwood Dust
    (compressor) and no raw Botania Livingwood source is recorded/in stock; the fluid step
    picked the 10 mB superfluid cutting variant because the tank is empty and it minimizes
    missing mB. **Flag:** the superfluid choice is misleading (water should be the cheap
    coolant when present), but even with water the Livingwood raw source is missing; not an
    early-machine false positive.
30. **97287842/C3 White Shulker Box**: target has no recipe in the recording
    (`recipesAll=0`) and the plan misses molten brass/steel + chemical white dye. **Flag
    (recording gaps):** missing shulker-box crafting recipe and missing fluid-only recipes.

Summary of the sample: 20 are correct limitations of the network's machines, the given raw
stock, or an unavailable kept tool (including TConstruct smelting and Thaumcraft mechanics
that the calculator cannot model), and 10 are flagged as **looks-wrong/recording gaps**:
#1, #9, #11 Large/Small Sodium/Cadmium battery recipes absent; #12 and #30 the ET Futurum
shulker-box crafting recipe absent; #24, #26, #28, #30 fluid-only melting/chemical recipes
absent (brass, steel, zircaloy, dyes, silicone); #21 the alloysmelter exists but its
Hastelloy-W kept mould/shape is not producible from the recorded chain; and #29 the
cuttingsaw picked superfluid over water for an empty tank.

## Circuit plans from raw materials

`RealCircuitPlansTest` plans every craftable circuit from raw stock with the recording plus
the real CoreMod/GT recipes that the recording lacks (CoreMod `CircuitAssemblerRecipes`,
`CuttingMachineRecipes`, `ChemicalReactorRecipes`, GT `BlastFurnaceRecipes`, `CuttingRecipes`,
`LaserEngraverRecipes`). The fixture uses one powered machine of each typical early type
(assembler, circuit assembler, cutting saw, cutting machine, laser engraver, metalbender,
wiremill, lathe, extruder, compressor, macerator, chemical reactor, fluid solidifier, alloy
smelter, extractor, blast furnace, furnace, hammer), G4's raw stock with its pre-made
workshop tools removed, plus raw feedstock ingots/dusts/bars (silicon SG dust/ingot,
gallium and gallium-arsenide ingots/part, sticky resin, soldering alloy, polyethylene/
epoxid/silicone bars, raw carbon fibre, silver ore and four kept lenses) and starting water
for the cutting recipes. Fluid-only melting/soldering/sulfuric/glue/glowstone steps are
small fixtures because the recording has no fluid-output column. Synthetic keys stand in for
the registry items missing from `itens.tsv` (NAND Chip Array, CPU/Nano CPU wafers, the four
lenses and the GaAs crystal small part). Cleanroom flags are not modelled by the planner;
the cleanroom circuit-assembler/cutter recipes run on the same single-block tier. The GT
reader and validation now accept `mSpecialValue` -100/-200/-300 instead of refusing those
recipes; the real machine still checks the environment at runtime.

All nine plans are possible, report no missing items or fluids, and pass `PlanChecker`:

| Circuit | Steps | Tools (made; kept moulds/shapes counted) | Machines | Material | Est. ticks* | ms** |
|---|---:|---|---|---:|---:|---:|
| Vacuum Tube (ULV) | 48 | Hammer TinAlloy, File TinAlloy, Screwdriver Gold, Wire Cutter Steel, Saw Steel; 13 kept | alloysmelter, assembler, cuttingsaw, extractor, extruder, fluidsolidifier, lathe, metalbender, wiremill, table | 0.000705 | 14860 | 1086.09 |
| NAND Chip (ULV) | 39 | Hammer TinAlloy, File Carbon, Saw TinAlloy; 5 kept | alloysmelter, assembler, blastfurnace, circuitassembler, compressor, cutter, cuttingsaw, extractor, fluidsolidifier, laserengraver, lathe, metalbender, wiremill, table | 0.017581 | 18270 | 907.89 |
| Electronic Circuit (LV) | 18 | none | assembler, blastfurnace, circuitassembler, compressor, cutter, cuttingsaw, extractor, laserengraver, lathe, macerator, metalbender, wiremill, table | 0.017830 | 13820 | 368.64 |
| Microprocessor (LV) | 20 | none | assembler, blastfurnace, chemicalreactor, circuitassembler, cutter, cuttingsaw, extractor, laserengraver, metalbender, wiremill, table | 0.020210 | 14480 | 156.35 |
| Good Electronic Circuit (MV) | 71 | Hammer TinAlloy, File TinAlloy, Screwdriver Gold, Wire Cutter Steel, Saw Steel; 15 kept | alloysmelter, assembler, circuitassembler, compressor, cuttingsaw, extractor, extruder, fluidsolidifier, lathe, macerator, metalbender, wiremill, table | 0.007278 | 32800 | 1499.76 |
| Good Integrated Circuit (MV) | 78 | Hammer TinAlloy, File TinAlloy, Screwdriver Gold, Wire Cutter Steel, Saw Steel; 17 kept | alloysmelter, assembler, circuitassembler, compressor, cuttingsaw, extractor, extruder, fluidsolidifier, lathe, macerator, metalbender, wiremill, table | 0.007508 | 37600 | 1212.56 |
| Integrated Processor (MV) | 21 | none | assembler, blastfurnace, chemicalreactor, circuitassembler, cutter, cuttingsaw, extractor, laserengraver, metalbender, wiremill, table | 0.020300 | 15160 | 124.22 |
| Advanced Circuit (HV) | 91 | Hammer TinAlloy, File TinAlloy, Screwdriver Gold, Wire Cutter Steel, Saw Steel; 17 kept | alloysmelter, assembler, blastfurnace, circuitassembler, compressor, cutter, cuttingsaw, extractor, extruder, fluidsolidifier, laserengraver, lathe, macerator, metalbender, wiremill, table | 0.022757 | 54300 | 1024.69 |
| Nano Processor (HV) | 21 | none | assembler, blastfurnace, chemicalreactor, circuitassembler, cutter, cuttingsaw, extractor, laserengraver, metalbender, wiremill | 0.029442 | 16200 | 106.52 |

\* Estimated sequential ticks: GT duration per run when known, otherwise
`PlanEnvironment.DEFAULT_MACHINE_TICKS` (200) for a machine run and 40 ticks per table step;
not overclocked and assuming one machine of each type.
\** One measured planner call per target in the test JVM after the fixture warm-up; caches
from earlier targets affect later rows, so these are single-run observations rather than a
benchmark.

Four registered circuit items in `itens.tsv` have **no recipe anywhere in the pack data**
(neither recording nor the decompiled GT/CoreMod jars): **Basic Electronic Circuit** (4470,
LV tooltip), **Advanced Integrated Circuit** (4842, HV tooltip), **Integrated Logic
Circuit** (4468, the old `Circuit_Basic` meta item orphaned when GTProxy replaced that
ItemList entry with IC2 Electronic Circuit), and **Processor Assembly** (4840, the old
`Circuit_Advanced` meta item orphaned by the IC2 Advanced Circuit override).
`RealCircuitPlansTest` checks that all four stay unplannable and report themselves missing;
they are the open circuit rows, not silently omitted.

### Tool material compared with alternatives (Vacuum Tube)

With equal stock abundance (100,000 ingots) the planner chooses **TinAlloy** for Hammer and
File, **Gold** for Screwdriver, and **Steel** for Wire Cutter and Saw; the tool costs in
the plan are the recipe raw items (Tin Alloy Ingots/Plates, Gold Rods, Steel
Plate/Rod/Screw/Saw Blade, sticks). When one candidate stock is made 100x cheaper the
planner switches only the tools that become cheaper, measured on the same plan:

| Stock boosted 100x | Chosen tools | Plan material cost |
|---|---|---:|
| none (baseline) | Hammer TinAlloy, File TinAlloy, Screwdriver Gold, Wire Cutter Steel, Saw Steel | 0.000705 |
| Steel | Hammer TinAlloy, File Steel, Screwdriver Gold, Wire Cutter Steel, Saw Steel | 0.000166 |
| Iron | Hammer TinAlloy, File Iron, Screwdriver Gold, Wire Cutter Iron, Saw Iron | 0.000618 |
| Bronze | Hammer TinAlloy, File TinAlloy, Screwdriver Bronze, Wire Cutter Bronze, Saw Bronze | 0.000514 |
| Aluminium | Hammer TinAlloy, File TinAlloy, Screwdriver Aluminium, Wire Cutter Aluminium, Saw Aluminium | 0.000514 |
| Gold | Hammer TinAlloy, File TinAlloy, Screwdriver Steel, Wire Cutter Gold, Saw Steel | 0.000603 |
| Nickel | Hammer TinAlloy, File TinAlloy, Screwdriver Nickel, Wire Cutter Nickel, Saw Nickel | 0.000514 |
| Silver | Hammer TinAlloy, File TinAlloy, Screwdriver Silver, Wire Cutter Silver, Saw Silver | 0.000515 |

The lower alternative material costs reflect the boosted stock fraction (the whole plan's
steel/aluminium inputs become cheaper), not a different recipe; the chosen-tool column is
the direct comparison. `RealCircuitPlansTest.comparesChosenToolMaterialWithAlternatives`
pins the baseline choices and the Steel/Aluminium switches.

## Server-tick planning for standing orders and upgrades

- `StandingOrders.tick` now submits each rule's planning request to the shared
  `OrderServer` `OrderWorker` (or an injected test worker) with immutable stock, fluid,
  tool and recipe-rule snapshots. The server tick only scans machines, prepares snapshots,
  submits and tracks pending rules; completion callbacks are drained by
  `OrderServer.tickServer()` under the same 5 ms `TICK_BUDGET_NANOS` as terminal orders.
  A completion is discarded when the server epoch changed, the rule was removed/edited/
  disabled (revision check), the controller/view changed, or the plan's inputs are no
  longer available. A pending map prevents a second plan for the same rule while one is in
  flight. `StandingOrdersAsyncTest` covers non-blocking tick, stale rule edit, and no
  duplicate plan.
- `ControllerJoin.JoinAutocrafting` implements the new `AsyncAutocrafting` seam.
  `order`/`requestOrder` submit one worker plan and return; the completion runs on the
  server thread, checks the shared token/generation, source readiness, target stock and
  inputs/fluids, discards stale answers, and executes exactly once through
  `CraftExecutor`. `OrderStates` returns `QUEUED` while in flight, refuses a second order
  for the same item, and keeps a planning failure for `UpgradeRun` to consume. `UpgradeRun`
  uses the async branch while keeping the old synchronous path for test fakes;
  `UpgradePlan`/UI preview still uses the read-only `plan` method outside the tick.
  `ControllerJoinTest` covers worker execution, no double order, stale answer discard, and
  the existing upgrade/rollback paths (updated to drain the worker).

## Complete circuit recording robot (`ProvaCircuitoReal`)

The old `receitas-reais` folder above remains the input of the legacy network tests
(`RealRecipesPlannerTest`, `RealRecipesToolTest`, `RealCircuitPlansTest`,
`RealRecipesBenchmarkTest`, `RealRubberFluidTest`, `RealFluidRecipeTest`,
`RealRecipesSmokeTest`, `RealRecipesMismatchTest`, `RealCellRecipesTest`). The dedicated
server robot in `docs/research/robots/ProvaCircuitoReal.java` now writes a complete
`versao=2` recording of the pack into `<server folder>/scc-gravacao` and plans all nine
circuits from raw stock with the typical early-game machine sets. `RealRecipes` detects
that format by `modelos.tsv.gz`; the legacy tests skip it with an assumption and
`RealRobotRecordingTest` replays the robot's nine plans exactly.

### What the robot records

Every file is written below `<server folder>/scc-gravacao`; the recording is kept below
60 MiB (the replay test reassembles total bytes and fails above `60 * 1024 * 1024`).

| File | Contents |
|---|---|
| `formato.tsv` | `versao\t2` |
| `itens.tsv` | 12 columns: item number, registry id, damage, NBT, display name, `maxDamage/damageable/maxStack`, container callback spec, item class, `ifluid` (0/1), capacity, `fluidSpec` (`fluid*amount*emptyNumber*returnsEmpty` or `-`), `hasContainer` (0/1). Item numbers are assigned by first use; container/fluid callbacks and presence are captured so table leftovers and cell/bucket recipes replay. |
| `receitas.tsv.gz` | Every crafting-table recipe of the loaded mod cache, in cache output-key order: `mesa\toutput*count\tingredients\ttools\tfluidIn\tfluidOut\trecipeId\tleftovers`. Ingredients are `;`-separated slots, `\t`-separated alternatives `num*count`; leftovers are recorded explicitly and are also recomputed by `RealRecipes` from the item callbacks. |
| `modelos.tsv.gz` | Every usable machine model of every discovered GregTech `RecipeMap` plus the known GT/EnderIO/Railcraft lists, furnace and AE2 inscriber indexes, ordered typical machines first: `machineType\tmapName\tordinal\thidden\tduration\teuT\tspecialValue\tspecialItemNumOr-\titemOutputs\tfluidOutputs\titemInputs\tfluidInputs`. Item/fluid outputs carry chance (`10000` = guaranteed); inputs carry slot, tool flag and alternatives. Furnace and inscriber recipes (which their indexes expose as `CraftRecipe` views) are converted to the same model shape, so the plans actually use `minecraft:furnace` instead of silently losing it. |
| `oredict.tsv` | `oreName\tnum*count;...` for every registered ore-dictionary name (including names with no stacks). |
| `estoque.tsv` | `num\tcount` for the robot's raw stock. |
| `maquinas.tsv` | `age\tmachineType\tvoltage\tpowered` for ULV, LV, MV and HV; each age is cumulative (ULV machines plus added LV, then MV, then HV machines). |
| `circuitos.tsv` | Six columns: `circuito\tlabel\ttargetNum\t1\tHV\ttier`; the machine environment used for all nine plans is `HV`. |
| `planos.tsv` | `resultado\tlabel\tpossivel\t0|1\tpassos\tn` followed by `passo\tlabel\tindex\ttimes\toutNum\toutCount\tmachine\trecipeId` lines, written when the robot finishes. |

The recording work is split across server ticks (table collection, model collection,
table writing, model writing, ore dictionary, stock, items, close); the constructor only
creates the folder, removes an old `planos.tsv`, writes the small metadata files and opens
the four recording writers. Item metadata (`num`) is captured only inside the budgeted
slices; a slice always makes at least one step so it finishes even under load.

Container rules in the mod/recording: a filled container whose callback names a separate
empty item uses that callback remainder as its empty container; crafting-table recipes use
the container callback and return leftovers, while GregTech machine recipes consume their
filled cell/bucket inputs and list returned cells/buckets explicitly as machine outputs.
`RealRecordingLoaderTest` covers the format, and `FluidContainerToolTest` covers the
callback/remainder and tool-versus-fluid-container cases.

### Player-like stock and machine sets

Stock (`ProvaCircuitoReal.buildRawStock`) is raw ore/dust material from the ore dictionary:
every `ItemStack` registered under an ore-dictionary name whose lower-case prefix is
`ore`, `raw`, or `dust` is added with count `100000` (one entry per stack identity; a stack
with a larger recorded stack size is normalized to one). The only non-ore/dust exception is
`Items.slime_ball` (`100000`): the Coated Circuit Board needs Sticky Resin/Glue and the
guaranteed furnace route is slime ball -> Sticky Resin (the centrifuge log-rubber route is
chance-based and is not treated as guaranteed). No ingots, gems, planks, logs, crops,
polymers or finished parts are seeded unless they happen to be registered under one of the
three prefixes. Water starts at `1,000,000 mB` in the plan tank; every plan gets a fresh
tank.

The cumulative machine sets (`TYPICAL_MACHINES` = `machinesForAge("HV")`, written to
`maquinas.tsv`) are:

- **ULV**: `minecraft:furnace`, `gregtech:gt.recipe.macerator`,
  `gregtech:gt.recipe.extractor`, `gregtech:gt.recipe.hammer`,
  `gregtech:gt.recipe.compressor`, `gregtech:gt.recipe.alloysmelter`.
- **LV adds**: `gregtech:gt.recipe.fluidsolidifier`, `gregtech:gt.recipe.wiremill`,
  `gregtech:gt.recipe.metalbender`, `gregtech:gt.recipe.lathe`,
  `gregtech:gt.recipe.extruder`, `gregtech:gt.recipe.cutter`,
  `gregtech:gt.recipe.cuttingsaw`, `gregtech:gt.recipe.assembler`,
  `gregtech:gt.recipe.chemicalreactor`, `gregtech:gt.recipe.mixer`,
  `gregtech:gt.recipe.distillery`, `gregtech:gt.recipe.fermenter`,
  `gregtech:gt.recipe.brewer`, `gregtech:gt.recipe.electrolyzer`,
  `gregtech:gt.recipe.fluidextractor`, `gregtech:gt.recipe.canner`,
  `gregtech:gt.recipe.centrifuge`, `gregtech:gt.recipe.chemicalbath`,
  `gregtech:gt.recipe.orewasher`, `gregtech:gt.recipe.thermalcentrifuge`,
  `gregtech:gt.recipe.polarizer`, `gregtech:gt.recipe.fluidheater`,
  `gregtech:gt.recipe.packager`, `gregtech:gt.recipe.unpackager`,
  `gregtech:gt.recipe.sifter`, `gregtech:gt.recipe.electromagneticseparator`,
  `gregtech:gt.recipe.autoclave`, `gregtech:gt.recipe.press`.
- **MV adds**: `gregtech:gt.recipe.circuitassembler`,
  `gregtech:gt.recipe.laserengraver`, `gregtech:gt.recipe.blastfurnace`,
  `gregtech:gt.recipe.arcfurnace`.
- **HV adds**: `gregtech:gt.recipe.vacuumfreezer`,
  `gregtech:gt.recipe.implosioncompressor`.

Voltages recorded in `maquinas.tsv` are 2048 for `circuitassembler` and
`chemicalreactor`, 128 for `laserengraver` and `blastfurnace`, 32 for the other ULV/LV
machines, 128 for the other MV machines and 512 for the other HV machines. Every machine
has one powered instance. The plan environment uses `onlyGivenMachines()`; all machine
types are also free-ghost-circuit machine types for the planner.

### Reviewer run

1. Build and deploy the robot on a dedicated GTNH 2.9.3 server (Java 8 / 17 as the pack
   requires). The robot class is package-private source under `docs/research/robots`, so
   copy it into the mod source, build, deploy, and remove the temporary copy afterwards:

   ```powershell
   Copy-Item docs/research/robots/ProvaCircuitoReal.java versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/craft/ProvaCircuitoReal.java
   cd versions/1.7.10
   .\gradlew build
   cd ../..
   Remove-Item versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/craft/ProvaCircuitoReal.java
   ```

   Install the built mod jar on the server, start the server, and let it stop itself after
   the robot finishes (the robot starts 20 server ticks after `FMLServerStartedEvent`, writes
   `<server folder>/scc-gravacao`, and calls `initiateShutdown`).

2. Check the server log. A clean run contains these lines (the circuit list is the nine
   labels in order; values in `<...>` vary):

   ```text
   [PROVA] GRAVACAO inicio pasta=.../scc-gravacao
   [PROVA] GRAVACAO pronta tabela=<n> modelos=<n> itens=<n> oredict=<n> estoque=<n> pasta=.../scc-gravacao
   [PROVA] PLANOS estoqueItens=<n> maquinas=40 ambiente=HV
   [PROVA] PLANO Vacuum Tube (ULV) possivel=true ms=<n> passos=<n> ...
   [PROVA] PLANO NAND Chip (ULV) possivel=true ms=<n> passos=<n> ...
   [PROVA] PLANO Electronic Circuit (LV) possivel=true ms=<n> passos=<n> ...
   [PROVA] PLANO Microprocessor (LV) possivel=true ms=<n> passos=<n> ...
   [PROVA] PLANO Good Electronic Circuit (MV) possivel=true ms=<n> passos=<n> ...
   [PROVA] PLANO Good Integrated Circuit (MV) possivel=true ms=<n> passos=<n> ...
   [PROVA] PLANO Integrated Processor (MV) possivel=true ms=<n> passos=<n> ...
   [PROVA] PLANO Advanced Circuit (HV) possivel=true ms=<n> passos=<n> ...
   [PROVA] PLANO Nano Processor (HV) possivel=true ms=<n> passos=<n> ...
   [PROVA] PLANOS terminados
   [PROVA] FIM falhas=0
   ```

   Every `PLANO` line must contain `possivel=true`, `faltamItens=[]`, `faltamFluidos=[]`
   and `checker=ok`; there must be no `[PROVA] ERRADO` line. The first plan is allowed to
   be cold; subsequent warm plans report their elapsed `ms=` and are expected below 200 ms.
   The robot plans each circuit on a daemon worker thread and polls it from the server
   tick, so a cold first plan does not hold the server tick.

3. Run the replay test against the recording folder. `RealRobotRecordingTest` loads the
   complete recording, checks the required files and the 60 MiB limit, rebuilds the same
   stock/environment/source, replays the nine plans, runs `PlanChecker`, and compares every
   step's times, recipe id, machine, output count and output number with `planos.tsv`:

   ```powershell
   cd versions/1.7.10
   .\gradlew test --tests "io.github.miguelsilvaporto.sccport.real.RealRobotRecordingTest" -Dscc.real.recipes="<path-to-server>/scc-gravacao" --console=plain
   ```

   Expected: `BUILD SUCCESSFUL`, XML report `tests="1" skipped="0" failures="0" errors="0"`,
   and nine `ROBOT <label> possible=true steps=<n> ms=<n>` lines in the test output. The
   unit tests for the format and container behaviour run without a recording:

   ```powershell
   .\gradlew test --tests "io.github.miguelsilvaporto.sccport.real.RealRecordingLoaderTest" --tests "io.github.miguelsilvaporto.sccport.craft.FluidContainerToolTest" --console=plain
   ```

   With a complete recording configured, the old legacy tests skip with the message
   `legacy network tests require an old receitas-reais folder; scc-gravacao is covered by
   RealRobotRecordingTest`; run those against the old folder when regenerating legacy
   answers.
