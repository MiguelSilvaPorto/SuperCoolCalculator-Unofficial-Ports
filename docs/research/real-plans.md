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
