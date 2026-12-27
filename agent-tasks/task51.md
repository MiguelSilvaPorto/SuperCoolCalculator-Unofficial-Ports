# Task: ghost blocks that show how to build the big machines

A Minecraft 1.7.10 mod for GT New Horizons. This branch already holds the finished work of another agent on the same part: read its commits first (`git log main..HEAD`), build on them, and keep everything working. In the original (read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3/de/scc/calculator/client/star`) a player who holds a part near the core sees ghost blocks where parts are still missing: `StarForgeRenderer.ghost` (lines 440-560), `GreatHarvesterRenderer` (about 780-830), `GreatCrafterRenderer` (about 230-270), `StellarCradleRenderer`. Texts `scc.guide.forge.preview`, `scc.guide.autocraft.multicrafter`. The port shows nothing.

1. Study the exact rules (which held items, which distance, which core is chosen, colours, transparency, pulse, wrong blocks in the way, what is drawn when the structure is complete, several sizes of one core) and write `docs/research/structure-ghosts.md`.
2. Build it for every multiblock the port has: Star Forge (frames, pylons), Sky Harvester (single tower with masts, big, huge), big and huge Calculation Crafter (lattice, spires), and any other core that exists here. One shared piece of code for all.
3. The list of missing parts must come from the same definition the server uses to recognise the finished structure, so preview and check can never differ. Test: a structure built exactly from the ghosts forms, for every core, size and orientation; with one part missing exactly this part is shown.
4. Also show a short text for the core at the crosshair: how many of which part are missing, in both languages, using the original's texts where they exist (`scc.gui.greatcrafter.build`).
5. No cost while no part is held; at most a few scans a second otherwise; never load chunks; restore all GL state; visible in daylight, with Angelica, and not writing depth.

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