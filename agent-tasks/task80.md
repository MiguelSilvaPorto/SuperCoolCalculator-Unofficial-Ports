# Task: Crafting and terminals that never slow the server or the picture

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3 (item, fluid and energy network storage with autocrafting), a port of Super Cool Calculator 1.7.3. Source of the original, decompiled, read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3\de\scc\calculator` (`network/SccItemStore`, `network/NetworkView`: indexes `byItem`, `exact`, cached stock with a version). Benchmarks of today's code to reuse: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\peso\src`.

The owner's wish: it must be almost impossible that our storage brings a server down. The usual player puts a mob trap on it: tens of thousands of swords, bows and armour pieces, each with its own damage and enchantments, so nearly every item is a kind of its own; and billions of plain items beside them. A server tick has 50 ms for everything.

Start from the finished storage work in this branch (`docs/research/storage-speed.md`): keyed access and the shared snapshot with a version.

The owner remembers from the original that crafting many items with shift could slow the whole server. Ours does the same: `terminal/CraftingGridLogic.clickResult` runs up to a full inventory of crafts, and for EVERY craft searches the recipe among 60,000 (`CraftingManager.findMatchingRecipe`), consumes, and pulls nine ingredients one by one.

1. Shift crafting in one go: find the recipe once; as long as the grid holds the same kinds, only `matches` of that recipe is asked, and only when something can have changed. Work out how many crafts fit (player inventory, ingredients in grid and network, tools and their wear, container items, results that differ with the ingredients, such as repaired, coloured or charged items), take all ingredients of each kind with one extract and give the results with as few inserts as possible. Recipes that are not safe to repeat go the old way, one by one, with a time budget: 2 ms in a tick, the rest in the next ticks while the window is open, cancelled cleanly. The result must be equal to crafting one by one in every case, with Forge's `ItemCraftedEvent`, achievements and statistics as before (once per craft or once with the whole number: study what GTNH's mods expect and say why).
2. The recipe for the grid is remembered by its content (small cache, cleared with the recipes), also when a player only moves items in the grid, and for several players at once.
3. Holding shift and clicking quickly, key repeat, several players on one terminal, automatic clickers and macros: a limit of requests per player and tick, no queue that grows.
4. Terminals: ten open terminals ask for one snapshot; without a change of the version nothing is compared or sent. Changes are sent as differences; a player who opens a network with 50,000 kinds gets it in parts over several ticks (a packet stays far below 2 MB) and the window is usable from the first part. A mob trap that adds twenty new kinds per second must cost each viewer a few hundred bytes per second.
5. The player's own game: opening, scrolling, searching and sorting 50,000 kinds without dropping pictures. Only visible slots are drawn; names, tooltips and search texts are made in small portions beside the drawing (items of other mods on the main thread, with a budget for each picture) and remembered with a limit; sorting is not repeated for each change; a stack with heavy NBT is not copied for every picture. The owner names Mekanism's storage as a warning: the server was fine but the pictures per second of everybody who opened it broke down.
6. Autocrafting: active orders share one list of machines per network and tick, waiting orders are looked at every few ticks in turns, a time budget for all orders of the server; "only with ingredients" must finish even when the stock changes all the time; crafters send their progress at most twice a second.
7. A safety net: each kind of our work reports its time; when one network needs more than its share over a second, its background work gets slower instead of the server, `/scc status` names the network, place and cause in both languages. Settings for all budgets with safe limits.
8. Tests: batch crafting equals one-by-one crafting for thousands of random grids (tools, buckets, oredict, repair, results with NBT), counted operations as in the storage task, sizes of packets, client model with 50,000 kinds as plain logic (steps per picture limited). Before and after in `docs/research/crafting-speed.md`.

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