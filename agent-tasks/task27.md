# Task: hunt bugs in the joined network, prove each one with a test, repair it

This is a mod for Minecraft 1.7.10 (GT New Horizons). The branch joins parts that were written separately: `storage` (`StorageAccess`, `StorageLogic`, `InventoryBulkStorage`, `NetworkView`, `NetworkScanner`, `NetworkCache`, `ConnectorRef`), `fluid` (`FluidNetwork`, `NetworkFluids`), `terminal` (`ContainerTerminal`, `TerminalClicks`, `TerminalCell`, `terminal.fluid.TerminalFluidClicks`), `craft.CraftExecutor`, `controller` (tile entity, hooks), `NetworkEvents`, `SccPort`. Attack mostly the places where they touch. Do not trust comments or this text: read the code and prove it.

Look for, in this order:
1. **Items or fluids lost or made**: two connectors on one chest with different filters, priorities or directions; double chest with a connector on each half; one half unloaded; import only and export only; storage that lies, throws, swaps stacks, gives out its own `ItemStack` object, changes while it is read; more than 2^31 items; stack sizes above 64 and 1; items with NBT; crafting whose result feeds its own ingredient; rollback when the network is full, when the chest vanishes in the middle, when a filter blocks the way back (`getHomeless`: is it handed out by every caller?).
2. **Stale cache**: chest placed, broken or replaced in front of a connector, neighbour chunk loads or unloads, world unloads and another one loads in single player (static maps!), dimension change, many worlds, memory that is never freed.
3. **Wrong counts**: the `seen` set, hidden slots, sided machines, drawers behind a controller, ender chests, fluids seen from two sides.
4. **Cheating packets and rights**: far away, closed window, wrong dimension, spectator or fake player, huge or negative numbers, flood of packets.
5. **Speed**: work that grows with the square of connectors or slots; what one open terminal costs per tick with 300 chests; measure with invented storages and write the numbers down.
6. **Server without client classes**: any class that a dedicated server loads and that touches client code.

For each bug: a test that fails now and passes after the repair, the smallest correct repair, no change of tested behaviour without saying why. A suspicion without proof goes only into the report `docs/research/hunt-network.md` (short, English): bugs found with severity, what was attacked without a finding, suspicions. Commit after each repair. Three others work in packages `order`, `transfer` and `gear`: stay out of those; do not rename or move classes.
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