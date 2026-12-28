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

## Benchmark against the slow reference solver

`RealRecipesBenchmarkTest` runs the seeded random-target comparison against
`RealReferenceSolver`. A 30-target seeded run on this machine (`scc.real.benchmark.count=30`,
seed `97287841`) reported:

```text
REAL BENCH seed=97287841 targets=30 possible=13 impossible=17 wrong=0 limits=0
provenLeastMaterial=1 cheaperThanReference=0 referenceGaveUp=6
medianMs=100.90 p95Ms=2081.30 worstMs=12732.50
```

Wrong answers: 0. Limits: 0. The time goal (median below 20 ms, worst below 500 ms) is not
met by this run; the slowest sampled target was a G2 Medium Voltage Super Buffer missing
plan (12.7 s), and the median was 100.9 ms. This is the measured result, not a claim of
meeting the time target.
