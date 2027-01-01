# Fluid steps: real-fixture plans

The recording in `receitas-reais` contains recipes whose result is an item (60,134 table
recipes and 119,871 machine recipes). Fluid-only GregTech recipes are therefore not in the
recording. `src/test/.../real/RealRubberFluidTest.java` adds the smallest unrecorded fluid
recipes as fixtures and plans each rubber route with the real table/alloy/solidifier
recipes and real item keys:

- hand fixture: 3 Raw Rubber Dust + 1 Sulfur Dust -> 1 Rubber Bar in the crafting table
  (same items as the recorded alloy recipe; shapeless crafting time is the environment's
  table time = 40 ticks);
- real recorded alloy smelter recipe (`receitas.tsv.gz`, output 19044): 3 Raw Rubber Dust
  + 1 Sulfur Dust -> 1 Rubber Bar; fixture timing 100 ticks at LV;
- chemical reactor fluid fixture: 1 Raw Rubber Dust + 1 Sulfur Dust -> 144 mB
  `molten.rubber`, 200 ticks at LV;
- recorded fluid solidifier recipe (output 19044, tool 62563 Mold (Ingot)): 144 mB
  `molten.rubber` -> 1 Rubber Bar, fixture timing 20 ticks at LV; the Mold (Ingot) is in
  stock for all routes so the comparison is about the rubber recipe, not the mould.

`RealRubberFluidTest` produced these measured plans (material is the planner's cost in
stock fractions; the two raw materials are stocked 12 and 4 so 1 piece costs 1/12 or 1/4):

| Route | Raw Rubber Dust | Sulfur Dust | Time (ticks at LV) | Material cost | Steps |
|---|---:|---:|---:|---:|---:|
| Hand (table) | 3 | 1 | 40 | 0.5 | 1 |
| Alloy smelter | 3 | 1 | 100 | 0.5 | 1 |
| Chemical reactor + fluid solidifier | 1 | 1 | 220 | 0.3333 | 2 |

Conclusions from those plans:

- **Least material:** the chemical reactor + fluid solidifier route: one Raw Rubber Dust
  and one Sulfur Dust instead of three dust and one sulfur.
- **Least time:** the hand recipe (40 ticks); the single-step alloy smelter takes 100
  ticks, and the two fluid machine steps take 220 ticks in total.
- **Fluid conservation:** the chemical reactor step outputs exactly 144 mB, the solidifier
  consumes exactly 144 mB, and the finished plan has no fluid left or missing
  (`getFluidUsed().isEmpty()` and no missing fluids). The fluid-only step is a normal
  machine step of the item order; its plan step is carried by `OrderPlanData.Step` with
  fluid key and amount and by a fluid node in the recipe tree.

## Vacuum Tube in G2 from ingots

`src/test/.../real/RealFluidRecipeTest.java` adds two fixtures to the G2 recipe source:
1 Steel Ingot -> 144 mB `molten.steel` and 1 Brass Ingot -> 144 mB `molten.brass` in the
extractor (real GT recipe shape; the recorded file has no fluid-only results). With no
fluid in the network tank, the planner produces both fluids as intermediate steps and
finds a complete possible Vacuum Tube plan from the G2 ingot stock (the complete plan was
tested by the real-recipe test; it runs the recorded fluid solidifier steps for the
casting moulds plus the two fluid-only melting steps).

## Bounds and loops

`PlannerFluidStepTest` checks the general rules without the full pack: a fluid-only
intermediate, an item+fluid byproduct counted for a later step with leftovers left in the
network (`56 mB` from a `200 mB` byproduct less `144 mB` consumed), exact mB ceiling runs
(`250 mB` needs three `100 mB` runs and leaves `50 mB`), a fluid target plan, missing
machines reported as missing fluid, a self-consuming fluid loop (a recipe consuming the
fluid it makes is not used to create the first amount), mutual fluid loops ending with a
missing fluid instead of recursing, and fluid-carrying container item handling through the
existing planner paths.
