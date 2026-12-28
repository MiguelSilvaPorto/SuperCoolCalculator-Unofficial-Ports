# Planner choice: which recipe and what is missing

This note records the rule the 1.7.10 planner uses when several ways exist, and how it
follows the original Super Cool Calculator 1.7.3 (`CraftSim`, `MissingReasons`, seeds and
loops). Original sources are the decompiled 1.7.3 tree under
`scratchpad/scc/fonte-1.7.3/de/scc/calculator` (MIT, XxRonaldxX).

## 1. What the original does

- `CraftSim.check` copies the live stock into a `Sim`, removes the target key into `seed`
  and calls `resolve`. Stock is consumed first; when it is short the recipes of the key are
  tried (`resolveRest`).
- `CraftSim.candidatesFor` builds the usable recipes for a key and sorts them by
  `scoreOf`: fewer ingredient slots first, stock that covers an input is cheaper, missing or
  uncraftable inputs are penalized (+4 craftable, +40 not craftable, plus the needed runs),
  the current best recipe gets a bonus, machine priority and custom priorities adjust the
  score, and a recipe that is only a detour/unpack loop gets a large penalty (`loopOnly`
  +400, other `unpackDetour` +30).
- `resolveRest` tries the candidates on copies of the `Sim` and compares the resulting
  missing maps with `betterGap`:
  1. a gap whose keys intersect the active recursion path (`loops`) is worse than one that
     does not;
  2. an unpack detour (`unpackDetour` recipe whose sole consumed input appears in the gap)
     is worse than a normal gap;
  3. otherwise the smaller total number of missing pieces wins (`total`).
  A recipe that finishes with an empty gap is accepted; recipes that cannot finish return
  the remaining items and are merged into the gap of their parent.
- A recipe whose output is also an input is not treated as a normal recipe. `attemptOnce`
  checks `selfInput` (consumed seed) and `selfTool` (kept tool) against stock/lent/seed
  items and records `@seed:N` needs instead of recursing forever.
- `MissingReasons.dig` explains why an item is missing: it uses the analysis plan's best
  recipe first, tries up to 4 runnable recipes, prefers plain smelting, keeps the active
  path (`var4`) and a budget, reports `MACHINE` when no recipe can run, `RAW` when no recipe
  exists, `LOOP` when the active path is hit, and promotes the root cause to
  `ROOT_RAW`/`ROOT_MACHINE` when it is not the asked item.

## 2. Rule of this port

The 1.7.10 `CraftPlanner` compares complete candidate plans. Recipe list order never decides a
choice: recipe lists are indexed once per search, sorted by their canonical content signature
(output, machine type, timing, energy, ingredients, tools, fluids, chance outputs), and every
recipe of a step is evaluated. Fixed player choices (`RecipeChoices`: a fixed recipe id per
output or a fixed item per ingredient) are applied before the comparison: a fixed recipe is the
only recipe tried for its output and a fixed ingredient only accepts its chosen item. When the
fixed recipe cannot run, the plan says what is missing instead of silently falling back.

The comparison tuple, in order:

1. **A way that can be done now wins.** `possible` (no missing item or fluid) is the first key.
   A machine recipe is only a possible way when at least one machine of its type stands on the
   network, is powered (`MachineTarget.powered()`) and its voltage reaches the recipe EU/t; a
   machine that is absent or unpowered is unavailable, so a hand recipe wins over it. When no
   way is possible the plan reports what is missing, following the original `betterGap` idea:
   - a way whose added missing items contain a key on the active recursion path (a loop) is
     worse;
   - an unpack detour (the recipe's sole consumed input has a recipe that consumes this
     recipe's output, and that input is in the gap) is worse;
   - an **unmakeable missing item** is worse than a missing raw material: items that are pack
     placeholder symbols (`dreamcraft:CircuitLV`/`CircuitULV` and similar `Any ... Circuit`
     names) or that have recipes in the source which could not produce them (for example a
     press recipe when no powered press is on the network, or a loop) are counted here. This is
     why a recipe needing `1x Any LV Circuit` loses to a real recipe needing two missing raw
     items, and why the missing list shows the raw materials (copper, glass, redstone, steel)
     rather than a placeholder;
   - then the lower total number of missing pieces/fluids wins.

2. **The least raw material wins.** Raw material is measured against the current stock:
   - for every non-tool item taken from the initial storage, add `taken / max(1, stock)` (the
     fraction of that material's stock that is consumed). For example, taking 2 iron from 1000
     costs `0.002`; taking 1 copper from 2 costs `0.5`. Different raw materials are therefore
     compared by how much of their stock is used, not by adding unlike item counts. Fluids are
     measured the same way: `mB used / max(1, stock mB)`. A missing fluid is a missing piece.
   - a made tool is charged its whole material: items used to craft it stay in the plan cost
     and the tool is kept in `itemsLeft` (reusable tools use it again). A stock tool is only
     worn: each use costs `materialValue / usesOfTool` and the tool is not counted as consumed
     or returned. In a plan where the order itself needs the same material, the order's need
     is reserved first: a missing tool may only use what is left, or another stored material
     (iron, bronze, flint, ...); with only steel stored, the missing steel includes the tool
     and the Max button returns the true maximum for that stock. A reusable kept tool
     (electric tool or catalyst) wears nothing; a kept machine tool such as a mould, extruder
     shape, lens or programmed circuit is crafted once and kept.
   - what a recipe returns lowers its cost. Guaranteed extra item outputs are added to the plan
     (usable by later steps and present in `itemsLeft` when left over) and credited at their
     material value while unconsumed. Chance outputs are credited with their expectation
     (`count * chance / 10000 * materialValue`) and chance fluid outputs with
     `mB * chance / 10000 / max(1, stock mB)`; a chance result is **never** added to produced
     items, `itemsLeft` or a promised amount. Guaranteed fluid outputs are added to produced
     fluid for later steps and credited at their fluid-stock fraction while unused. Container
     remainders (an empty bucket from a filled bucket) are returned to produced items but are not
     counted as a recipe return credit (this keeps a filled container from looking free); a
     declared recipe return (for example a chemical reactor giving back an empty fluid cell or a
     fluid) is credited.
   - when the stock-fraction material costs tie, the lower total number of stock items taken
     (`materialTaken`) wins.

3. **Among equal material, sooner wins.** Time is counted as work divided by the workers that
   can do it:
   - table/crafter work: `time = (crafts + busyWork) / sum(capacity_i / ticksPerCraft_i)` over
     the calculation crafters on the network. A Basic crafter is 40 ticks per craft and 1
     parallel lane; Red Dwarf 20/2, Yellow Star 10/4, Blue Giant 5/8, Neutron Star 2/16,
     Singularity 1/64. `busyWork` is the crafts already queued on those crafters, so three
     crafters busy for 1000 crafts each make a table recipe wait 40013 ticks for one craft.
     With no crafter profile the table fallback is one worker at 40 ticks per craft.
   - machine work: a recipe runs at the machine voltage; if a machine is overclocked
     (GregTech rule: while `recipeEU * 4 <= machineVoltage`, EU/t is multiplied by 4 and the
     duration divided by 2, at least 1 tick). One recipe run's wall time is divided by all
     powered machines of that type that can run it: `time = runs / sum(1 / overclockedDuration_i)`
     (two identical machines halve the time). A recipe with no timing metadata uses 200 ticks.
     Step times are summed for the plan.

4. **Energy breaks a time tie.** One machine run costs `overclockedEU/t * overclockedDuration`
   EU (an MV overclock uses 4x power for half the time, so twice the energy). The plan sums
   the weighted energy of all runs and steps; table crafting uses no energy. Lower wins.

5. **Tool wear, then fewer crafts/steps.** Tool wear fraction (sum of `uses / toolUses`) is the
   next key, then total craft runs, then step count. The recipe content signature is the final
   deterministic tie-break, so every permutation of recipe order gives the same answer.

6. **Tools by hand, made once.** When no machine can do a step, a hand tool (hammer, file, saw)
   is used; if it is missing but its material is present, the cheapest possible recipe that
   produces a matching tool variant is planned once, the tool is reused for all uses (and
   across steps/orders from storage), and only its wear fraction is charged. Moulds, extruder
   shapes, lenses and programmed circuits held by a machine are supplied the same way: the
   recipe's kept tool is matched against recipes by output pattern, crafted once, kept in
   `itemsLeft` (or already present in `machineTools` when a machine holds it), and reused; they
   are never asked for as missing when steel/stock exists to make them. A machine without a
   free circuit setting holds its programmed circuit as a kept tool; a machine that already
   holds the circuit reports it in `heldTools` and no extra circuit is planned.

7. **A recipe that needs an item nobody can make loses.** The missing quality in rule 1 and the
   kept-tool search in rule 6 cover the pack's hidden placeholder symbols (`dreamcraft:CircuitLV`,
   `CircuitULV`, and similar `Any ... Circuit` names), unknown items with no recipe and none in
   stock, and any intermediate whose recipes exist but cannot run (unpowered/absent machine or a
   loop). Gatherable raw materials (ingots, dusts, logs, ores, fluids) are preferred to unknown
   symbols, and `turnsBack` rejects a way that turns the asked circuit back into itself
   (`Electronic Circuit -> Programmed Circuit -> Electronic Circuit`). The missing plan always
   lists the raw materials that are really missing, never a placeholder; tests:
   `CraftPlannerTest.missingPlanPrefersGatherableRawMaterialOverUnknownAndSymbol` and
   `CraftPlannerTest.missingPlanNeverTurnsACircuitIntoItselfAgain`.

8. **Loops and budget.** A recipe whose dependency reaches the same key again (directly or
   through a chain) is rejected; the unpack-detour rule remains as in the original. The
   recursive search stays bounded by `MAX_DEPTH`, `MAX_STEPS`, `MAX_VISITED_NODES`; small plain
   graphs also run a bounded exact state search (`EXACT_*`: 16 keys, 48 recipes, 6 slots,
   amount 16, stock 64, 8000 states) that now compares the same weighted material, time and
   energy (including machine recipes), and larger orders keep the bounded recursive result.
   A limit returns the matching `PlanProblem` (never missing materials).
## 3. Packed/unpacked example

The network has wood for a chest; the chest needs `4 logs, 4 planks, 1 flint`. Flint needs
`3 gravel`; gravel has the recipe `9 gravel -> 1 compressed gravel` and compressed gravel
has `1 compressed gravel -> 9 gravel`.

Trying the unpack recipe while gravel is on the active path leads back to gravel. It is a
loop (and an unpack detour), so it is rejected instead of being reported as
`1x Compressed Gravel` because 1 is less than 3. The plan reports `3x Gravel` and keeps
the log/plank/flint steps it already planned. The same logic applies to blocks, nuggets,
dusts and several compression levels in either recipe order: the base item amount is
reported, never the packed item that only leads back to it.

## 4. Limits

The planner stays bounded (`MAX_DEPTH`, `MAX_STEPS`, `MAX_VISITED_NODES`). When a limit is
reached it returns the matching `PlanProblem` (`DEPTH_LIMIT`, `STEP_LIMIT`,
`VISITED_LIMIT`, `ARITHMETIC_OVERFLOW`); `OrderKeys.reasonKey` tells the player
"search too large" (`REASON_TOO_COMPLEX`). A limit is never reported as missing materials
and a limit result has no partial missing list.

## 5. Measurements

`OrderPlannerScaleTest` builds 60,000 generated recipes (28 chain layers with 20 recipes
each, filler recipes up to 60,000, a material-NBT tool recipe with 100 uses and the target
that needs the chain item plus the tool) and plans amounts 1, 64, 4096, 256000, 1000000 and
the largest allowed order amount (`OrderLimits.MAX_AMOUNT` = 1,000,000). Every plan has
30 steps (28 chain steps, one batch tool-craft step and the target step), correct step
counts and tool counts; the time is the best of three runs on the development machine
(2026-12-27, other builds were running, so absolute milliseconds vary):

| Amount | Plan time (ms) | Steps | Tools crafted | Tools broken | Tools returned |
|---:|---:|---:|---:|---:|---:|
| 1 | 23.845 | 30 | 1 | 0 | 1 |
| 64 | 27.052 | 30 | 1 | 0 | 1 |
| 4,096 | 31.142 | 30 | 41 | 40 | 1 |
| 256,000 | 30.501 | 30 | 2,560 | 2,560 | 0 |
| 1,000,000 | 30.565 | 30 | 10,000 | 10,000 | 0 |
| max allowed (1,000,000) | 32.953 | 30 | 10,000 | 10,000 | 0 |

The time is essentially flat in the amount because tool wear is consumed in blocks (one
container simulation per distinct tool state, then arithmetic blocks), stock is kept as an
overlay on the original snapshot instead of copying the full stock map per branch, and
sub-results that did not touch stock, fluids, tools or the active path are remembered in a
per-search memo. The 200-step plan over 50,000 recipes in `MachineRecipeSpeedTest` stays
under its 50 ms limit as well. `CraftHugeOrderTest` also runs a 1,000,000-item order with
10,000 tools in portions through `CrafterJob` and rolls back to the exact input counts when
the output space is refused.

## 6. Choice tests

All fixtures use GregTech-like numbers: LV = 32 EU/t, GT standard overclock (4x EU/t, /2
duration), Basic crafter = 40 ticks/craft and 1 lane, table fallback 40 ticks/craft.
`PlannerChoiceCostTest` and `PlannerCircuitChoiceTest` run the competing fixtures in the recipe
orders listed below (all permutations for the small two/three-recipe fixtures); `PlannerExhaustiveChoiceTest`
enumerates every combination of competing recipes on small sets and checks the chosen plan has the
minimum reference cost and cannot be beaten by another way. `PlannerFixedChoiceTest` checks that
a fixed recipe/ingredient choice always wins.

| Case | Fixture and orders | Chosen way | Exact material used |
|---|---|---|---|
| 8 iron plates, hammer vs bender, hammer in stock | Table: 2 iron + hammer (100 uses, 6 iron craft); bender: 1 iron, 100 t, 24 EU/t; all 6 orders of hammer craft/plate/bender | Bender (`gregtech:bender`) | 8 iron ingots from stock; hammer untouched, 0 hammer crafts, 8 plates left |
| Bender missing / bender present but unpowered | Same recipes, `noMachines` and bender `powered=false` | Hammer table recipe | 16 iron + 1 stock hammer taken, 1 hammer returned worn 8/100, 8 plates |
| Hammer missing but craftable | Same, no machines, stock iron only | Hammer table recipe | 1 hammer crafted (6 iron) + 16 iron for 8 plates = 22 iron; 8 plates + worn hammer |
| 16 copper plates with bender, hammer missing but craftable | Copper plates: hammer 2 copper + craftable hammer vs bender 1 copper, 100 t | Bender, no hammer needed | 16 copper ingots; 0 hammer, 0 missing pieces, 16 plates |
| 8 iron rods, file vs lathe | File: 1 iron + file (100 uses); lathe: 1 iron, 100 t, 24 EU/t, returns 1 tiny dust | Lathe | 8 iron ingots; 8 rods + 8 tiny dust returned (dust credit .08); file unused |
| Same rods without lathe | `noMachines` | File table recipe | 8 iron + 1 file taken; 8 rods; file returned worn 8/100 |
| Assembler equal to table vs free crafters | Both 1 iron + 1 redstone -> 1 part; assembler 100 t, 24 EU/t; table fallback 40 t; three free Basic crafters = 13.3 t for one craft; all orders | Crafting table | 4 iron + 4 redstone for 4 parts |
| Three crafters busy | Three Basic crafters each queued 1000 crafts; same recipes; all orders | Assembler | 1 iron + 1 redstone for 1 part; table waits 40013 t vs 100 t |
| Assembler saves material | Table 2 iron + 1 redstone, 40 t vs assembler 1 iron + 1 redstone, 500 t, 24 EU/t; all orders | Assembler (material wins over slower time) | 4 iron + 4 redstone for 4 parts (table would use 8 iron) |
| Rubber: hand, extruder, chemical reactor returning cell + fluid | Hand 2 raw rubber + 1 sulfur; extruder 1 raw rubber + kept shape, 80 t; chemical 1 raw rubber + 1 water cell, 120 t, returns 1 empty cell + 1000 mB water; stock 100 each item, 1,000,000 mB water; all 6 orders | Chemical reactor | 1 raw rubber + 1 water cell; 1 sheet + 1 empty cell left; material .009 vs extruder .010 and hand .030 |
| Same rubber without machines | `noMachines` | Hand table | 2 raw rubber + 1 sulfur for 1 sheet |
| Vacuum Tube with Mold (Ball) | Fluid solidifier: 1 glass + kept mould, 60 t; mould craft 2 steel; stock glass/tin/steel | Fluid solidifier | 1 mould craft (2 steel) + 4 glass; 4 tubes + 1 mould left; with mould in stock no steel spent |
| Steel ingots with Mold (Ingot) | Fluid solidifier: 1 iron + kept mould, 60 t; mould craft 2 steel plates | Fluid solidifier | 1 mould craft (2 steel plates) + 3 iron; 3 steel ingots + 1 mould left |
| Programmed circuit in machine | Assembler recipe needs kept circuit; circuit craft 1 iron + 1 redstone | Assembler + circuit craft | 3 runs use 3 iron + 1 circuit craft = 4 iron + 1 redstone; machine already holding circuit: 3 iron only |
| Electronic Circuit, 0 machines | Fixture: 2 table, 11 assembler, 1 circuit assembler, placeholder-accepting recipe, press placeholder recipes; 0/16 machines; stock 1000 of copper/tin/iron/glass/redstone/carbon/steel; forward, reverse, placeholder-first, table-first, assembler-first and 6 shuffles | Better table recipe T1 | 3 copper wire+1 redstone recipe -> 3 copper + 1 redstone; 1 circuit |
| Electronic Circuit, some machines (bender, assembler, alloy smelter) | Same fixture | Assembler A0 (1 vacuum tube -> 1 circuit, 100 t) | Vacuum tube from its table recipe: 1 glass + 1 copper; 1 circuit |
| Electronic Circuit, all 16 LV machines | Same fixture, all 16 machine types (no press) | Circuit assembler (1 vacuum tube, 20 t) | Vacuum tube in fluid solidifier with mould crafted once (2 steel): 1 glass + 2 steel; 1 circuit + 1 mould; mould in stock reuses without steel |
| Empty stock circuit / placeholder missing | Empty stock, all environments; separate fixture bad recipe 1 placeholder vs real recipe 2 raw | Real recipe, never placeholder | Missing raw materials only (e.g. copper/glass/steel); placeholder keys absent; separate case reports 2 raw, not 1 placeholder |
| Circuit with 60,000 recipes and 16 machines | Same all-machine fixture plus 59,976 filler machine recipes via `MachineRecipeSource` | Circuit assembler | Same material as all-machines row; 3 timed plans, target under 0.5 s |
| Fixed choices | Plate fixture fixed to hammer with bender present; ingredient fixed to copper while iron is cheaper; fixed bender with no power | Fixed hammer / fixed copper / missing plate | 16 iron + stock hammer; 1 copper; no fallback table step |
| Raw-material stock fraction | 2 iron (stock 1000) vs 1 copper (stock 2) | Iron recipe (2/1000 = .002 < 1/2 = .5) | 2 iron |
| Tool wear divided by uses | 5 uses with 100-use tool vs 10-use tool, both 6-iron craft | 100-use tool | 1 tool craft (6 iron) + 5 base; long tool returned worn 5 |
| Chance outputs | 50% gold byproduct vs none; 50% fluid return vs none | Recipe with chance output (expectation credit); no gold in `itemsLeft` | Ore taken once, dust left; water 1000 mB used; no promised gold |
| Missing hammer count | 16 copper plates with hand recipe, hammer missing and no hammer recipe, no machines | Hand recipe, impossible | Missing reports **1 hammer** (not 16); copper stock does not turn the missing tool into 16 pieces |
| Energy tie-break | Two machine types in LV, both 100 t, 24 EU/t vs 31 EU/t, same input; both orders | 24 EU/t machine | 1 ingot for 1 plate; 2400 EU beats 3100 EU at equal time |
| Fluid input counts | 1 iron + 1000 mB water vs 2 iron | Fluid recipe (.011 vs .02) | 1 iron + 1000 mB water |
| Overclocking and machine count | Same recipe on 1 LV vs 2 LV; same recipe LV vs MV (128 V) | 2-machine recipe; MV overclocked recipe | Same 10 ingots/plates; MV uses 96 EU/t for 100 t (9600 EU) vs LV 24 EU/t for 200 t (4800 EU), time wins |
| Exhaustive combinations | Plate (3 recipes, 6 perms), rods (2), assembler equal (2), busy (2), saving (2), rubber (3, 6 perms), circuit (2 wire x 2 tube x 15 target = 60 combinations x 3 environments) | Matches reference minimum in every combination | Chosen plan, `itemsTaken`, `itemsLeft` and missing map equal the exhaustive best way |

## 7. Faults that make the tests fail (mutation checks)

Each rule was deliberately broken once, the named test was run, the failure was observed, and
the code was restored before the next check:

| Rule broken on purpose | Failing test |
|---|---|
| Invert the material cost comparison in `Quality` | `PlannerChoiceCostTest` (8 of 17 failed: plates, rods, assembler saving, rubber, fluid input, chance, stock fraction, tool material) |
| Ignore `powered` in `PlanEnvironment.machineTiming` | `PlannerChoiceCostTest.benderMissingFallsBackToHammerWithItsWear` |
| Ignore queued crafter work in `PlanEnvironment.tableTicks` | `PlannerChoiceCostTest.busyCraftersLetAFreeAssemblerWin` |
| Drop the unmakeable-placeholder quality key | `PlannerCircuitChoiceTest` (placeholder ranking and empty-stock missing) |
| Ask for one tool per craft instead of dividing by tool uses | `PlannerChoiceCostTest.hammerMissingButMakeableIsCraftedOnceAndReused` and tool-wear test |
| Do not credit recipe returns | `PlannerChoiceCostTest` (rods dust, rubber cell/fluid, chance expectation) |
| Charge the tool's whole durability instead of uses/durability | `PlannerChoiceCostTest.toolMaterialIsCountedDividedByItsUses` |
| Keep only the last machine's rate instead of summing rates | `PlannerChoiceCostTest.machineVoltageOverclocksAndMachineCountDividesTime` |
| Ignore a fixed recipe id | `PlannerFixedChoiceTest` (fixed recipe wins, unavailable fixed recipe, order planning overloads) |
| Ignore a fixed ingredient item | `PlannerFixedChoiceTest.fixedIngredientChoosesItsItemEvenWhenAnotherAcceptedItemIsCheaper` |
