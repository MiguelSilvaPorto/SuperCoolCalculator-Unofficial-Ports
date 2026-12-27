# Task: recipe cache that survives a restart (Minecraft 1.7.10, Forge)

You continue on branch `1.7.10/autocraft`, on top of the `craft` package. Read it first.

The owner saw this in the original mod: preparing the recipes took very long, and it was done again on every start of the
game even when nothing had changed. That must not happen here.

1. Separate the two kinds of work and measure each with a synthetic set of 60000 recipes (print the times in a test):
   a) reading and indexing recipes; b) everything that depends only on the recipes and is costly (recipe confirmation,
   resolved ore dictionary alternatives, loops, order of depth). What depends on the items in the network is NOT stored on
   disk: the best way is chosen for the current storage each time.
2. Save the result of b) to a file and use it on the next start if nothing changed. Decide by a fingerprint of the content:
   all recipes (type, inputs, output, counts, NBT), the ore dictionary entries they use, and a format version of our own.
   Item names (`modid:name`), never numeric ids: those differ between worlds. The fingerprint does not depend on the
   order of the recipes or on the time. A changed config file or mod version alone does not force new work if the recipes
   are the same; one changed recipe does.
3. If only some recipes changed, redo only what they affect.
4. Work is done once per start at most, outside the main thread where this is safe (take the data from `CraftingManager` on
   the main thread, calculate elsewhere), and never blocks joining a world. Until it is ready, orders say so.
5. A damaged, cut off, foreign or older file is ignored and written again, never a crash or a wrong recipe. Write to a
   temporary file and then rename. The log says in one line: used or rebuilt, why, how many recipes, how many ms.

Tests: second start with the same recipes does zero confirmations (count the calls); other order gives the same fingerprint;
one changed count, NBT, ore entry, added or removed recipe is noticed and only what is affected is redone; numeric ids
swapped changes nothing; damaged files; results from cache and from scratch are identical for 500 random plans.
## Huge orders (also part of this task)

`CraftExecutor.extractAll` takes 64 items at a time and starts from the first slot of the first chest each time; `insertAll` does the same in blocks. With
1,000 chests and an order of 1,000,000 items this can freeze the server for seconds. Move items in one walk over the slots (a bulk method in `StorageLogic`
with `long` amounts, the same rules and tests as the existing ones). Test: 1,000 inventories of 54 slots, take and store 1,000,000 items, with a count of
slot reads that must stay linear (not a time limit). Results of old and new way must be equal in 500 random cases.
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