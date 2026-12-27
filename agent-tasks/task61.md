# Task: know every recipe of the pack, not only the easy ones

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3. The player feels that recipes are missing, and is right. Counted on the real server (`C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\port\conta-receitas.txt`, one line per recipe list): GregTech has 173 lists with 186,819 recipes (10,186 are only decoration). `GregTechRecipes.convert` turns 158,513 into ours; missing:
- 33 lists with 5,535 recipes are never looked at: `MachineRecipeSource.gregTechRecipes` walks only the fields of `gregtech.api.recipe.RecipeMaps`. Use `RecipeMap.ALL_RECIPE_MAPS` (TecTech, GoodGenerator, BartWorks, Lanthanides, KubaTech, CropsNH, space).
- 24,421 recipes have more than one sure output, but only the FIRST can be ordered. Every output with 100 % chance must be a target of its own, the others then are byproducts; one recipe object, not many copies.
- 3,490 are refused for other reasons (outputs with chance only, alternative fluids, fluid amounts, inputs with chance). Find each reason, count it, support what can be planned safely: alternative fluids and alternative items certainly. Outputs with a chance below 100 % are never promised in an order, but must be shown as what they are.
- 488 assembly line recipes (`GTRecipe$RecipeAssemblyLine.sAssemblylineRecipes`): study how they need a data stick; support if it can be done right, else write down why not.
- 191 hidden ones: which are real?
- 14,061 give only a fluid. Another agent plans fluids as steps; here only read them into the recipe model in a way that the planner may use later (a fluid as target), without changing the planner.
- 370 table recipes are left out ("unknown kinds": BloodMagic orb recipes, LogisticsPipes reset, Witchery): support those with a fixed result; keep refusing those whose result depends on what is put in.
- Machines of other mods in the pack (read only: `C:\Users\USER/AppData/Roaming/PrismLauncher/instances/GT_New_Horizons_2.9.3_Java_17-26/.minecraft/mods`): list which have own machine recipes the player really uses in GTNH (EnderIO, Railcraft, IC2, Forestry, Thaumcraft, others), how many recipes, and whether a Processing Calculator could work them through `ISidedInventory`/`IFluidHandler`. Build readers and targets for EnderIO and Railcraft if their recipes and machines can be used safely; write the plan for the rest in `docs/research/all-recipes.md`.

Rules for the work: classes are found by reflection, the mod must start without any of these mods. Memory and time count: with all lists the index may use at most 150 MB more and 3 s more on the background thread, never on the server thread; measure with generated data of this size (190,000 recipes). A list is only read when a machine of its kind is on a network or its recipes are shown. The machine type key of each list must be the one the machine reports (`getRecipeMap`), also for multiblocks with several modes.

Tests with real `GTRecipe` objects like the existing ones. A test counts every refusal reason, so that nothing is dropped silently again; `/scc status` or the log shows: lists, recipes, read, left out and why.

Other agents work in `CraftPlanner`, `ProcessingEngine` and `GregTechMachineTarget`: change these only where it cannot be avoided, and say so.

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