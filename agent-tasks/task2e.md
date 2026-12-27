# Task: fifth round of the terminal: pinned items, search history, window position, sounds (Minecraft 1.7.10, Forge)

`docs/research/terminal-differences.md` lists what the original 1.7.3 has and ours lacks. The user asked for these now. Original, read only: `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/client/screen/` (`NetworkTerminalScreen`, `TerminalBar`,
`SearchBox`, `SccContainerScreen`), `client/` and `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/x` for texts and textures. Same look, keys, limits and defaults as there.

1. **Pinned items row** (table row 30): how an item is pinned and unpinned, order, amount shown also when it is 0, clicks work like in the list. Kept per player as in the original, kept after a restart.
2. **Search history** (row 17): up and down keys, the 1500 ms settle time, limit, no doubles, kept as in the original.
3. **Window dragging, pin and saved position** (row 8), only if it stays on the screen after a change of size or GUI scale. Slots and clicks must follow the window.
4. **Sounds for taking and storing** (row 46), at most every 5 ticks per player, sent by the server.
5. **Title** shrinks instead of being cut (row 1).
6. Correct the table afterwards.

**Not now**: the plus badge, recent orders and jobs. They need the autocrafting that another agent repairs at this moment. Prepare **nothing visible** for them. Fluids: also another agent.

Mistakes that only the real game showed before, do not repeat them: icons must be registered on **every** texture reload; no `startDrawing` in `renderWorldBlock`; `GuiContainer.drawScreen` leaves the item light on, everything drawn after it gets dark
(`SccContainerScreen.drawScreen` handles this now); an item with a glint needs the depth test and a zLevel in front of its background; text widths differ per language; vanilla fields and methods have other names in the real game, never look them up by the
development name.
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