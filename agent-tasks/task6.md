# Task: chests, drawers and barrels of other mods in the storage network (Minecraft 1.7.10, Forge)

`StorageNetworkFinder` takes every `IInventory` that is not `ISidedInventory`. In GregTech: New Horizons 2.9.3 that is wrong twice:

- **Ignored:** Storage Drawers (drawers, controller, slave), JABBA barrels and GregTech super and quantum chests are
  `ISidedInventory`, like furnaces, so they are never part of the network.
- **Counted twice:** two Ender Storage chests of the same colours and owner are ONE storage. The network would list the
  items twice and promise space that does not exist.

The jars are in `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/gtnh/test/mods` (read only; look at them with `javap`). Use `compileOnly` dependencies from the GTNH maven where they exist, else
their public API interfaces. Our mod must start and work without any of them (no class of another mod is loaded then).

## Behaviour

1. Bulk storage: a small type for storages whose slots hold more than one stack (drawers, barrels, deep storage). `StorageLogic`
   lists, inserts and extracts through it with exact `long` or `int` counts. Existing signatures (`List<IInventory>`) stay as they are:
   other agents build on them right now. `simulate` changes nothing. Locked, void and creative upgrades: a locked empty drawer keeps its
   item; a void upgrade must not make the network destroy items while there is room elsewhere (use it last, and never on purpose);
   creative storages are left out.
2. **Drawer controller** (the owner expects trouble here: one controller joins many drawers with many items): it gives access to all its
   drawers. A drawer reached both directly and through a controller or slave, or through two controllers, counts ONCE. Listing, inserting and
   extracting with a controller of 200 drawers must be fast: one pass, no search over all drawers per item or per slot; measure it
   in a test and write down the numbers. Look at how the controller itself finds the right drawer and use that where it is right.
3. Shared storages count once: same underlying storage object (Ender Storage by its storage, not by its position), also when it is empty.
   As a general safety net two inventories that return the very same `ItemStack` objects are one.
4. Machines stay out: furnaces and GregTech machines are not storage. Only the known storage types above are let in.
5. A drawer that converts (compacting drawers: ingot, block, nugget share one amount) must never list or give more than there is: taking 9 ingots
   lowers the blocks. If this cannot be done safely, leave compacting drawers out and say so.
6. The flood goes through the new storages like through chests; the limit of 4096 stays.

## Tests

JUnit 5 with fakes for each kind: exact counts above 64 and above `Integer.MAX_VALUE` in total, conservation over 1500 random operations on a mix of
all kinds, simulate, locked and void, shared storages (empty, full, both reached), drawer reached twice, 200 drawers behind one controller
with a call counter (upper limit on calls), compacting amounts, starting without the other mods.
## Rules

- You work in your own git worktree. Another agent works on another branch at the same time: touch only the files your
  task needs. Change files only inside this worktree. No git push, no merge, no other branches, no git settings.
- Read `CONTRIBUTING.md`, `SCOPE.md`, `docs/WORKFLOW.md` and the `storage` package first. Reuse `ItemKey` and
  `StorageLogic`; do not copy them. Do not delete or weaken existing tests or any build check.
- No code, textures, texts or models from the original mod. Original work only.
- Do not start the game or a server: the reviewer does that. The computer is also running the game, so run one Gradle
  build at a time and prefer `./gradlew test --console=plain` while you work.
- At the end run `./gradlew spotlessApply build` in `versions/1.7.10` until it passes, and read
  `build/test-results/test/*.xml` for the number of tests that really ran. Do not commit `build`, `run`, `.gradle`.
- Tests must be able to fail: for each important rule, break the code on purpose, see the test fail, restore it.
- Commit on the current branch with a clear message.

## Final answer

What was done, the exact number of tests (run, failed, skipped), which defects you tried and which tests caught them,
bugs found, and an honest list of what you did NOT test. A passing build is not proof that it works in the game.