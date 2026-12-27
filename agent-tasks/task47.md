# Task: see the path of an order, change it and keep favourites

A Minecraft 1.7.10 mod (GT New Horizons, about 60000 recipes). In the original (read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3`; `CraftTreePanel.java`, `RecipePicker.java`, `RecipeRules.java`, `SccConfig.java`, the order dialog, `CraftSim.java`; texts `scc.gui.tree.*`, `scc.gui.choice.*`, `scc.gui.order.tree.*`, `scc.gui.order.missing.pinned` in `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc\lang`) the order window has a button that shows the path an order will take, and there the player can choose another recipe or ingredient and fix that choice. The port has neither. First study every part and write `docs/research/recipe-tree.md`: button place and icon, the tree, colours, legend, mouse and keys (middle click, shift + right click, drag, wheel zoom, Escape), the picker with recipe cards, "Automatic", what a fixed choice does and where it is stored. Then rebuild it so it looks and works the same.

1. Button in the order window as in the original; also reachable when materials are missing, showing where they are missing.
2. The tree shows for each step: item, amount, recipe, machine, from storage / crafted / missing.
3. Picking: for each step all recipes of that item, for each ingredient all accepted items; click fixes it, "Automatic" undoes it, marks for fixed steps. A fixed recipe is the player's favourite: used in all later orders until undone. After each change the plan is computed again and the tree updated. The original's "use any accepted item" too.
4. The planner obeys fixed choices everywhere: preview, max, order, steps running. If a fixed choice cannot be made, say so with the original's text; never switch silently.
5. Recipes live on the server: the client asks for the recipes of one item, in pages, with limits and a rate limit, and everything received is checked. Choices are kept per player on the server, survive restarts and recipe cache changes (a recipe that no longer exists is dropped with a notice), and use a stable recipe identity, not an index.
6. It must stay smooth with 500 steps and items with 1000 recipes: only visible rows drawn, no planning on the game's main threads.
7. Texts in both languages from the original. Tests for the tree model, picking, storage, messages, and planner choices.

New network messages need free ids: `OrderNetwork` uses 0-6, `SccPort.network` 0-5, 20 and those in `TerminalFluidNetwork`; the agent on `available-items` may also add some, so begin at 30. Another agent rewrites the planner's search at the same time (`agent/omp/planner-search`): in `CraftPlanner` add only a small hook in `ensureAvailable` (which recipes) and `supplyIngredient` (which accepted items), as an extra overload. Append language texts at the end of the files.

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