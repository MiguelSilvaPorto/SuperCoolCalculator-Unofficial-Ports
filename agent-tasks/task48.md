# Task: the Processing Calculator must set the right circuit for every GregTech recipe

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3 (GregTech 5.09.54.279). Original for the general behaviour, read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3` (`ProcessingCalculatorBlockEntity.java`). The player reports that the Processing Calculator cannot choose the right programmed circuit for each recipe. Look for this and every other fault in how it runs GregTech recipes, then repair.

Found so far (check it yourself, in `processing/GregTechMachineTarget`, `GregTechMultiTarget`, `GregTechRecipes`, `ProcessingEngine`, `NetworkMachines`, `CraftPlanner.toolAvailable`):

- Circuits are treated like presses and moulds: a real circuit item must be in storage. In this GregTech version a machine with `IConfigurationCircuitSupport` and `allowSelectCircuit()` has a ghost circuit: the player chooses the number for free and no item is used.
- When the recipe changes, the old circuit is taken from the slot and put into storage. A ghost circuit was never an item, so this creates items out of nothing.

Read the real classes of the GregTech jar with `javap` (`C:\Users\USER/AppData/Roaming/PrismLauncher/instances/GT_New_Horizons_2.9.3_Java_17-26/.minecraft/mods/gregtech-5.09.54.279.jar`, read only, copy nothing out of it): `IConfigurationCircuitSupport`, `GhostCircuitItemStackHandler`, `GTPacketSetConfigurationCircuit`, `ItemIntegratedCircuit`, `GTUtility` circuit methods, `MTEBasicMachine`, `MTEHatchInputBus`, crafting input buses. Write `docs/research/gregtech-circuits.md`. Then:

1. A machine or bus with a selectable circuit gets exactly the recipe's circuit (number and kind, also bio and breakthrough circuits as far as the slot takes them) set for free the way GregTech does it. Nothing is taken from storage and none is ever put into it. The planner needs no circuit item for it.
2. Machines without a selectable slot use a real circuit from storage as now; it is given back, never lost or doubled. If only another number is in storage, say which circuit is missing.
3. A recipe WITHOUT a circuit clears the ghost circuit, otherwise GregTech may choose another recipe. The same for leftover inputs, special slot (mould, lens) and fluids that do not belong to the recipe.
4. Before starting, check that GregTech with these inputs, circuit, special item, fluids, voltage and tier really finds THIS recipe; otherwise do not insert and say why. Two recipes that differ only by circuit must each give their own product, also alternately and with several machines.
5. Circuit setting of the player: put back what was selected before the order when it ends, is cancelled, or the machine is taken away; also after a server restart in the middle.
6. Multiblocks: right bus per recipe, separated buses, several calculators on one multiblock.
7. Tests with faithful fakes: ghost slot, real slot, change of circuit, no circuit, restart, nothing doubled (count all items before and after in random sequences). Also write a robot for the real pack as `ProvaCircuito.java` in `docs/research/gregtech-circuits.md` form: which machines, recipes and expected products (the reviewer runs it on the real server).

Other agents change `CraftPlanner` (`agent/omp/planner-search`, `agent/omp/recipe-choice`): touch it as little as possible.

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