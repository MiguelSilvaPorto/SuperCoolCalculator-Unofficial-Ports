# Task: the sky of Super Cool Calculator 1.7.3 on Minecraft 1.7.10

A mod for Minecraft 1.7.10 (GT New Horizons). The player wants it to play and look exactly like the original. Package `sky` (client classes in `sky.client`). Touch other packages only where a block, window number, packet or recipe has to be registered. Leave `processing`, `terminal`, `transfer`, `vault`, `order` alone, others work there.

Study the original first and write `docs/research/sky.md` (short, English: every number, state, window, recipe, what 1.7.10 lacks). Then build in this order, commit after each step, each step has to work by itself:

1. **The five sky objects**: when they appear, where in the sky, size, colour, animation, what each gives, how a player finds and aims at them. Drawn in the sky like the original, cheap (no work per tick when nobody looks), right with day, night, rain and other dimensions. The same object at the same place for all players and after a restart.
2. **Sky Harvester** with its lenses and window: aiming, energy from the Controller, what it collects, output to the network and to chests. **The beam bends**: it goes from the harvester to the object around blocks as in the original, it must never be drawn through a block when the original goes around.
3. **Star Quarry** with its cards and window: it pulls the blocks to itself visibly, as in the original. Respect: unbreakable blocks, claims and protection (fire the Forge break event with a fake player), tile entities, chunk borders (never load or generate chunks by itself unless the original does), a limit of work per tick.
4. Recipes of the Star Forge and of the crafting table for these parts: the table in `docs/research/star-forge.md` lists recipes that are not registered because the result was missing; register those that now exist. Every recipe must have its own ingredients.

Traps already met this night, do not repeat:
- a tile entity must not ask the world for a block in `validate` or `readFromNBT` before `World.blockExists` (`LoadingBlocksTest`): the server never starts again;
- the tier must be known before the content is read after a restart (`VaultReloadTest`);
- no client class in common code (`ServerSideTest`); no method of an own interface with the signature of a Minecraft method (`RenamedMethodsTest`);
- a window must not pause the game; no setting, button or text without code behind it;
- drawing must restore light, depth, blend and texture state.

Items and blocks must never be lost or doubled: full output, broken block, chunk unload and restart in the middle of a pull, energy running out. A test for each.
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