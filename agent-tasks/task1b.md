# Task: make the network search testable and test it (Minecraft 1.7.10, Forge)

You are on branch `1.7.10/storage-network`, in a git worktree. The Gradle project is in `versions/1.7.10`.
Read `docs/WORKFLOW.md` and the `storage` and `block` packages first.

A reviewer broke the code on purpose. 12 of 14 defects were caught by the tests. Two were NOT caught:

1. In `StorageNetworkFinder`, replacing `if (adjacent != null) {` by `if (false) {` (a double chest is then two
   inventories of 27 slots): all 13 tests still passed.
2. Changing `MAX_NETWORK_BLOCKS` from 256 to 100000: all 13 tests still passed.

The flood fill itself has no test at all.

## What to do

- Separate the flood fill from `World` with a small package-private interface (what is at a position: not loaded, hub,
  tile entity, and the chest type needed to pair double chests), with one real implementation on `World`. Keep
  `StorageNetworkFinder.find(World, int, int, int)` as the public entry point with the same behaviour. Production code
  must still never touch a position before checking that it is loaded.
- Write JUnit 5 tests of the flood fill on a fake grid with real `TileEntityChest` objects. Cover at least:
  - single chest; double chest along x and along z, reached from either half: exactly 1 inventory of 54 slots;
  - a double chest reached from both halves by two hubs is still counted once;
  - normal chest next to a trapped chest: two inventories, not a double chest;
  - chain hub -> chest -> chest behind it -> hub -> chest; loops of hubs; diagonal neighbours are NOT connected;
  - a furnace is not included and what lies only behind it is not reached;
  - a position that is not loaded is never read (the fake must fail the test if its content is read) and not crossed;
  - the 256 limit with an exact expected count for a long line of hubs and chests, including a double chest that falls
    exactly on the limit;
  - no inventory appears twice; items in the found inventories are listed with the exact total.
- For each of the two defects above, check yourself that the new tests fail when the defect is present, then restore
  the code. Say in the final answer which tests failed.
- If a test shows a real bug in the existing code, fix the code, not the test, and say so.

## Rules

- Change files only inside this worktree. No git push, no merge, no other branches, no changes to git settings.
- Do not delete or weaken existing tests. Do not weaken or disable any build check.
- Do not commit the `build`, `run` or `.gradle` folders.
- Run `./gradlew spotlessApply build` in `versions/1.7.10` until it passes, and read `build/test-results/test/*.xml`
  for the number of tests that really ran.
- Commit on the current branch with a clear message.

## Final answer

What was done, exact number of tests (run, failed, skipped), which tests caught each defect, any bug found, and what
you did NOT test.