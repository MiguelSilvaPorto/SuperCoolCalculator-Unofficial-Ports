# Task: the Processing Calculator must treat a whole multiblock as one machine

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3. First run `git merge agent/claude/recipe-bar` if it moved on; keep both sides. The player's design, agreed with the reviewer. GregTech classes are read with `javap` from `C:\Users\USER/AppData/Roaming/PrismLauncher/instances/GT_New_Horizons_2.9.3_Java_17-26/.minecraft/mods/gregtech-5.09.54.279.jar` (read only).

Faults found by reading `GregTechMultiTarget` and `MachineTargets`: a calculator touching a hatch or bus falls through to `InventoryMachineTarget` and treats it as a plain chest; only `mEnergyHatches` count (`mExoticEnergyHatches`: laser, multi-amp, wireless, and steam machines are refused); an output bus is demanded even when the recipe gives only fluid; `mDualInputHatches`, machine mode, input separation and voiding mode are ignored.

1. Structure map: the calculator may touch the controller or ANY input/output bus or hatch of the structure. Find the controller that lists this hatch, without a scan each tick, loaded chunks only; a hatch shared by two structures or belonging to none is refused with a clear text, never used as a chest. The map holds controller, input buses and hatches in GregTech's own list order with their number, outputs, energy, maintenance, mode, data stick. It is made anew when `mMachine`, the lists or a tile change. All calculators on one structure share one claim.
2. Three ways of putting things in:
   - normal: all items of a recipe into ONE input bus (inputs may be separated), each fluid into its own input hatch, respecting filters, locks and capacity; circuit and tools as today.
   - in sequence (`MTEAssemblyLine`, `ggfab.mte.MTEAdvAssLine`): item i must be the FIRST stack of input bus i with the whole amount, fluid i in input hatch i (`GTRecipe$RecipeAssemblyLine.getItemConsumptionAmountArray`, `maxParallelCalculatedByInputFluids`). The recipe needs a data stick in the controller or a data access hatch (`AssemblyLineUtils`); use only recipes the machine really holds. Read these recipes through `getAssemblyLineRecipes`/`findALRecipeFromDataStick`, with alternatives (`mOreDictAlt`). Keep the order of slots in our recipe model: it must never be sorted or merged, two equal items in slots 3 and 7 stay two. Check which other machines need an order (component assembly line, precise assembler, others); prove from their code.
   - without hatches (bricked blast furnace `MTEBrickedBlastFurnace` and similar; Railcraft coke oven and blast furnace): items in the main block, slots by role.
   Putting in is all or nothing: check everything first; if one part does not go in, take back what was put in and return it to the network.
3. Results: they fall into the machine's own output buses and hatches as always; collect from ALL of them, wherever they are, no pipe and no touching needed: product, byproducts, chance outputs, rest fluids. Room for all sure and possible outputs is checked first. A full network means waiting, nothing is voided. A void bus or void hatch never counts as output. ME buses, ME hatches and crafting inputs are left to AE2: not used, not counted, reported if they are the only ones.
4. One recipe at a time, never two different ones: start only when the machine is idle and its inputs and outputs are empty of our things. Foreign items put in by a player or a pipe are never taken or voided: say so and wait. A button "repeat the same recipe" (default OFF) allows the same recipe up to the machine's real parallel (`getTrueParallel`, buffer sizes, outputs) in one round.
5. Before anything leaves the network check: formed, maintenance, allowed to work, energy of every hatch kind, voltage and amps, machine mode (switch only if the machine allows it and restore afterwards, otherwise refuse with the needed mode), coil heat (`mSpecialValue`), cleanroom where needed; each refusal names what is missing in both languages, for example "no output hatch for Oxygen", "bus 7 is missing", "data stick with this recipe is missing".
6. Trouble in the middle (broken structure, maintenance, no power, chunk unloaded, restart): the order pauses with the reason and goes on by itself; a ledger kept in NBT knows what lies in which bus and hatch; cancel returns what is still there; nothing doubled, nothing lost.
7. Window: name of the structure, its state, the list of buses and hatches with number and role; looking at a bus or hatch with the calculator or Network Tool in hand shows its number.
8. Study only, no block yet: could a hatch of our own (item and fluid, straight from and into the network) be accepted by GregTech structures without a compile time dependency? Which structures accept it, how do ME hatches do it, risks. Write `docs/research/multiblocks.md`, with a table of the pack's multiblocks: recipe list, way of input, special needs.

Tests with faithful fakes of the real lists and rules: every way of input, wrong order never happens, equal items in several slots, failure at each single bus, two calculators, broken in the middle at each step, restart, full network, and 1000 random sequences in which items and fluids are conserved.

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