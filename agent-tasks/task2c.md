# Task: third round of the storage terminal, the buttons at its left side (Minecraft 1.7.10, Forge)

The terminal of commit 5d5c3bf was checked in the real game and looks almost like the original. What is missing is the rail of buttons at the left of the
window. Read `docs/research/terminal-differences.md` and, only for comparison, `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/client/screen/`:
`TerminalScreen.java`, `NetworkTerminalScreen.java`, `TerminalBar.java`, `TerminalFilters.java`, `TerminalCategory.java`, `TerminalList.java`.

Order and place in the original at GUI scale 2 (window 194x228): buttons of 14x14 at x = -13 from the window, y = 32, 47, 62, 77, 92, 107, 122.

1. **Sort**: the same choices, order and icon states as the original, as far as the data exists on 1.7.10. It replaces our button "123". Left and right click.
2. **Category**: same categories, decided with 1.7.10 means (block, tool, food, ...). Each item in exactly the category the original rule gives.
3. **Filters window** (funnel next to the search field): by mod with counts, and clear. Fluids are left out for now.
4. **Search in sync with NEI**: only when NEI is installed, by an optional class that is never loaded without it. Off by default as in the original.
5. **More**: only the settings that make sense now. No button that does nothing: craftable, available and jobs come with autocrafting, leave their places
   free and say so in the document.
6. Choices are kept for the player on the client between openings and after a restart, in the client config folder, without writing at each key press.
7. Each button has the tooltip of the original in English and Portuguese.
8. Watch out, both happened before and only the real game showed it: never call `Tessellator.startDrawing` in `renderWorldBlock`, and everything drawn over
   items needs the depth test off. Leave OpenGL state as it was.
9. The search field accepts Ctrl+V, Ctrl+A and Ctrl+Backspace, right click clears it. Sorting and filtering 20,000 entries must not run in each frame.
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