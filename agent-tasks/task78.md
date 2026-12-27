# Task: What moves and glows on tools, weapons and armour

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3, a port of Super Cool Calculator 1.7.3. Source of the original, decompiled, read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3\de\scc\calculator`, folder `client/gear`; assets `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc`.

Here already (check them against the original, number by number, own hand, other players, frames and ground): turning and glowing drill bit, blade that lights up, bow being drawn (`client/itemmodel`), armour models, wings, sickle, star arrow. Not here, found by comparison:

1. `GearLook`: sparks along the lit blade for every player near, sparks and block crumbs where the drill bites (colour per tier, crit at Basic), sparks at a hit (`onAttack`). The running sound belongs to another task (`gear-sounds`): leave a single clear place for it.
2. `ExoFx`: aura and thrusters of the armour per tier. `StarShieldRenderer`: the star shield around the player. `HammerPreview`: outlines of the blocks an area tool will break, with the size and depth switches. `ModuleHud`: modules, charge and cooldowns on the screen, position settings. `GearChargeWarning`: warning when charge gets low. `StarSightClient`: what the star sight module shows. `GearHologram`: the turning model in the windows.
3. Use the `sparks` package for particles (its study: `docs/research/sparks.md`); no second system.
4. Study first (`docs/research/gear-visuals.md`): every class of `client/gear`, what it draws, when, colours, sizes, times, settings, what ours has. Parts of features not ported yet (orbit, pocket, planetarium, chrono dial, gauntlet, constellation) are only listed.
5. Drawing restores every state (light, depth, blend, texture, matrix, colour, line width); also with Angelica-like renderers no direct reading of small buffers (`GlStateBufferTest`: at least 16). Nothing for players out of range, nothing per tick when no gear is worn, no maps that keep players or worlds alive.
6. Tests for all rules as plain logic: speeds, heat, colours, stages, which blocks the preview outlines equals exactly the blocks the tool breaks, warning thresholds, screen positions at every GUI scale.
7. Write at the end what a reviewer has to look at in the real game, step by step.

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