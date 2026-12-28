# Handover: real plans (task 82, then task 83)

Written when the work passed to another agent. Branch `agent/omp/real-plans`, last code commit
`ee02ce47` "Plan with one recipe graph that the game itself uses". There is no half-written code:
everything written is in that commit, and the tool rules below are designed but not started.

Paths: `P` = `versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport`,
`T` = `versions/1.7.10/src/test/java/io/github/miguelsilvaporto/sccport`,
`S` = `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad`.
The tasks with all rules: `S/port/task82.md`, `S/port/task83.md`.

## What is checked and what is not

- `ee02ce47` was compiled with javac directly and the packages craft, order and processing ran with
  JUnit directly: 475 passed, 0 failed, 0 skipped.
- **No Gradle build has run on the new code**: no spotless, no other test packages. The last full
  Gradle test run was on the state before (5897fe1d): 1685 tests, 0 failed, 17 skipped.
- The real-recipe planner and benchmark tests have **not** been run on the new code. Only the smoke
  test ran (it prints plans, it asserts little).
- No mutation checks (break the code, see the test fail) have been done for the new code.

## Task 82, point by point

1. **Merge of planner-search**: done in 611c0141. Compared the test names with planner-search: three
   are missing, `ForgeRecipesTest.forgingTableHasAllFiftyOneImplementedReactions` and
   `ProcessingEngineTest.extraPressAlready...` / `wrongOutputIsStoredButNotCredited`; they were renamed
   or changed on purpose on the integration side.
2. **Real recipes**: smoke plans are right, tests still open.
   - 4 Cupronickel Ingot in C3: possible, 1 step. 8 Iron Plate in C2: possible, 1 step.
     16 Copper Plate in C5: 1 step. 8 1x Copper Wire in C2: 1 step, no circuit.
   - `T/real/RealRecipesPlannerTest.java`: the Electronic Circuit tests **still assert the old
     answer** (Integrated Logic Circuit, Counter Sensor Location Card). Rewrite them for the new rule.
3. **Missing plan**: rule in code, own tests and documentation open.
   - `MissingKind`: RAW 1, MADE_ELSEWHERE 1e3, UNKNOWN 1e6, SYMBOL 1e9. `CraftPlanner.turnsBack`
     skips a recipe with a slot that could take the thing being made itself.
   - Missing now, Vacuum Tube: G1 1 Glass Tube; G2 and G4 144 mB molten.brass + 576 mB
     molten.steel; G3 1 Mold (Ball).
   - Missing now, Electronic Circuit (the normal way in all four: resistors, vacuum tubes, casing,
     board, red alloy cable): G1 2 Glass Tube, 1 Wood Plank, 3 Rubber Sheet; G2 and G4 144 mB
     molten.brass + 576 mB molten.steel; G3 1 Mold (Ball) + 18 mB super glue.
     G2 and G3 were last printed before `turnsBack` was added; print them again.
4. **Reference solver, 300 targets or more**: `T/real/RealRecipesBenchmarkTest.java` (600 targets) and
   `T/craft/RealReferenceSolver.java` are rewritten but **never run on the new planner**.
5. **docs/research/real-plans.md**: not updated. `docs/research/planner-choice.md` rules 1, 7 and 8 no
   longer describe the code either (the detour and placeholder rules are gone).

Also without a test yet: `MachineRecipeSource` gives a graph; circuits are not free in machines
without a circuit slot; `PlanEnvironment.DEFAULT` with an MV recipe; recipe tree and "available" list
use the machines of the network; `blockedByPath`.

## Later message 1 of the coordinator, in full

> The user asked how plans treat tools when the material is scarce; please add these cases to task 82 (planner), with tests that can fail.
> 1. Steel for exactly 10 circuits is stored, one tool (file, hammer, wire cutter) is missing and can be made of steel or of another stored material (iron, bronze, flint). The plan has to make the tool of the material the order itself does not need, so that 10 circuits stay possible; durability per material counts only when both ways leave the order possible.
> 2. Only steel is there: for 10 the plan says how much steel is missing INCLUDING the tool, and the "Max" button answers the true maximum with the tool counted (OrderMaxPlanner), not 10.
> 3. A machine that makes the part without the hand tool and is present in the network wins over making the tool.
> 4. A worn tool in stock is used first, and only as many new ones are planned as the order needs.
> 5. The preview and the recipe tree name every tool that is made, of which material, and what it costs; a tool that is only used is shown as used, not as consumed.
> Say in the report for each of the five what happened before and what happens now, on the REAL recipes for the Electronic Circuit in port/receitas-reais. Also: nothing of yours is committed since you took over at 20:10; commit what works now and after every step.

## Later message 2 of the coordinator, in full

> Addition to point 3 of my last message (tools in plans), from the user: a machine wins not only because it needs no hand tool, but also because it yields more.
> So compare per finished piece: output count per run, material used, chance and byproduct credit, and the material of the tool. Example: hammer 2 ingots -> 1 plate, bender 1 ingot -> 1 plate: the bender wins also when a hammer is in stock. The other way round, if the hand recipe yields more per material than the machine, material decides as everywhere else, and the tool's own material counts in full when it has to be made. Show it with real recipes of the pack (plates, wires, rods, bolts, dust from ore) for every machine a player has at LV, one test each, and list in docs/research/real-plans.md what is chosen and why.

## Tools: state in ee02ce47 (read from the code, no test of these cases yet)

- A tool made in the plan is charged by its wear only: `CraftPlanner.obtainTools` and
  `supplyMachineTool` take the material cost out of `rawCost` again. This contradicts "counts in full".
- `obtainTools` takes the first tool that can be made, sorted by material per use. If that tool uses
  up steel the order needs later, nothing goes back to try another material (case 1).
- Case 4: `selectToolCandidate` takes used tools first, then the one with the fewest uses left.
- Case 5: `ToolSummary`, `OrderPlanData.Tool` and the preview line `scc.gui.order.preview.tools` only
  carry counts per kind of tool, neither material nor cost. The tree marks tools with "(tool)".

### Design I was about to write

1. Made tool: keep its material in `rawCost`, and value it 0 in `consumeSelectedBlock` when
   `selected.fromProduced`. A stored tool stays charged by wear. `ensureTool` (lifts the cost ceiling)
   is then no longer needed. Check what this does to moulds, which are free today.
2. Case 1: if the search fails, or uses up a material a tool was made of, search once with every tool
   assumed to be there; what that takes (plus what it lacks) is what the order itself needs. Search
   again with tools made only of stock minus that need, and of anything only if this fails. Keep the
   better of the two plans. `aloneCache` and `aloneFailures` must not be shared between these searches.
3. Case 2: the same need for the collecting pass. `OrderMaxPlanner` already searches with real plans.
4. Case 5: note every made tool in the plan with count and material (difference of `taken` before and
   after, less the tools made for it), then plan data, codec (raise `VERSION`), preview and tree, in
   both languages.

## Measured (computer at 100 % load by other agents, so times are upper bounds)

| | before | ee02ce47 |
|---|---|---|
| Vacuum Tube G1 / G2 / G3 / G4 | 96-183 / 94-133 / 247 / 21 ms | 7165 / 5918 / 6207 / 400 ms |
| Electronic Circuit G1 / G2 / G3 / G4 | 0-1 ms (wrong plan) | 1216 / 765 / 1937 / 44 ms |
| Search nodes, Vacuum Tube G1 | not measured | 14468 before `blockedByPath`, 564 after |

- **"Before" does not hold for the game**: that speed came from a graph only the test class had.
- Possible orders in the last smoke run: 18 to 145 ms. Those for missing plans are far from the goal
  (median < 20 ms, worst < 500 ms). I did not find out where the time goes; the first question about
  missing things in a network also reads every output once (`madeSomewhere`, `missingWeights`), and
  the circuit plans that follow in the same run are faster.
- Building the graph of a network takes seconds once, then it is kept.
- Old benchmark on the old code: 300 targets, 57 possible, 242 impossible, 1 mismatch (G3 Bronze
  Screw, an error of the reference solver), 0 limits, median 5.8 ms, worst 1162 ms.

## What the next one must know

- The speed-up of the former agent was implemented only by the test class `RealRecipes`. It is now
  `P/craft/RecipeGraph.java`, used by `P/processing/MachineRecipeSource.java`.
- `CraftPlanner` makes two passes: a possible way (anything lacking is a failure), then `collecting`,
  which follows the recipe with the smallest gap. Inside it, `tryPossible` accepts the first way.
- Searches blow up through tools: hundreds of materials, and tools that need tools. `blockedByPath`,
  `possibleAlone` and `ToolWear.quickLife` are what keeps that small.
- `CraftReportRegressionTest.unrelatedStockDoesNotBlowUpLargePlan` has a 5 s limit and failed twice
  under load; the plan itself took about 110 ms of processor time and the test passes alone.
- `CraftPlannerTest.visitedNodeLimitIsReportedInsteadOfHanging` was changed: without the material the
  answer is now exact, so the limit is tested with enough stock, and the exact answer as well.
- Task 83: `ProcessingEngine` already brings output fluids into the network, keeps them pending and
  saves them; `ProcessingOrderJob.Step` needs an item as output; `MachineRecipeIndex` has
  `modelsForFluid` and `fluidOutputKeys`; the graph already has fluid nodes.
- Tools of mine in `S`, outside the repository and possibly gone after a restart: `rp.py` (compiles and
  runs tests without Gradle; `-r` adds the real recipes; `pkg:craft` or `real.Class#method`; output in
  `rp-out`), `bg.sh <seconds> <args>` (the same in the background, output in `rp.out`), `strip.py`,
  and `CraftPlanner.java.debug` / `RecipeGraph.java.debug` (the committed code with tracing).

## Next steps, in order

1. `.\gradlew.bat spotlessApply test --console=plain` from PowerShell in `versions/1.7.10`; repair; commit.
2. Rewrite the Electronic Circuit tests, then run planner, smoke and benchmark tests with
   `-Pscc.real.recipes=S/port/receitas-reais`; repair; commit.
3. Find out where the time of missing plans goes and bring it to the goal; commit.
4. Tools: the five cases and the choice by yield, with real-recipe tests for plates, wires, rods,
   bolts and dust from ore; commit after each.
5. The tests listed as open above, and mutation checks for every rule.
6. `docs/research/real-plans.md` and `docs/research/planner-choice.md`.
7. Full `spotlessApply build`, also once with the real recipes; count from the XML files; commit.
8. Task 83, not started: its steps 0 to 6 in `S/port/task83.md`. First goal: Vacuum Tube in G2 and G4
   possible from ingots in stock, by making the molten brass and steel as steps of the plan.
