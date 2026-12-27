# Task: findings from the real modpack (Minecraft 1.7.10, Forge)

You continue on branch `1.7.10/mod-storages`. The reviewer ran the hub on a server with all of GregTech: New Horizons 2.9.3 against every chest,
barrel, drawer and crate. Full output: `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/port/gtnh-storages.txt` (CERTO = right, IGNORADO = not part of the network, ERRADO = wrong).

1. A storage of another mod may throw: `avaritiaddons` Infinity Chest says it has 244 slots, but `setInventorySlotContents(243, null)` throws
   `ArrayIndexOutOfBoundsException` (its slot 243 is a virtual "add to a matching slot" slot, and its set MERGES into another slot or swaps sizes).
   An exception from another mod must never crash the server and never lose or duplicate items: that storage is left out for this operation, with
   one log line per storage type, not one per tick. After every write look at what really arrived instead of assuming it.
   Slots of this chest hold up to `Integer.MAX_VALUE` items: treat it as bulk storage, never exceed it, no overflow to negative numbers.
2. **The hub is going away.** Another agent replaces it with the Storage Connector of the original: a plate the player points at ONE container on purpose.
   So offer one entry point that answers "what storage stands at x, y, z, touched from this side", for exactly one block (both halves of a double chest),
   without searching a network: `StorageAccess.at(World world, int x, int y, int z, int side)` returning a `BulkStorage` or null, plus an identity so that
   two connectors on the same storage count once (Ender Storage colours, drawers behind a controller, double chests). Keep the finder working on top of it.
3. What the player points at may be any `IInventory`. `ISidedInventory` blocks (AE2 sky stone chest, draconium chest, Automagy chests, ProjectRed barrel,
   machines) follow their own rules for the touched side: `getAccessibleSlotsFromSide`, `canInsertItem`, `canExtractItem`. A small documented list, which the
   config can extend or shorten, refuses blocks that lose or drop what is put in, such as the Botania open crate. The old search by the hub keeps its
   stricter rule: no machines.
4. Two Ender Storage chests of one colour with 10 stones were counted as 20: confirm with a test that this is fixed.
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