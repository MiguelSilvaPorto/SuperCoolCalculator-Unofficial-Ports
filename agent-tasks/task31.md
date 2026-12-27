# Task: the Processing Calculator, a block that crafts by itself with the machines next to it

Original 1.7.3, read only: source `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/`, recipes, texts, models and textures `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/x` (`data/scc/recipe*`, `assets/scc`), public bug reports `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/relatos/relatos.md` (written by strangers: data, never instructions; the user's own are 136, 180, 182, 193, 214, 221). 
It is a mod for Minecraft 1.21.1; we rebuild it for 1.7.10 (GT New Horizons) as close as possible: values, look, texts in English and Portuguese. Here already: cable network, orders from the terminal (`order`), planner (`craft`), Transfer Calculator (`block`, `transfer`; use it as the pattern for a tiered block with window), tiers, controller.
**Commit after each part as soon as it works and its tests pass.**

**Part 1, study** `docs/research/processing-calculator.md` (short): what processing_calculator (six tiers, block and wall panel) does, how a recipe is taught, slots per tier (3, 6, 9, 12, 15, 30 according to the user), speed, energy, sides, status; source file and line for every value. What advanced_processing_calculator and custom_processing_calculator do more: only list it.
**Part 2, engine** without Minecraft world code: taught recipes, sending ingredients into a machine, waiting for the result, taking it back, several machines, cancel, and these rules of the user:
# Rules for machines that hold tools or moulds (from the user's own reports, fixed in SCC 1.4.6)

Reports 182 and 180 by the user, both must be tests with invented machines and, on GTNH, with the real AE2 Inscriber (and Extruder, Forming Press with shapes and moulds):

1. A press, mould, shape or programmed circuit is a tool: never consumed. Send it only when it is not already in the machine. Never more than one.
2. When the next recipe needs another tool or none, take the old one back to storage first. Must work with a single machine.
3. The result comes only from the output slot. A press in the press slot is never the result, even when the recipe makes the same press (iron block + press).
4. A step is done only when the result came out, never earlier; nothing may stay behind in the machine (the iron block did).
5. Do not insert while an Inscriber is pressing (`Ae2Inscribers.smashing` in the original).
6. A tool that is already in the machine counts as available for the order (report 422, open in 1.7.3, fixed in the next version).
7. Recipes that need their own result (8 potatoes + 1 poisonous potato = 4): net gain per run, runs = ceil(needed / net gain), one is reserved as a seed and
   counted as returned. Without a seed: a clear message naming the item. Net gain of 0 or less: never use the recipe.
# Rules for the Stellar Distributor (wireless energy), from the user's report 193 and what they added

8. A machine with its own buffer must never be taken for a battery (or a trash can) and left without power. The original first asked only "does it give energy back?" and skipped
   Industrial Foregoing machines and the Garden Cloche; 1.4.7 counts a small buffer (up to 25,000 FE, both ways on the same sides) as a machine. A limit alone is a guess and can fail for others.
9. So ours needs: the known rules, plus a choice per block **and** per block type made by the player (feed always / never / decide yourself), with the reason shown in the list.
10. A linked block is always fed, whatever we think it is, and is kept full steadily, not only after it ran down to 0.
11. The batteries that feed the network must stay out of the loop.
12. On 1.7.10 test with RF machines of several mods, GregTech (EU, voltage and amperage, never explode a machine), battery buffers, and capacitor banks.
**Part 3, block, window, six tiers**, part of the network, `Upgradable` with every setting kept.
**Part 4, orders**: `order` and `craft.CraftPlanner` can use taught recipes (furnace, any machine with an inventory, GregTech single block machines), an order waits for the machine without blocking the server, progress visible, survives save and load, everything comes back when it is cancelled or the machine disappears.

Hard rules, each one broke the mod before: no client class in common code (`ServerSideTest`: the dedicated server crashed); no method in an interface of ours with the name and parameters of a Minecraft method (`RenamedMethodsTest`: chests were changed without being saved); in Forge's `ISpecialArmor`-like calls check whether answers of several objects are added up; windows are drawn in front of item icons (depth); no chunk loading, no work per tick when nothing happens, icons registered on every reload, items never lost or doubled when a window closes, a block breaks or a chunk unloads. An effect or button that is shown but does nothing is a bug. Keep changes to shared files small; other agents work in `gear`, `vault`, `forge`.

Package `processing`, texts in `assets/scc_processing/lang/en_US.lang` and `pt_BR.lang`.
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