# Task: the planner must choose between hand and machine like a good player

A Minecraft 1.7.10 mod for GT New Horizons. This branch already holds the finished work of another agent on the same part: read its commits first (`git log main..HEAD`), build on them, and keep everything working. You continue the order planner. The player's demand for GT New Horizons, in his order of importance:

1. A way that can be done now beats one that lacks something.
2. Then the least MATERIAL. A GregTech machine often gives more for the same (plate: hammer 2 ingots -> 1 plate, bender 1 -> 1; rods, wires, gears, rubber sheets, the basic circuit). If the machine for it stands on the network, the calculator must use it.
3. Equal material: the way that is done sooner, with the energy cost as tie break. Many assembler recipes do the same as the crafting table, only slower and with energy: there the crafting table wins. If the crafters are busy for long, a free machine may win: count time as work divided by the crafters or machines that can do it.
4. No machine for it: tools by hand, including making the tool first when it is missing and its material is there (one hammer, one file, one saw, reused). The material of a tool counts divided by the uses it has, not as a whole.

Now `MachineRecipeSource.recipesFor` returns table recipes first and `CraftPlanner.ensureAvailable` stops at the first one without missing items, so the hand way always wins and wastes material.

Seen on the real server with all LV machines on the network (test map, 60000 recipes); each must be right afterwards and be a test:
- 8 iron plates: the plan took the forge hammer machine although the bender uses less iron.
- Electronic Circuit (`IC2:itemPartCircuit`): the plan is refused with "missing 1x Any LV Circuit" (`dreamcraft:CircuitLV`, "Any ULV Circuit" `dreamcraft:CircuitULV`). These are placeholders of the pack: their only recipe is one in the press, players do not have them, NEI hides them or shows them as symbols. A way that needs an item nobody can make must lose against the real recipes (vacuum tubes, resistors, wires; 11 assembler recipes, 1 circuit assembler recipe, 2 table recipes), also when it lacks fewer pieces. Always answer what is really missing.
- The same plan took 7 to 9 seconds. Target: below half a second for this circuit with 16 machines.
- Vacuum Tube: "missing 1x Mold (Ball)", steel into ingots: "missing 1x Mold (Ingot)". Moulds, extruder shapes and lenses that a machine only holds were asked for although they can be made from steel; make them once as part of the plan, keep them, and reuse those in storage. The same for programmed circuits in machines without a free circuit setting.
- 16 copper plates with a bender on the network: "missing 16x Hammer". One hammer would do, and the bender needs none.

Build it: a cost made of raw material (items brought back to what is really taken from storage; different raw materials are compared by how much of them is used against the stock, write the rule down), time (table and crafter speed per tier; machine duration at the machine's voltage with overclocking, number of machines), energy, tool wear. Compare all recipes of a step, not only the first, with a search budget that keeps large orders fast; fixed choices of the player (`agent/omp/recipe-choice`) always win. Fluids count too, and what a recipe returns (chemical reactor rubber returns a fluid cell or fluid) lowers its cost. Chance outputs count with their expectation, only guaranteed amounts may be promised.

Tests with GregTech-like numbers, each in every recipe order: plate with hammer against bender; bender missing; hammer missing but makeable; bender present but no power; rods by file against lathe; assembler equal to table; assembler that saves material; three crafters busy; rubber by hand, extruder and chemical reactor with returned fluid; a full basic circuit with 0, some and all machines. For each assert the chosen way AND the exact material used, and that nobody else's cheaper way exists (exhaustive search on these small sets). Write a table of all of them in `docs/research/planner-choice.md`.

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