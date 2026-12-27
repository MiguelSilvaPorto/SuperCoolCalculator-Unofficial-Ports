# Task: A storage that cannot bring a server down

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3 (item, fluid and energy network storage with autocrafting), a port of Super Cool Calculator 1.7.3. Source of the original, decompiled, read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3\de\scc\calculator` (`network/SccItemStore`, `network/NetworkView`: indexes `byItem`, `exact`, cached stock with a version). Benchmarks of today's code to reuse: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\peso\src`.

The owner's wish: it must be almost impossible that our storage brings a server down. The usual player puts a mob trap on it: tens of thousands of swords, bows and armour pieces, each with its own damage and enchantments, so nearly every item is a kind of its own; and billions of plain items beside them. A server tick has 50 ms for everything.

Measured today: with 30,000 kinds one count takes 0.7 ms, one extract 3 ms, one insert 7.6 ms, although the vault has a hash index (0.0002 ms); with 1,000 kinds with NBT 5 to 14 ms. Breaking a vault with 500 NBT kinds froze 13 seconds.

1. Keyed way: `BulkStorage` offers optional keyed count, insert and extract; `VaultItemStore` answers from its index without building stacks or copying NBT. `StorageLogic`, `NetworkView`, `ConnectorInventory` (`KeyedNetworkInventory`) and every other user take it when it is there; foreign chests, drawers and barrels keep the scan. Removing a kind from the vault must not search a list (`content.remove(entry)` is linear): keep slot numbers stable or swap, and prove that nobody relies on the order. Filters, priorities, export/import only, hidden kinds, creative and void storages keep their exact behaviour.
2. `ItemKey`: immutable, so hash computed once; quick unequal answers before NBT is compared; one shared instance per kind where it costs no leak.
3. One stock snapshot for each `NetworkView` with a version number that rises with every change; everybody who lists the stock (terminals, availability, monitors, order triggers, transfer calculators with crafting) shares it, unmodifiable, updated by the difference, not rebuilt. Foreign storages that change without telling are looked at with a time budget and in turns.
4. Breaking a vault (`splitStore`, today quadratic), saving, loading and the tile's packets: linear, 50,000 kinds without a freeze.
5. Minecraft 1.7.10 silently does not save a chunk above about 1 MB compressed (`RegionFile`): the contents of a large vault therefore live in their own file of the world, written safely (new file first, then replace, last good copy kept), only when changed, never on every autosave for unchanged vaults, moved over once from the chunk without loss, following the vault when it is broken and placed again, never two vaults with the same content (copy by creative pick block, world edit, backup). A damaged file must not delete anything nor crash: the vault says so and refuses work. Study first which way is safest and write down what happens at a crash between the two saves; items must neither vanish nor double beyond what Minecraft itself does with a chest and a player.
6. Item Collector, Transfer Calculator, Interface (`parts/TileEntityInterface` rebuilds the whole list on each slot question of a pipe), Requester and Breaking Calculator: a time budget for each network and tick, work goes on next tick in turns; a full network is not asked again for every item on the floor; importing one stack takes one pass whatever the number of kinds.
7. Network scan, controller and battery lists once per view and version, not once per machine; a redstone pulse beside a cable must not scan again.
8. Tests: the numbers of operations are counted, not only times (no `getPrototype` in a keyed count or extract with 50,000 kinds; one snapshot for ten readers), random traffic compared step by step with a simple slow model, nothing lost or doubled, save and load of 50,000 kinds with NBT, a file cut off in the middle, a crash between saves. Write a benchmark that can be started by hand and put before and after into `docs/research/storage-speed.md`.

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