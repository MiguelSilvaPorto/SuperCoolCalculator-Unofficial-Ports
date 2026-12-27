# Task: storage network (Minecraft 1.7.10, Forge)

You work in a git worktree of an unofficial 1.7.10 port of Super Cool Calculator. The Gradle project is in `versions/1.7.10`.
Read `CONTRIBUTING.md`, `SCOPE.md` and `docs/WORKFLOW.md` first, then the existing source.

## Goal

A "Storage Hub" block that joins the chests connected to it into one storage. No GUI and no terminal in this task:
a later task builds the terminal on top of this code.

## Behaviour

1. New block `storage_hub` with a tile entity, registered in the mod class, in its own creative tab, with a crafting
   recipe (8 cobblestone around 1 vanilla chest), a name in `en_US.lang` and `pt_BR.lang`, and a simple original
   16x16 PNG texture that you generate yourself. Do not download or copy textures.
2. The network is found by a flood fill from the hub through the 6 faces: it goes through other hubs and through any
   block whose tile entity is an `IInventory`. It stops at 256 blocks and never loads chunks (check
   `world.blockExists` before touching a position).
3. A vanilla double chest counts once: both halves together are 54 slots, never 108, and its contents are never
   counted twice.
4. Furnaces and other `ISidedInventory` machines are NOT part of the storage and the flood does not go through them.
5. Operations, all on the server side:
   - list: total count (as `long`) per distinct item. Items are the same only if item, damage AND NBT are equal.
   - insert(ItemStack, simulate): fills existing matching stacks first, then empty slots. Returns what did not fit.
     Respects `isItemValidForSlot`, `getInventoryStackLimit` and the item's max stack size.
   - extract(prototype, amount, simulate): returns up to `amount` items as one stack, at most one max stack size.
   - `simulate = true` changes nothing at all.
   - Items are never lost or duplicated. ItemStacks passed in are never modified. Returned stacks are copies.
   - Call `markDirty` on every inventory that changed.
6. The network is recalculated on each operation. No caching in this task.
7. Right-clicking the hub with an empty hand sends the player a translated chat message with the number of
   inventories, slots used / slots total, and total item count.

## Structure

- Java package `io.github.miguelsilvaporto.sccport`, sub-packages `storage` and `block`.
- Keep the insert/extract/list logic separate from the world search, so it can be tested on a plain list of
  `IInventory` without a running game.
- Server-side classes must not reference client-only classes: the mod has to start on a dedicated server.

## Tests

- JUnit 5 tests in `src/test/java`, for the logic, using simple fake `IInventory` implementations.
- Cover at least: conservation of items in random sequences of inserts and extracts (fixed seed, at least 1000 steps),
  NBT and damage kept apart, simulate changing nothing, full storage returning the remainder, items limited to a
  stack size of 1, slots that refuse an item, input stacks not modified, counts above `Integer.MAX_VALUE`.
- Add the JUnit dependencies and configuration needed so that the tests really run in `gradlew build`.

## Rules

- Change files only inside this worktree. No git push, no merge, no other branches, no changes to git settings.
- Do not read or change anything elsewhere on this computer, except what Gradle does by itself.
- Do not weaken or disable any build check. Do not commit the `build`, `run` or `.gradle` folders.
- Run `./gradlew spotlessApply build` in `versions/1.7.10` until it passes, and look at
  `build/test-results/test/*.xml` to confirm how many tests really ran.
- Commit your work on the current branch with a clear message.

## Final answer

Say plainly: what was done, the exact number of tests from the XML files (run, failed, skipped), and a list of what
you did NOT test. A build that passes is not proof that the block works in the game: do not claim that it does.
