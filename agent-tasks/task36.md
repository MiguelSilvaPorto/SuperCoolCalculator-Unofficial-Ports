# Task: the network parts of Super Cool Calculator 1.7.3 that are still missing on 1.7.10

A mod for Minecraft 1.7.10 (GT New Horizons). The player wants it to play and look exactly like the original. Package `parts` (client classes in `parts.client`). Study the original first and write `docs/research/network-parts.md` (short, English: every number, state, window, recipe, what 1.7.10 lacks). Then build in this order:

1. **Interface Calculator** (`interface`): keeps the chosen amounts in stock for machines and pipes, takes what they give, works with items and fluids; an engine for it exists already (look for `Interface` in the sources and in `docs/research`), use it. Window like the original. Pipes, hoppers and GregTech machines see it as an inventory on every side.
2. **Requester** (`requester`): orders what is missing with the order engine of the package `order`.
3. **Redstone Emitter** and its wall form (`redstone_emitter`, `wall_redstone_emitter`), **Toggle Bus** (`toggle_bus`).
4. **Wrench** (`wrench`), **Network Tool** (`network_tool`), **Settings Card** (`settings_card`): turn, take off with the content kept, show the state of the network, copy settings.
5. **Item Collector** (`item_collector`), **Constructor** (`constructor`), **Destructor** (`destructor`): respect protection (Forge place and break events with a fake player), unbreakable blocks and tile entities.
6. Recipes for all of them.
Traps already met this night, do not repeat:
- a tile entity must not ask the world for a block in `validate` or `readFromNBT` before `World.blockExists` (`LoadingBlocksTest`);
- the tier must be known before the content is read after a restart (`VaultReloadTest`);
- no client class in common code (`ServerSideTest`); no own interface method with the signature of a Minecraft method (`RenamedMethodsTest`);
- `@SubscribeEvent` only on methods that take an Event; server starting and stopping are no such events (`SubscribedEventsTest`);
- `posY` of the player is the height of the eyes in his own game and of the feet on the server;
- a window laid out at its real place must not be translated again; long tooltips have to be wrapped; a window must not pause the game;
- two window numbers must never be the same: look at `SccPort` and `TerminalGuiHandler`; two recipes must not have the same ingredients;
- no setting, button or text without code behind it; drawing restores light, depth, blend and texture state.

Items, fluids and energy must never be lost or doubled: full output, broken block, chunk unload, restart in the middle of work. A test for each. Commit after each step, each step has to work by itself. Leave the packages of others alone: `sky`, `processing`, `vault`, `gear`, `forge`.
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