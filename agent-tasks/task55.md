# Task: the Distributor, power for every machine without cables, GregTech included

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3 (GregTech 5.09.54.279, TecTech, EnderIO, IC2). In the original (read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3`, texts `scc.gui.distributor.*`, `scc.guide.energy.dist`, item `fe_module`; pictures and models in `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\x\assets\scc`) the Distributor with an FE Module powers every machine around it straight from the network; higher tiers reach farther, up to all dimensions. The port only has the engine (`processing/DistributorEngine`, `DistributorClassifier`, `DistributorEndpoint`, `RfEnergyEndpoint`, `EnergyInfo`), but no block, item, window or recipe. The player wants it, and it must drive GregTech machines of every voltage without a converter from another mod.

1. Study the original completely and write `docs/research/distributor.md`: block, tiers, ranges, rates, loss, area and linked mode, exclusions, batteries, links with the Network Tool, beams, window, modules, texts, recipes. Build block, all tiers, item, window, overlay, recipes, texts (both languages), so it looks and works the same.
2. GregTech (read the real classes with `javap` from `C:\Users\USER/AppData/Roaming/PrismLauncher/instances/GT_New_Horizons_2.9.3_Java_17-26/.minecraft/mods/gregtech-5.09.54.279.jar`, read only): `IBasicEnergyContainer`, `IEnergyConnected.injectEnergyUnits(side, voltage, amperage)`, `BaseMetaTileEntity`, `maxEUInput`, `maxAmperesIn`, `getInputVoltage`, energy hatches of multiblocks, laser and multi-amp hatches, wireless hatches (leave alone). Each target gets exactly ITS voltage, never more (a machine explodes from too high voltage), and as many amperes as it takes, so that it never slows down in any recipe of its tier; from ULV to MAX. Return value is the number of amperes taken: pay only for what was taken. Rate FE to EU comes from GregTech's own config (`GTValues`/`GTConfig` EU to RF, the player's pack: 1 EU = 3.6 FE); round so that no power is created. No GregTech installed: nothing of it loads.
3. A machine must keep its buffer full through its strongest recipe including overclocks: measure with a fake that burns `EU/t = voltage * amps`. Cost per tick must stay small with 500 machines: only ask machines that are not full, spread over ticks, no scan of the world each tick.
4. All dimensions at the highest tier, loaded chunks only, never loading one; correct when a dimension is unloaded, a machine is removed, the server restarts.
5. Receiving: the network also takes GregTech power (Controller, Energy Storage and Star Quarry already implement `IEnergyReceiver`; check that a cable of every voltage may be connected and that nothing explodes or is lost), and fills the largest Energy Storage without overflow (long values, not int).
6. Batteries and generators are never fed by default (loop); GregTech battery buffers, transformers, cables and dynamo hatches count as such.
7. Known faults of the original that the player met and that must not come back (they were repaired later): (a) a machine whose buffer also gives power out was taken for a battery and not fed; switching batteries on then made a loop with the source battery. (b) A linked machine was fed only when it had run EMPTY, then waited about a second: an empty buffer looked like a consumer, a full one like a battery, so the kind changed with the fill level. The kind must never depend on how full a block is, and a fed machine is topped up every tick it accepts power, never skipped for seconds. (c) A linked block is always a consumer, whatever it exposes. (d) Every row in linked mode has a small x that removes the link, also for blocks that are gone. Add a setting for pack makers and players: per block or per mod "always machine" / "always battery" / "never" (config and a button in the window), since 1.7.10 has no block tags. Test each of these at every fill level from empty to full, with a source battery beside them: the battery may only lose power. Check the classifier against the real energy blocks of the pack (GregTech, EnderIO, IC2, Railcraft, Thermal/CoFH style blocks, BuildCraft) and put the list in the study.
8. Tests with faithful fakes for every voltage and 1, 2, 4, 16 amperes: energy taken from the network equals energy received times the rate plus loss, never less; no machine ever gets a higher voltage. Describe for the reviewer how to try it in the real pack.

Another agent works in `processing/ProcessingEngine` and `GregTechMachineTarget` (`agent/omp/gregtech-circuits`): do not touch these.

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