# Task: Network Cable and Storage Connector instead of the hub (Minecraft 1.7.10, Forge)

Read `docs/research/network-blocks.md` on this branch first, above all chapters 1, 2.1, 5, 6 and 8. The original has no hub. Do part **A, steps 1, 2, 3
and 5** of chapter 8.3, without energy and without the controller. Original source, read only: `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/` and `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/x`.

1. **Network Cable**: joins cables and every block of this mod, never a chest. Core and arms with the shape, texture and animation of the original, right
   collision and selection boxes, correct in the inventory. Joins and gaps appear at once when a neighbour is placed or removed, also for other players and
   after loading a world. Do not send packets for what the client can work out from the neighbour blocks.
2. **Storage Connector**: a 3 pixel plate that faces the one container in front of it, with the neck to the cable. Placement like the original: clicked on a
   chest it sits next to the chest and faces it; clicked on a cable it sits on that side of the cable. **Several connectors on one cable block, one per side,
   must work** as in the original (cable with parts in one tile entity). Breaking one part drops only this part. Never lose a part or a cable.
3. Its settings with the defaults of chapter 1.5: flow (both, import, export), store and take priority, filter of 27 slots (whitelist or blacklist, exclude,
   ore dictionary instead of tags), "filter also hides", and the rotation. Leave out fluids, void mode, energy and drain, and list them as not done.
   The screen has the look of the original (`SccGui` colours, frames, buttons, side rail).
4. **One double counting rule:** the same storage reached by two connectors counts once, both halves of a double chest too. Sided inventories are read through
   the side the connector touches (`ISidedInventory` rules for insert and extract).
5. One small class decides what storage stands at a position and side (`StorageAccess` or a similar name). Another agent is writing support for drawers and
   other special storages at this moment, on another branch, for the old hub; it will be plugged in there. Do not write that part.
6. An exception thrown by a storage of another mod never crashes the server and never loses or duplicates items: this storage is left out, with one log line
   per storage type.
7. The network is not searched again for each call: a cached result that is dropped when a block of the network, a neighbour or a chunk changes. The
   contents of the chests are never taken from an old copy when items move.
8. Remove the hub: block, tile entity, recipe, texts, texture. Keep every rule its tests protect (double chest, limit 4096, unloaded chunks never loaded,
   conservation of items) by moving those tests to cables and connectors, not by deleting them.
9. Recipes, names (English and Portuguese) and tooltips of the original for both blocks. In 1.7.10 there are no iron nuggets: choose the closest and note it.
10. New tests at least: arms for all 64 combinations of neighbours, two connectors on one chest, connector on each of the 6 sides, 6 connectors on one cable,
   priorities for storing and taking, flow, each filter rule, save and load of a cable with parts, 1,500 random moves without loss with fixed seed.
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