# Task: storage terminal with search (Minecraft 1.7.10, Forge)

A block that opens a screen with every item of the connected storage network, with search, storing and taking.

## Behaviour

1. New block `storage_terminal`: tile entity, creative tab of the mod, recipe (4 iron ingots in the corners, 4 glass
   panes on the edges, 1 Storage Hub in the middle), names in `en_US.lang` and `pt_BR.lang`, original generated 16x16
   textures (a front with a screen, and sides). The front faces the player who places it.
2. It works on the network that touches it: `StorageNetworkFinder.find` from the terminal's own position. The terminal
   does not join networks itself. Without a network the screen says so.
3. Screen: 9 columns x 5 rows of items with the total count of each (long counts, short text such as 1.2K, 3.4M; exact
   number in the tooltip), scroll bar and mouse wheel, search box, a sort button (count or name), the player inventory
   below. The background is drawn in code or with an original texture.
4. Search on the client, not case sensitive: words must all match the name; `@text` matches the mod id. `E` typed in the
   search box must not close the screen; Escape always closes it.
5. Clicks on an item with an empty cursor: left takes up to one stack, right takes half of one stack (rounded up, of what
   is available up to one stack), shift+left moves up to one stack to the player inventory. Clicks in the item area with
   items on the cursor: left stores all, right stores one. Shift+click in the player inventory stores that stack.
6. The server decides everything. The client only sends what was clicked. The server checks that the terminal container
   is really open for that player, that the player is near, and calculates the network again for each action. A wrong or
   forged packet must never create, delete or duplicate items or crash the server. What does not fit stays with the
   player; if the player inventory is full, the rest stays in the storage.
7. The server sends the list when the screen opens, and again only when it changed (check at most twice a second while
   the screen is open). Large lists are split over several packets: thousands of different items with NBT must work.
8. If the network reached `MAX_NETWORK_BLOCKS`, the screen shows a short warning that part of the network is ignored.
   Extend `StorageNetworkFinder` in a small way for that, keeping `find` as it is.

## Structure

- Sub-package `terminal`. Pure logic (click actions on a list of `IInventory` plus cursor and player slots, search, sort,
  count text, splitting and joining lists) in classes without GUI or network code, so JUnit 5 can test them.
- Client-only classes only behind a sided proxy: the mod must start on a dedicated server.
- `SimpleNetworkWrapper` for packets. In 1.7.10 message handlers of this wrapper run on the main thread, still validate
  everything.

## Tests

At least: conservation of items over 1500 random clicks (storage + cursor + player inventory, fixed seed), every click rule,
full storage, full player inventory, items with a stack size of 1, NBT and damage kept apart, forged requests (item that is
not there, null stack, absurd button numbers), search rules, count text at the borders (999, 1000, 999999, 1000000, above
`Integer.MAX_VALUE`), splitting and joining 5000 different items, the limit warning exactly at and below the limit.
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