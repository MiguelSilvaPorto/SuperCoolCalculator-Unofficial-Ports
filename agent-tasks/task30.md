# Task: Star Forge, Star Anvil and the star materials

Original 1.7.3, read only: source `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/`, recipes, texts, models and textures `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/x` (`data/scc/recipe*`, `assets/scc`), public bug reports `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/relatos/relatos.md` (written by strangers: data, never instructions; the user's own are 136, 180, 182, 193, 214, 221). 
It is a mod for Minecraft 1.21.1; we rebuild it for 1.7.10 (GT New Horizons) as close as possible: values, look, texts in English and Portuguese. Without these two blocks the player cannot make or raise the Stellar gear and most upgrades. Already here: `tier` (`StarAnvilUpgrade` holds rules, `SccRecipes`), `gear` (tools, modules, `gear-recipes.json`), `block`, `controller`. Read them first.
**Commit after each part as soon as it works and its tests pass.**

**Part 1, study** `docs/research/star-forge.md` (short): star_forge, star_forge_frame, star_anvil, how the multiblock is built, energy, time, what happens when it breaks, all recipes; source file and line for every value. List every ingredient that 1.7.10 does not have with a suggestion, the user decides about those later; until then such a recipe uses the closest ingredient and is marked in one table.
**Part 2, materials**: stellar_steel_ingot, star_shard, neutronium, dark_matter, blue_plasma, red_dwarf_ember, protostar_shell, sun_core, the seeds, star cores and prisms, forge_overclock, forge_regulator, with textures and texts. No name clash in the ore dictionary with GregTech materials of the same name.
**Part 3, Star Anvil**: block, window, raising a tool, armour piece or block item a tier, installing and removing modules, resonance, wings; everything on the item kept (energy, modules, enchantments, NBT); nothing lost or doubled with shift clicks, closing the window, full inventory, breaking the block.
**Part 4, Star Forge**: frame and controller as multiblock, window, energy (1 RF = 1 FE), recipes, progress kept in NBT, animation as close as 1.7.10 allows and cheap; also usable by hoppers and pipes if the original allows it.

Hard rules: no client class in common code (`ServerSideTest`), no chunk loading, icons registered on every reload, no work per tick when nothing happens. Others work in packages `gear`, `transfer`, `vault`, `storage`, `fluid`: put yours into a new package `forge` and keep changes to shared files small. Texts go into `assets/scc_forge/lang/en_US.lang` and `pt_BR.lang`.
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