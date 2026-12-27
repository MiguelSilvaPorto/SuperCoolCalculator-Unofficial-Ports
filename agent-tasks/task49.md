# Task: the assembly animations of the big star machines

A Minecraft 1.7.10 mod. In the original (read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3/de/scc/calculator`) a finished structure builds itself up in a beautiful animation: `client/star/SkyHarvesterRenderer.java` (line 241, `formedAt`), `client/star/GreatHarvesterRenderer.java` (line 77), `client/star/StarForgeRenderer.java` (`UNFOLD`, lines 385 and 571), also `GreatCrafterRenderer.java`, `StellarCradleRenderer.java` and whatever the quarry draws. In the port `TileEntityStarForge.formedAt()` and `SkyHarvesterCore.formedAt()` exist and are saved, but no renderer uses them: there is no assembly animation at all.

1. Compare every renderer of these machines with ours, function by function, and write `docs/research/assembly-animation.md`: parts, order, times, curves, sounds, particles, light, beams, what moves while working, idle and when taken apart; for each whether the port has it.
2. Rebuild everything missing so it looks the same at every moment: for small, big and huge harvester, forge, big and huge crafter, quarry. Fixed-function OpenGL of 1.7.10; the blocks hidden by the formed structure must be hidden the same way, without holes or doubled faces, also with Angelica in the pack.
3. Time: `formedAt` must reach clients at the moment of forming (check description packets and block updates), partial ticks for smooth movement, no replay when a chunk is loaded again, correct after `/time set` (use total world time), correct for a second player who arrives later, and again when the structure is broken and rebuilt.
4. Restore all GL state, no object per frame where it can be avoided, `getRenderBoundingBox` large enough for the tall towers, distance limits as in the original.
5. Put the times and positions in pure classes without OpenGL and test them against values computed from the original's formulas at many moments (0, 1, 5, 10, 15, 20, 25, 30 ticks and between).
6. Write down for the reviewer how to build each structure, block by block, and which moments to photograph.

The agent on `agent/omp/item-models` works on item models: do not change item renderers.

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