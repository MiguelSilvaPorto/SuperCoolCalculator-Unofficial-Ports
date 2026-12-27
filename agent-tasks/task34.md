# Task: hunt bugs in the newly joined parts, prove each with a test, repair it

A mod for Minecraft 1.7.10 (GT New Horizons). Attack mostly the places where parts meet. Do not trust comments, studies or this text: read the code and prove it. Packages, in this order: `vault` (storage blocks that hold everything a player owns), `order`, `controller`, `forge`, `gear`, `tier`. Leave `transfer`, `processing`, `terminal` alone, others work there.

Bugs already found and repaired this night, look for their brothers:
- a tile entity asked for its own block while the chunk was loading: endless chunk loading, the server never started again (`LoadingBlocksTest`);
- after a restart a storage block thought it was the smallest tier while its content was read: content would have been cut (`VaultReloadTest`);
- chests were changed without being told to save (`RenamedMethodsTest`);
- four armour pieces each gave the protection of the whole suit: immune player;
- a window paused the single player world;
- settings shown in a window that no code read.

Look for:
1. **Items, fluids or energy lost or made**: save and load at every moment (in the middle of an order, a forge run, an upgrade), chunk unload, breaking and placing, explosion, silk touch, pick block, creative mode, stacking of filled blocks, two players at one window, shift click, hopper and pipe at every side, full inventories, player logging out while an order is planned.
2. **Crash**: null item after a mod was removed, foreign code that throws, huge numbers, broken NBT, missing CoFH API, client class on the server.
3. **Cheating packets**: distance, closed window, wrong dimension, negative numbers, flood.
4. **Speed**: work per tick when nothing happens, 200 blocks of each kind, big packets.
5. Settings, buttons and texts that do nothing; language keys that are missing in one language.

For each bug: a test that fails now and passes after the repair, the smallest correct repair. A suspicion without proof goes only into `docs/research/hunt-machines.md` (short, English): bugs with severity, what was attacked without a finding, suspicions. Commit after each repair. Do not rename or move classes.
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