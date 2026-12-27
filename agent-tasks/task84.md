# Task: orders in many machines must never hang, lose or double anything

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3. Commit bdf4390 lets one order work in many machines at once. A second reader went through it and found the defects below by reading. Your worktree holds it joined with the integration branch (`agent/claude/many-machines-joined`). It ships only when these are gone. For EACH: first a test that fails as described, with a fake world that behaves like the game (new tile entity object after a chunk reload, new slot objects every tick, tools moved by the player), then the smallest fix, then a commit. J = ProcessingOrderJob, E = ProcessingEngine, L = OrderLedger, all in `processing`.

1. An order blocks itself with its own parked mould (J contentsUsable/ensureTools, about 1595, 1848-1886, 1939): step 1 leaves mould M1 in the only machine, step 2 needs M2 or none there and waits for ever; also when the only M is parked in one machine and another machine needs it. Recover parked items that the next step does not need, or that another machine needs, from idle unowned machines first.
2. A finishing order takes the mould out of a machine another order is using (J recoverLedger, L recover): never while the machine has an owner; a stalled use must be able to fetch the tool again from the network.
3. The player takes a parked mould out by hand: L keeps the entry, the order stays RETURNING for ever. Nothing taken and none there: drop the entry.
4. Chunk unloaded and loaded again without a restart (E tickOffers): the offer matches by id but `machine` stays the dead tile entity. Orders and cancels hang, and a cancel may take inputs from the dead tile while the real one still has them (doubling). Rebind to the new target when its identity differs. This is older than bdf4390 and must also be right for one machine.
5. Restart in the middle of a cancel or abort (E tickBound, `phase != STOPPING` else branch): the machine's contents are forgotten. Wait for the machine as in the other phases. Older as well.
6. Calculator broken or turned while its machine still stands: looks like an unloaded chunk, waits for ever, also on cancel. If the calculator's chunk is loaded and it is gone, stop and recover through the bound machine; other machines take over the runs.
7. Orders of separate networks share one quota (WorldOrderHost, OrderShare, J 1485): use the real network; an order counts only when it has a machine of that kind.
8. Two fluids, the second one short (E about 1292): the first is already in the machine and never owned or returned. Roll the run back; wait and retry instead of failing the whole order.
9. The candidate cache is cleared every tick in the real game because slots are new objects (J 1034-1056, NetworkMachines). Compare position, machine identity and settings. Extend `ManyMachinesCostTest` to new slot objects every tick: 200 machines, 20 orders, below 2 ms per tick.
10. The ledger is dropped while offline: `ledgerMissingTicks` rises once per missing machine, and offline time counts. Once per tick, only while the network is loaded, and never forget a tool of a machine that is only unloaded.
11. One special item (data stick, lens), two machines, several runs each: must alternate or stay with one, never stall.

Then a random test over at least 500 seeds that mixes: several orders and networks, few tools, cancel, break, unload and reload, restart with save and load, full storage, power cuts, player hands in machines. After everything is loaded again every order must end within a bounded number of ticks, and items, fluids and tools are counted exactly. A failing seed is a defect to fix, not a seed to leave out.

Do not change: windows, texts apart from what a new message needs, the planner, `storage`. Another agent makes multiblocks into single machines on branch `agent/omp/gregtech-circuits`; keep `GregTech*` files out of this. Study: extend `docs/research/many-machines.md` by a table (defect, test, fix).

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