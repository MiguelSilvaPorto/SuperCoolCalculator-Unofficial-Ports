# Task: fluids as steps of a plan

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3. The planner can use a stored fluid, but it cannot MAKE one: 14,061 GregTech recipes give only a fluid, more give a fluid beside an item. So rubber by chemical reactor, acids, plastics, molten metal for the solidifier cannot be planned. The player asked for exactly this: rubber through the chemical reactor, fluid that is left over goes back into the network.

0. First run `git merge agent/claude/recipe-bar` here. That branch has its own joined version of the fixed choices (`RecipeChoices`, `RecipeIdentity`, order tree and picker, `CraftChoiceTest`, `CraftChoiceRandomTest`), of `AvailabilityChecker` and of the order server; this branch made a second version of the choices. Keep ONE: the integration branch's classes, messages and tests, with the cost rules, machine model and speed of this branch. No test of either side may be lost or weakened. Commit the merge before going on.
1. A fluid may be an intermediate step at any depth, from a recipe that gives only a fluid or a fluid beside other things. Items and fluids share one search, one stock, one cost; loops between fluids (steam, water, cells emptied and filled) must end and create nothing.
2. Amounts in mB: run a recipe as often as needed, the rest stays in the network. Count byproduct fluids of earlier steps for later steps, as is done for items.
3. The machine must be free of foreign fluid before a run; output fluid is taken from its tank into the network through the Processing Calculator (see `GregTechMachineTarget`, `MachineTarget`); when the network has no room for the fluid the order waits and says so; nothing is ever lost on cancel, broken machine, restart.
4. The order window, the recipe tree and missing lists show fluid steps with name and amount in both languages. A fluid itself can be ordered from the terminal's fluid view.
5. Prove with the real recipes (`C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\port\receitas-reais`, see your earlier loader; the recording has only recipes with an item as result, a complete one will be put in the same place later; write needed fluid recipes as fixtures by reading the class files of the pack or with real `GTRecipe` objects): rubber ingot from raw rubber dust and sulfur by hand, by alloy smelter, by chemical reactor and solidifier. Which one costs least material, which least time? Write the plans into `docs/research/fluid-steps.md`.
6. Planning time goals stay as they are; all tests stay and pass.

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