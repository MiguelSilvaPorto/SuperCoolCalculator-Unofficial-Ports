# Task: the vault's own file must never lose, double or lock anything

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3. Commit c07e550b lets big item vaults keep their contents in `scc_vault/<uuid>.dat` and shares one stock snapshot. A second reader went through it and found the defects below. The branch ships only when they are gone. For EACH: first a test that fails as described, through the SAME calls as the game (`TileEntity.createAndLoadEntity(tag)` with `worldObj` null, then `setWorldObj`, then `validate()`; `writeToNBT` by the chunk save; `onChunkUnload`; `invalidate`), then the smallest fix, then a commit.

1. BLOCKER. `TileEntityItemVault` about 169-185: the game reads a tile entity before it has a world, so the directory is null, the vault is marked damaged and empty, `validate()` never tries again, and the next save drops `storeVersion`. Without a world only remember id and version and write them back unchanged; claim and load in `validate()` or at first use. No world access against the trap of `LoadingBlocksTest`.
2. A failed write (disk full, a backup tool holding the file open on Windows) is ignored: chunk saves the old version, everything since is gone; breaking the vault ignores `flushForDrop()==false`; a tier upgrade reads the stale file. On failure write the contents inline (or keep the tile dirty and loaded, and tell the operators), and when dropping fall through to `splitStore`. Try again a few times before giving up.
3. Break, place, change, break, crash before the autosave: the older item loads the newer file (loss and doubling). An item placed must get a fresh id and copy, the old file stays untouched; the item carries `storeVersion`. Two flushes since the last chunk save leave main and `.bak` both newer: never return the newest silently, keep the versions the world may still refer to.
4. Two items with one reference in two dimensions, or the second placed after the first is unloaded, write one file. Claims have to be per world folder, not per `World`, and the rule of 3 applies.
5. A failed copy leaves a fresh id without a file: keep the old id and refuse work, contents untouched.
6. The 60 KiB limit is per vault; 18 vaults in one chunk pass 1 MB and the chunk is silently not saved. Lower it (about 8 KiB) and count what the other tiles of ours in the chunk hold.
7. The snapshot applies a difference although the storage changed outside in between (`NetworkView` about 534): only when the version is exactly one higher, else read again.
8. Foreign storages are resolved once per view: a barrel placed beside a connector never appears; a chest whose chunk was reloaded is read from the dead tile; the filter's decision per slot is kept for ever. Resolve again at the start of every pass.
9. A running rebuild is restarted by every change and may never finish: let it finish, then one more.
10. Item Collector: one item that nobody accepts blocks all behind it.
11. Breaking Calculator carry adds a full operation every tick. 12. Files of emptied and destroyed vaults stay for ever: a careful clean-up that only touches files that no loaded or saved vault can refer to, at least 30 days old, moved into a folder `scc_vault/old`, never deleted; a line for operators in `/scc status`.

Then: breaking a vault with 50,000 kinds still stops the server for 1.6 seconds. With 3 the item can simply carry the reference to a finished file: no splitting needed. Bring it below 50 ms, splitting only when no file can be written.

Then a random test of at least 500 seeds over a simulated world folder with several dimensions: place, change, break, carry, copy, unload, reload, save chunk, save file, crash at every point between, failed writes, restored backup of the folder. After every reload the contents equal the last state that chunk and player save agree on; items are counted exactly. An old world with contents in the chunk loads and moves over. Document in `docs/research/storage-speed.md` what a player loses at worst in a crash (it must be the same as with a vanilla chest).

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