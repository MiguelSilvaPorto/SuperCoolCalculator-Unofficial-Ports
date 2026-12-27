# Task: the "only with ingredients" filter must agree with the new planner

A Minecraft 1.7.10 mod. The terminal hides craftable items that cannot be made now. `craft/AvailabilityChecker` decides this with its own copy of the OLD `CraftPlanner` rules. The planner was rewritten since, so the filter now hides items that can be made. The joined code fails:
`AvailabilityCheckerTest.randomScenariosAgreeWithPlannerInBothDirections: scenario 5 solver=false planner=true`.

First run `git merge --ff-only 3798483` here (the integration branch, it contains this branch).

1. Study every rule the new planner has and the checker lacks: the exact fallback search (`improveWithExactSearch`), tool templates without NBT and discovery of craftable/stocked tool variants, `WearMode.REUSABLE`, batch tool crafting, wildcard damage, loops of packed/unpacked items, cancellation. List them in `docs/research/available-craftables.md`.
2. Make both use the same code wherever it is possible, so that they cannot drift apart again. The checker may answer YES quickly on its own; a NO for a candidate that survived the cheap closure must be confirmed by the planner's own rules (without building steps if you can). Check that the cheap closure itself never drops something the new planner can make (tools discovered without being an ingredient key, fluid containers, machine tools).
3. Never a false YES, never a false NO; a limit or an exhausted time budget is neither and the item stays visible, marked as today.
4. Speed: 60,000 recipes, 5,000 stored items below 0.75 s warm on the worker thread, never on the server thread; measure how many NOs need confirming, cache what stays valid between two passes.
5. Do not change the planner's results or its tests. Do not weaken, skip or shorten any existing test; the random test must run at least 220 scenarios, add tools without NBT, mixed recipes and scarce shared stock to its generator, and pass with 5 other seeds too.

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