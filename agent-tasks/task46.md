# Task: the order planner must find the good way, fast, for any amount

A Minecraft 1.7.10 mod (GT New Horizons, about 60000 recipes). Original, read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3` (`CraftSim.java` and what it uses). Reported by the player: ordering 8 sticks said "Missing: 2x Saw", although no saw breaks after one use, other saws can be made, and sticks can be made without a saw. It happened after changing the amount while the first plan was still being computed. Very large orders (over 256000 items) were never tried.

Found so far in the code (check it yourself):

- GregTech recipes accept an oredict saw without NBT. `ToolLogic.describe` asks this template for its container item, gets nothing and calls it `ONE_USE`. With no saw in stock `CraftPlanner.supplyToolKind` takes `kind.getTemplate()` as a real tool: it "breaks" after each use (2 crafts = 2 saws), and since recipes make saws WITH material NBT, `recipesFor(template key)` finds nothing, so it is reported missing.
- `supplyToolKind` loops once per use: 256000 uses are 256000 container calls.
- `OrderServer.handlePlanRequest` puts every request on one worker; an outdated request of the same player is not cancelled, so a new amount waits for the old search. `OrderRateLimit` then answers "busy".
- `CraftPlanner.run` gives up at 100000 visited nodes and takes the first shallow answer, also one that only has missing items.

Build:

1. Tools: with none in stock, look among all craftable outputs that the ingredient accepts (same item, damage, tool type; any material) for one the network can really make now. Choose by least material and enough uses. A template that no player can hold must never count as a tool that breaks. If a tool is missing, ask for ONE per needed durability and show a real one. The tool is reused until broken and what is left returns, as now. Also cover oredict lists with several tools, wildcard damage, electric tools.
2. A possible way always wins over one with missing items, whatever was tried first. Among possible ways take the one that uses the least material, as the original decides; write its rule down in `docs/research/planner-choice.md`. Only when no way exists show what is missing, of the way that lacks least.
3. A new plan request from the same player for the same terminal cancels the running one (checked inside the search, also in the max search). The window never shows the result of an old amount as the current one: until the answer arrives it shows "checking ...". Test: change the amount 20 times quickly; the last amount gets the right answer, and no more than one search of that player runs.
4. Speed: remember results inside one search (sub-results that do not depend on path and stock used), compute tool wear in blocks instead of one by one, copy less state. The answer for amount N must not take much longer than for 1. Measure 1, 64, 4096, 256000, 1000000 and the largest allowed amount with 60000 generated recipes and write the numbers down. No overflow, correct step counts, and orders this large must also run (steps in portions, nothing lost when interrupted).
5. Giving up because of a limit is told as such ("search too large"), never as "missing materials".
6. Regression tests with GregTech-like fake tools (template without NBT, real tools with NBT wear): sticks with only planks; with planks and a saw; with planks and what a saw needs; with nothing. Random tests that compare against a slow exhaustive search on small recipe sets.

7. What is missing. Second report: the network holds only wood, the player orders a Chest (4 logs, 4 planks, 1 flint). The window says "Missing: 1x Compressed Gravel" and nothing else. Flint is made of 3 gravel, gravel can be unpacked from compressed gravel, and that is only made of gravel. `missingScore` counts pieces, so 1 compressed block beats 3 gravel. An item whose recipes only lead back to the thing it is needed for is no answer: say 3x Gravel. Never compare plain piece counts of different items; use the original's rule (`CraftSim`, `MissingReasons`, the seed and loop handling) and write it down. Test packed and unpacked pairs (blocks, nuggets, dusts, compressed blocks of several levels) in both recipe orders.
8. A plan with missing items keeps its steps, items taken and items made. Now `search` throws them away through `impossible(...)`, so `OrderPlanData.fromPlan` can only list what is missing. The original (`OrderPreview.Cost`, `gapCosts` in `OrderDialog`) lists every material as stored / crafted / missing: for this chest logs from storage, planks crafted, gravel missing. Such a plan must still never be started. Test the whole way through `OrderPlanData` and its codec.

Another agent works at the same time on choosing recipes by hand (`agent/omp/recipe-choice`): it adds a small hook to `ensureAvailable` and `supplyIngredient`. Keep the order of parameters of public methods; add overloads.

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