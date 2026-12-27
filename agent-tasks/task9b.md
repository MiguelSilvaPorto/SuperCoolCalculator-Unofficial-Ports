# Task: the Storage Connector window like the original, and two costs of the cables (Minecraft 1.7.10, Forge)

The network of commit e1c0251 works in the real game. The reviewer then fixed two things: `BlockIcons.register` must take new icons **every** time (the texture sheet is rebuilt, the cable showed lava), and
the parts are drawn with the original models and UVs; and aiming at the cable breaks the cable even when a connector is behind it. Keep both.

Original, read only: `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/client/screen/StorageConnectorScreen.java`, `SccContainerScreen.java`, `StarFx.java`, `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/x`. A picture of the original window:
`C:/Users/USER/Documents/Projetos/SCC-original-estudo/fotos-telas/bloco-storage_connector.png`.

1. **Panel at the top** (`stage`): stars, the vessel with its glow, both lanes with moving arrows for import and export, what is blocked is crossed out. Ours has only a line of text. Same positions, colours, speeds.
   On a chest the vessel shows how full the container is (`SccStorageBlockEntity` branch), with the moving star for 2.5 s when the content changes. The numbers come from the server at most twice a second while the window is open.
2. **Window size**: at 854x480 with GUI scale 2 the upper part is cut off, because the window is higher than the screen. Do what the original does for small screens (`SccGuiScale`), so everything stays visible and clickable.
3. **Buttons**: the same look as in the picture (minus, plus, reset as icons in blue instead of text), the buttons of the side rail that make sense now. No button without a function: lock and fluids wait for fluids.
4. **Status line** below: what the connector touches, and why it does not work (no container, chunk not loaded, refused block, error in another mod).
5. `NetworkEvents.onChunkLoad` on the client marks the four borders of **every** loaded chunk for a new drawing, over the full height. That doubles the work while walking. Only redraw when a cable stands at that border.
6. `NetworkCache.invalidate(world)` throws away all networks of a world whenever any chunk loads or unloads. Drop only networks that touch that chunk or have sleeping links into it. Test with 50 networks and 500 chunk loads.
7. Links to other network blocks: while drawing, the world is a `ChunkCache`, not a `World`. The arm rule must be the same as on the server for every kind of network block, also for later ones.
8. Settings of a connector item: a freshly crafted connector and one that was broken without changed settings must stack.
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