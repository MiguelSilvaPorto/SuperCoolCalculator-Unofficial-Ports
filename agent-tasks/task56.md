# Task: join the new planner into this branch

A Minecraft 1.7.10 mod. This branch (`agent/omp/recipe-choice`: recipe tree, picker, fixed choices per player) was written beside a rewrite of the planner. Run `git merge 3798483` here (the integration branch; it holds the new planner, the filter for available items, NEI pages, translation) and solve the conflicts: `CraftPlanner`, `OrderMaxPlanner`, `OrderNetwork`, `OrderPlanning`, `OrderServer`, `RequesterOrders`, `ClientProxy`, both `scc_order` language files.

1. Keep BOTH sides whole. The planner, its search cancellation (`OrderPlanTracker`), limits, tool handling, missing plans with steps and the language of messages come from 3798483 and stay as they are. The fixed choices, the tree and the picker of this branch are put on top of it. Never solve a conflict by taking one side of a file.
2. Read `git log` and the full diff of both sides since 36925b4 first. List every feature and network message of each side and check afterwards that each is still reachable; message ids must be unique.
3. A fixed choice must win over the planner's own choice, also in its exact fallback search, for tools, for machine recipes and for the maximum amount; a fixed choice that cannot be made says what is missing for THAT recipe. Clearing it gives exactly the plan without choices. A changed choice cancels the running search.
4. The server never trusts choices sent by a client: unknown recipes, wrong outputs, too many entries are refused.
5. All tests of both sides must be kept and pass (none removed, none weakened); add tests for point 3 in random small recipe sets, compared with a brute force. The 60,000 recipe test must stay below 0.1 s with 20 fixed choices.
6. Finish with one merge commit, no conflict marks, clean tree.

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