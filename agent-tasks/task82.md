# Task: join the planner that knows the real recipes, and finish it

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3. An agent before you ran out of time after three hours. Its work is on branch `agent/omp/planner-search`: commit 0881cf4 (choices by material, time, energy and tool wear) and d229052 (UNFINISHED: free machine circuits, reachability test, reference solver, loader for the real recipes, `docs/research/real-plans.md`). Your worktree starts from the integration branch, which went on meanwhile (GregTech circuits, one recipe at a time in a machine, byproducts carried through a plan, precious items never used up, sounds, sparks).

You have a limit of four hours. COMMIT after each step below, so nothing is lost; if time gets short, stop starting new things and write down what is open.

1. `git merge agent/omp/planner-search`. About 13 files conflict (`CraftPlanner`, `CraftRecipe`, `RecipeIdentity`, `OrderPlanning`, `OrderServer`, `OrderMaxPlanner`, `GregTechRecipes`, `MachineRecipes`, `MachineTarget`, `NetworkMachines`, `ProcessingOrderJob`, `RecipeNbt`, `TaughtRecipe`). Keep the integration branch's classes, messages, windows and tests for choices, circuits, special items and byproducts, with the cost rules, reachability test and speed of the other branch. There must be only one version of each thing. `ToolLogic.precious` must stay in every place that takes from the stock. No test of either side may be lost or weakened. Build, all tests, commit.
2. The real recipes (read only): `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\port\receitas-reais`, passed as `scc.real.recipes`. Run the planner, smoke and benchmark tests on them. These must be right: 4 Cupronickel Ingot in C3 (possible, one step), 8 Iron Plate in C2 (possible), 16 Copper Plate in C5 and 8 copper wire in C2 (no circuit crafted), Vacuum Tube and Electronic Circuit in G1 to G4. Commit.
3. What the player reads when something is missing. For the Electronic Circuit the unfinished work says "missing 1 Counter Sensor Location Card", an exotic thing without a recipe, because that is one single missing item. The normal way (resistors, vacuum tubes, casing, board, red alloy cable) tells the player what to do. Choose the missing plan by what can be made or gathered: an item with no recipe at all and none in stock is far worse than raw material such as ingots, dusts, logs and fluids that can be made; a plan that turns things back and forth (circuit to programmed circuit to circuit) is never offered. Write the rule down, test it on both targets, and print the new plans for G1 to G4.
4. Agreement with the slow reference solver on at least 300 random targets: possible or not, and material used. Goal: no wrong answer, below 1 % limits, median below 20 ms, worst below 500 ms. Give the real numbers, also if they miss the goal. Commit.
5. Update `docs/research/real-plans.md`: each plan as it is now. No statement in it that a test does not show.

Another agent makes fluids into steps of a plan after you, in the same worktree; do not start with that. Others work on storage speed (`storage`, `vault`), sharing between machines (`ProcessingOrderJob`) and reported faults; keep changes there small.

Also learnt: `mergeItemStack` ignores the limit of a slot and loses the rest; work outside the main thread must run on a thread named exactly `Server thread` when it asks items of other mods.
Traps already met this night, do not repeat:
- a tile entity must not ask the world for a block in `validate` or `readFromNBT` before `World.blockExists` (`LoadingBlocksTest`);
- the tier must be known before the content is read after a restart (`VaultReloadTest`);
- no client class in common code (`ServerSideTest`); no own interface method with the signature of a Minecraft method (`RenamedMethodsTest`);
- `@SubscribeEvent` only on methods that take an Event; server starting and stopping are no such events (`SubscribedEventsTest`);
- `posY` of the player is the height of the eyes in his own game and of the feet on the server;
- a window laid out at its real place must not be translated again; long tooltips have to be wrapped; a window must not pause the game;
- two window numbers must never be the same: look at `SccPort` and `TerminalGuiHandler`; two recipes must not have the same ingredients;
- no setting, button or text without code behind it; drawing restores light, depth, blend and texture state.

Items, fluids and energy must never be lost or doubled: full output, broken block, chunk unload, restart in the middle of work. A test for each. Commit after each step, each step has to work by itself. Leave the packages of others alone.
Hard rules, each one broke the mod before: no client class in common code (`ServerSideTest`: the dedicated server crashed); no method in an interface of ours with the name and parameters of a Minecraft method (`RenamedMethodsTest`: chests were changed without being saved); in Forge's `ISpecialArmor`-like calls check whether answers of several objects are added up; windows are drawn in front of item icons (depth); no chunk loading, no work per tick when nothing happens, icons registered on every reload, items never lost or doubled when a window closes, a block breaks or a chunk unloads. An effect or button that is shown but does nothing is a bug. Keep changes to shared files small; other agents work at the same time.

## Rules

- You work in your own git worktree. Another agent works on another branch at the same time: touch only the files your
  task needs. Change files only inside this worktree. No git push, no merge, no other branches, no git settings.
- Read `CONTRIBUTING.md`, `SCOPE.md`, `docs/WORKFLOW.md` and the `storage` package first. Reuse `ItemKey` and
  `StorageLogic`; do not copy them. Do not delete or weaken existing tests or any build check.
- Code, textures and texts of the original mod 1.7.3 may be used (MIT, XxRonaldxX). Keep the credit: a header in files that take over code, and `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt` listing the files copied. Nothing from a newer version.
- Do not start the game or a server: the reviewer does that. The computer is also running the game, so run one Gradle
  build at a time and prefer `./gradlew test --console=plain` while you work.
- At the end run `./gradlew spotlessApply build` in `versions/1.7.10` until it passes, and read
  `build/test-results/test/*.xml` for the number of tests that really ran. Do not commit `build`, `run`, `.gradle`.
- Tests must be able to fail: for each important rule, break the code on purpose, see the test fail, restore it.
- Commit on the current branch with a clear message.

## Final answer

What was done, the exact number of tests (run, failed, skipped), which defects you tried and which tests caught them,
bugs found, and an honest list of what you did NOT test. A passing build is not proof that it works in the game.