# Task: finish the Processing Calculator of Super Cool Calculator 1.7.3 on 1.7.10

A mod for Minecraft 1.7.10 (GT New Horizons). The player wants it to play and look exactly like the original. The package `processing` has the block in six tiers, its window, the engine, orders through furnaces and GregTech single block machines. Read `docs/research/processing-calculator.md` and `docs/research/custom-recipes.md` first. In this task the package `processing` is yours. Missing, build in this order:

1. **Own recipes.** Nothing calls `RecipeBook.set`: the player cannot teach a recipe at all. Build the window of the original (`CustomRecipeScreen`, `CustomRecipeMenu`): up to 18 items on two pages, each "used up" or "stays in the machine", two fluids, one main output and three by-products with chance, 3/6/9/12/15/30 slots by tier. Items are set by clicking with the item in hand and from NEI (drag and the recipe button "?"), as ghosts, never taken away. The server checks everything. Own recipes must never get lost: upgrade, breaking and placing, restart, a removed mod.
2. **Inscriber.** `Ae2InscriberRecipes` exists but orders do not see it: `NetworkMachines.Info.source` only adds furnace and GregTech recipes. Presses stay in the machine and are never used up.
3. **Speed.** `MachineRecipeSource.recipesFor` walks through all recipes for every item and `NetworkMachines` builds the whole list again for each plan. On the full pack a machine type has thousands of recipes. Build one index by output for each machine type, once, off the server thread where that is safe, and prove with a test of 50,000 recipes that a plan with 200 steps stays below 50 ms. Nothing may run on the server tick while no order is active.
4. The three modules `pattern_module`, `routing_module`, `supply_module` with their tabs, routing by side, fuel, and the wall form `wall_processing_calculator` in six tiers.
5. **GregTech multiblocks** through their input and output buses, fluids through hatches, programmed circuits kept in the machine. If something is not possible, write it into the study and tell the player in the window, never accept an order that cannot end.
Traps already met this night, do not repeat:
- a tile entity must not ask the world for a block in `validate` or `readFromNBT` before `World.blockExists` (`LoadingBlocksTest`);
- the tier must be known before the content is read after a restart (`VaultReloadTest`);
- no client class in common code (`ServerSideTest`); no own interface method with the signature of a Minecraft method (`RenamedMethodsTest`);
- `@SubscribeEvent` only on methods that take an Event; server starting and stopping are no such events (`SubscribedEventsTest`);
- `posY` of the player is the height of the eyes in his own game and of the feet on the server;
- a window laid out at its real place must not be translated again; long tooltips have to be wrapped; a window must not pause the game;
- two window numbers must never be the same: look at `SccPort` and `TerminalGuiHandler`; two recipes must not have the same ingredients;
- no setting, button or text without code behind it; drawing restores light, depth, blend and texture state.

Items, fluids and energy must never be lost or doubled: full output, broken block, chunk unload, restart in the middle of work. A test for each. Commit after each step, each step has to work by itself. Leave the packages of others alone: `sky`, `vault`, `gear`, `forge`.
Hard rules, each one broke the mod before: no client class in common code (`ServerSideTest`: the dedicated server crashed); no method in an interface of ours with the name and parameters of a Minecraft method (`RenamedMethodsTest`: chests were changed without being saved); in Forge's `ISpecialArmor`-like calls check whether answers of several objects are added up; windows are drawn in front of item icons (depth); no chunk loading, no work per tick when nothing happens, icons registered on every reload, items never lost or doubled when a window closes, a block breaks or a chunk unloads. An effect or button that is shown but does nothing is a bug. Keep changes to shared files small; other agents work in `gear`, `vault`, `forge`.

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