# Task: repair the fixes of the reported faults

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3. The branch of this worktree holds 22 commits, each a fix for a fault that players reported (`docs/research/reported-faults.md`). A second reader found that several of them are wrong. The branch ships only when they are gone. For EACH point: first check the claim in the code, then a test that fails as described, through the same calls as the game, then the smallest fix, then a commit. If a claim is wrong, say why with file and line. Paths below are under `versions/1.7.10/src/main/java/io/github/miguelsilvaporto/sccport/`.

1. DOUBLES ITEMS. `processing/ProcessingOrderJob` about 99: a table step that uses up part of its own output ("1 A + 8 B gives 4 A") leaves A out of `itemsUsed` but credits the full output, one A for free per run. Credit the net gain. Count items exactly in an order that mixes machine steps and such a table step.
2. TAKES THE PLAYER'S ITEMS. `processing/MachineTargets` about 148-199: only the touched face of an ISidedInventory is read, any extractable slot counts as output, an exception on an empty slot makes the output an input. From the side of a brewing stand the bottles become outputs and idle Pull removes them. Read all six faces; input is what `canInsertItem` and `isItemValidForSlot` accept; output is extractable and not insertable; an exception means unknown, never input. Test with the furnace, the brewing stand, a machine with input above and output below, one whose `canExtractItem` throws on null.
3. `processing/ProcessingEngine` about 694: idle Pull is on by default and empties any chest or plain inventory a calculator faces, one stack a second. An existing base must not change: idle Pull only from recognised machines; for plain inventories only if the player switched it on after this version. Claims live only in memory: after a restart a calculator must not pull the result of an order that has not yet reclaimed its machine.
4. `craft/CraftPlanner` about 1033 and 2362: an ore dictionary slot whose alternatives include the output counts as self-consuming even when others are in stock, so "any X gives this X" is refused. The seed path is only for a slot whose sole alternative is the output.
5. `processing/ProcessingEngine` about 2033: a press or mould is taken out of a machine object that is no longer in the world (broken, or its chunk reloaded). Find the machine in the world by its id first, else give up the ownership without taking anything.
6. `processing/MachineTargets` about 54: raw block metadata holds facing and state, so a saved recipe stops matching after the machine turns or runs. Use `damageDropped`. GregTech machines are told apart by their meta tile id. Recipes saved with the old name still match.
7. `client/NeiCustomRecipeAdapter` about 179: a recipe that needs the filled bucket or cell itself is saved with fluid instead. Split only fluid displays here, on the outputs too; the existing test asserts the wrong thing, correct it.
8. `processing/FluidOutputStorage` about 56: outputs of all steps are summed although later steps use them up, so good orders are refused. Go through the steps in order.
9. `parts/TileEntityConstructor` about 301: with `id|5` and no damage 5 in stock it places another damage; for `gt.blockmachines` that is another machine. Falling back is only for entries without a damage.
10. `transfer/FilterList` about 260: old saved filters now match one damage only, and old deny entries let the other variants through. Give the NBT a version and keep the old meaning for old entries, as `ItemFilter` does.
11. `processing/GregTechMachineTarget` about 77: read how GregTech uses `mOutputBlocked`; a machine stuck on a full output has to be emptied by idle Pull.
12. `transfer/TransferEngine` about 95: `roomInContainer` ignores the sides set by hand, so items may be ordered that are never inserted.

Then correct the rows of the research document that say more than is true (180, 291/330, 361), and add a random test of at least 300 seeds: machines of several slot layouts, orders, cancelling, idle Pull and Drain, player's own items inside; nothing the player put there may move, nothing lost, nothing doubled.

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