# Task: one recipe at a time in a machine, and never mixed ones

A Minecraft 1.7.10 mod for GT New Horizons. This branch already holds the finished work of another agent on the same part: read its commits first (`git log main..HEAD`), build on them, and keep everything working. The player asks whether the Processing Calculator has something like the "blocking mode" of AE2 pattern providers: no second recipe goes into a machine before the first is completely done.

1. Study the original (`C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3/de/scc/calculator/network/ProcessingCalculatorBlockEntity.java`, texts `scc.gui.sides.batch`, `scc.gui.sides.lock*`, `scc.guide.processing.*`) and compare with `ProcessingEngine`, `MachineTarget.busy()`, `ProcessingSettings.LockMode`, `batchMultiplier`. Write `docs/research/one-at-a-time.md`: what each lock mode does there and here.
2. With the default settings (batch 1) at most ONE run may be inside a machine: ingredients of the next run go in only when input slots, tanks, special slot and progress of the last run are empty or finished AND its outputs are taken. Several orders, several calculators on one machine, two recipes in turns, restart of the server and unloaded chunks included. The bigger batch and the lock modes work as in the original.
3. Bring the window's setting to the player as in the original: name, picture, tooltip saying that it is the same idea as blocking mode, both languages.
4. Things put into the machine by hand or pipe are never taken as ours, never mixed into a run, and reported.
5. A machine that stops in the middle (no power, wrong voltage, output full, maintenance) keeps its order with a clear reason and goes on by itself when it is repaired; nothing is lost or doubled.
6. Random tests with a faithful fake machine: count all items and fluids before and after, record the largest number of runs inside the machine at any tick.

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