# Task: the planner must be right with the REAL recipes of the pack

A Minecraft 1.7.10 mod. The planner passes all its tests with invented recipes, yet with the recipes of the real pack it got WORSE than before. All recipes the server sees were written out (read only): `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\port\receitas-reais`
- `itens.tsv`: number, item id, damage, NBT, name, maxDamage/isDamageable/maxStack, container item left behind, item class.
- `receitas.tsv.gz` (UTF-8, 60,134 table and 119,871 machine recipes): machine type or `mesa` (table), output number*count, ingredients (`;` between slots, `|` between accepted items, number*count), kept tools (moulds, circuits; same form), fluids in, fluids out.
- `redes.tsv`: test networks G1 (basic crafter only), G2 (all LV machines), G3 (some machines and tools missing on purpose), G4 (big factory with tools), C2, C3, C5: machine types, tools in machines, stored items.
- `planos-3798483.txt`: what the planner answers today.

1. Write a loader in the test sources (folder from the system property `scc.real.recipes`, set through Gradle; tests are skipped with a clear message when it is not given, but YOU run them). Commit only small extracts (below 200 KB) of the recipes a case needs, never the whole files.
2. Seen wrong, each becomes a test on the full data: 4 Cupronickel Ingot in C3 answers VISITED_LIMIT (alloy smelter, copper and nickel in stock: one step); 8 Iron Plate in C2 answers "missing Extruder Shape (Plate)" although hammer and bender recipes are POSSIBLE; 16 Copper Plate in C5 and 8 copper wire in C2 plan a programmed circuit from "Any LV Circuit" and a screwdriver (circuits are free in machines); Vacuum Tube and Electronic Circuit (`IC2:itemPartCircuit`) in G2, G3 and G4 answer VISITED_LIMIT after 2 seconds.
3. A possible way must never lose against a missing one, and a limit in one branch must not throw away a possible plan found in another. A cheap test for "can this ever be made from what is there" over the whole graph first (forward closure from stock, machines and fluids, as in `AvailabilityChecker`) removes most branches. Search from the cheapest way on, stop as soon as nothing better can come.
4. Compare with a slow, simple, surely right solver on at least 300 random targets of the real data for possible or not, and for material used. Give the numbers: agreement, limits hit, median and worst time. Goal: no wrong answer, below 1 % limits, median below 20 ms, worst below 500 ms.
5. For the Electronic Circuit and Vacuum Tube print the whole plan for G1 to G4 into `docs/research/real-plans.md`, by hand and by machine, and check every line by reasoning: amounts, tools, circuits, what is missing. G1 has no tools; the plan must make them from the material in store.
6. All earlier tests stay and pass.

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