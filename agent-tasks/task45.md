# Task: the terminal button "only with ingredients"

A Minecraft 1.7.10 mod (GT New Horizons, about 60000 recipes). The terminal shows every item with a known recipe as craftable, so the player sees the whole game. The original (read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3`, start with `NetworkTerminalScreen.java`, `CraftSim.java`, `TerminalList.java`, the server side that answers `CraftSim`, `SccConfig.onlyAvailableCraftable`) has a second button next to "Show craftable items": "available", icon `check`, texts `scc.gui.terminal.bar.available` and `scc.gui.terminal.available.tip` ("Only show craftable items whose ingredients are actually available"). **It is on by default.** In the port `GuiTerminal` has only `TerminalBar.reserved("available")`.

Study how the original decides, write it down in `docs/research/available-craftables.md`, then build it:

1. An item counts as available when the network can make at least one with what is stored now, including intermediate products, amounts (3 ingots needed, 2 stored: no), alternatives of an ingredient, ore dictionary, damage and NBT, containers that come back, and reusable tools as the planner treats them. The answer must agree with `CraftPlanner`: whatever is listed can be ordered with amount 1 and nothing missing, checked by a test over many random stocks and recipes in both directions, apart from search limits, which must be named.
2. Server side, on the existing worker thread from a snapshot of stock, never on the main thread. First a cheap pass from the stock upwards over an index ingredient -> recipes (built once per recipe cache), which leaves few candidates; then exact checks with amounts. No planner run for each of 40000 outputs. Give a time budget, cancel when stock changed or nobody has a terminal open, compute once per network, not per player, and not more often than about once a second. Measure with 60000 recipes and 5000 stored kinds and write the numbers down.
3. Recipes with cycles (block <-> ingots, colouring) must end and must not make something from nothing.
4. The client gets the set (changes only, chunks like `CraftableSync`), for all terminal kinds: block, wall, cable part, wireless, crafting terminal. Until the first answer arrived the list shows the stored items, never the whole game. Items already stored always stay visible. Both buttons work together as in the original; the choice is saved in `TerminalPreferences`, default on; the blue highlight and the order window stay as they are.
5. Processing and crafter recipes known to the network count too, if the existing craftable set contains them.
6. Texts in both languages, wording of the original (`lang/en_us.json`, `lang/pt_br.json`; if Portuguese is missing: "Só com ingredientes" and "Mostra só itens fabricáveis cujos ingredientes estão mesmo disponíveis").

New network messages need free ids: `SccPort.network` uses 0-5, 20 and those in `TerminalFluidNetwork`; `OrderNetwork` uses 0-6. A single-player world shares static fields between client and server threads: keep them apart. Other agents work on item models, armour and all `pt_BR.lang` files; append your texts at the end of the file.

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