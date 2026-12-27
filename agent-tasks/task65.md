# Task: the Breaking Calculator, all six tiers

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3. The player misses this block of the original: it "breaks" blocks out of storage without placing them, with the tool in its slot, and gives the real drops. Original (read only): `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3\de\scc\calculator/network/BreakingCalculator*.java`, `BreakingGrade.java`, `BreakingOverdrive.java`, `ReconstructorCalculator` is another block and not part of this; its screen in `client/screen`, texts `scc.gui.breaking.*`, `scc.guide.special.breaking*`, `scc.guide.tiers.breaking*`, `scc.tip.*breaking*`, models, textures and recipes in `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x`.

1. Study it completely (`docs/research/breaking-calculator.md`) and port block, six tiers, window, filters, texts in both languages, placing, network connection, sound, light, creative tab place (as in the original), crafting recipe, Star Forge upgrades, network upgrades, NEI page data (`sccport.nei`), settings, controller settings, energy use, redstone.
2. Rules of the original: takes one filtered block at a time from the network, asks the game what mining it with the tool would drop, puts everything into the inventory ABOVE the block; if not everything fits, nothing is mined. That inventory may itself be part of the network (chest, drawer, vault): then the drops are in the network at once; test this, also when the filtered block lies in the very inventory above.
3. Tiers: blocks per run 1,1,1,4,8,16; ticks 40,20,10,10,10,10; Fortune bonus 0,1,2,3,5,7, only if the tool has Fortune at all. The tool wears one point per block (Unbreaking helps) on every tier except Singularity, where it never wears, whatever tool it is. "Keep tool" (default on) stops at one point left. Tools with energy (IC2, EnderIO, our Stellar Drill) and GregTech tools with their own damage in NBT must work and wear in their own way.
4. In 1.7.10 there are no loot tables: use `Block.getDrops(world, x, y, z, meta, fortune)`, `canSilkHarvest`, `createStackedBlock`, harvest level and `ForgeEventFactory.fireBlockHarvesting`. Many blocks ask the world or their tile entity: GregTech ores and Bartworks ores above all (find out how they store the kind in this version and how Fortune works on them, read only jar in the player's mods folder). Give them a safe view of a world with that one block, never touch the real world, never load chunks. A block that cannot be judged safely is refused with a clear reason, never guessed.
5. Never create items from nothing: blocks that drop themselves with Silk Touch end or are skipped; blocks holding contents (chests, tanks, vaults, machines with NBT) keep their contents or are refused; a block whose drops can be made into the block again with gain (glowstone, clay, ...) works as in the game, no more. Fortune never applies where the game would not.
6. 1.7.10 has no block tags: a filter slot can step through the ore dictionary names of its block (`oreIron`, `logWood`), with a name pattern like `ore*`.
7. Chronon Overdrive of the Singularity needs Chronon, which cannot be made in the port yet: build the switch and logic, hide it as long as no Chronon can be had.
8. Random tests with faithful fakes: items in and out counted, tool wear exact, full inventory, tool breaking, two calculators sharing one stock, restart.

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