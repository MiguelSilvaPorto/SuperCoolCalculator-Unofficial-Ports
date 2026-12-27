# Task: recipe pages in NEI for everything the mod makes

A Minecraft 1.7.10 mod for GT New Horizons (NotEnoughItems-2.8.178-GTNH). The player presses R on the Stellar Steel Ingot and finds no recipe, although the Star Forge makes it. The mod has no NEI recipe page at all. The original has pages for JEI and EMI (read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3/de/scc/calculator/compat/jei`: `StarForgingCategory`, `StarAnvilCategory`, `SccJeiPlugin`; `compat/emi/StarForgingEmi`; pictures in `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc\textures`).

1. Make a list of EVERY item of the mod (`SccTab`) and how a player gets it: crafting table, Star Forge, Star Anvil (upgrades, cores, modules, designs), harvester (embers, essences, by sky object and lens), quarry, right click or world action. Write it to `docs/research/nei-pages.md`, with every item that has no way at all, and compare with the original's recipes (`C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\data\scc\recipe`). An item without a way that the original has one for is a bug: name it, repair it when it is only a missing registration.
2. NEI pages looking like the original's categories: star forging (input, matter with amount, energy, tier, event, result), star anvil, harvester products. R shows how an item is made, U what it is used for, for all ingredients, also ore dictionary ones and with NBT; the machine itself is the catalyst, clicking the page's arrow opens all recipes of the kind. All variants of an item that differ by damage or NBT must be found.
3. Check that every table recipe of the mod is visible in NEI's own crafting pages, custom `IRecipe` classes included.
4. NEI is optional: nothing of it may load without the mod (see `NeiCraftingTransfer`, `NeiWindowGapAdapter`), nor on a server. NEI's recipe search runs in several threads: handlers must be safe.
5. These pages must not make our own recipe cache or the calculators believe the recipes run on a crafting table.
6. Texts in both languages, from the original where it has them, appended at the end of the language files. Tests for the page data: every forge recipe is found by result and by each ingredient, every item of the tab has a way or is on a named list of exceptions.

The real NEI jar for `javap` (read only): `C:\Users\USER/AppData/Roaming/PrismLauncher/instances/GT_New_Horizons_2.9.3_Java_17-26/.minecraft/mods/NotEnoughItems-2.8.178-GTNH.jar`.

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