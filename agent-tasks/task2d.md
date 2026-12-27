# Task: the last differences between our terminal window and the original (Minecraft 1.7.10, Forge)

The user compared both windows and saw that ours looks dead: lights and details of the original are missing. Original, read only:
`C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/client/screen/` (`SccContainerScreen`, `NetworkTerminalScreen`, `TerminalBar`, `WindowFade`, `SccGui`) and `StarFx`.

1. **Opening animation** `WindowFade`: the window fades in from the top in 160 ms in 8 bands and a bright line sweeps over its upper edge in 420 ms. Same numbers.
   Also for the rail of buttons. A client setting switches it off.
2. **Search field**: opens without focus, with the dark border and the grey hint; bright border and caret only after a click or when typing starts. Keys work as in
   the original: E closes the window while the field has no focus.
3. **Resize grip**: the dots at the lower right corner, and what they do in the original (window size), if it can be done without breaking slot positions.
4. **Empty state**: `StarFx.emptyState` with its moving stars instead of a plain text.
5. **Moving light under the title** (`StarFx.frame`) exists: compare speed, width and colour with the original again and keep it.
6. Everything else: go through **every** draw call that `SccContainerScreen` and `NetworkTerminalScreen` make for listing, searching, storing and taking, one after
   the other, and write a table into `docs/research/terminal-differences.md`: original call, ours, same / different / missing and why. Add what is missing.
   Hover effects, flashes when an amount changes, tooltips with their colours (`SccTooltipColors`), sounds of buttons and of opening and closing.
7. Put what every window of the mod needs (frame, fade, rail, tooltip, buttons) into a base class, because the Storage Connector and the controller use it too.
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