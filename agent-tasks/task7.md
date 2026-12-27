# Task: the sky of the original in Minecraft 1.7.10 (Forge), client only

Read `docs/research/star-system.md` on this branch, above all chapters 1.1, 2.1, 3.1 to 3.5 and 5. Do **steps 1 and 2** of chapter 5.2 together:
the five sky objects (red dwarf, yellow star, blue giant, neutron star, singularity) with their glow, corona, spikes, pulsar beams, nebula, twinkle,
horizon tint and the 8-frame singularity, at the same places and with the same movement as in 1.7.3. No blocks, no gameplay, no shaders, no server part.

Original code and textures, read only: `C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/fonte-1.7.3/de/scc/calculator/client/star/StarSkyRenderer.java`, `star/SkyObject.java`, and
`C:/Users/MIGUEL~1/AppData/Local/Temp/claude/s/983406654098/scratchpad/scc/x/assets/scc/textures/environment/`.

1. **The normal sky stays**: sun, moon, stars, clouds. `IRenderHandler` replaces the vanilla sky, so the handler first draws the vanilla sky (take
   the handler off the provider, call `mc.renderGlobal.renderSky(partialTicks)`, put it back in `finally`) and then adds the objects. It must not call
   itself without end, also when an exception is thrown.
2. Only in dimension 0 by default, with a list of dimension ids in the client config. A dimension that already has its own sky renderer is left alone.
3. Client config: on/off, brightness in percent. Changes work without a restart of the game if possible.
4. If drawing fails once, log one line, switch the sky off and give the normal sky back. Never crash the game, never fill the log.
5. All OpenGL state and matrices exactly as before afterwards, also after an exception. No allocation of many objects per frame.
6. The dedicated server never loads a client class.
7. The mathematics (turn, direction, altitude, visibility, alpha, colours, texture coordinates, conjunctions) in classes without OpenGL or Minecraft client
   classes, with JUnit tests against values calculated from the original formulas: all five objects at 8 times of day over 10 days.
8. A client command `/sccsky` for the reviewer: `time <ticks>` freezes the animation time, `time off`, `info` prints for each object direction, altitude
   and brightness, `look <object>` turns the player's view to it.
## Rules

- You work in your own git worktree. Another agent works on another branch at the same time: touch only the files your
  task needs. Change files only inside this worktree. No git push, no merge, no other branches, no git settings.
- Read `CONTRIBUTING.md`, `SCOPE.md`, `docs/WORKFLOW.md` and the `storage` package first. Reuse `ItemKey` and
  `StorageLogic`; do not copy them. Do not delete or weaken existing tests or any build check.
- Textures, constants and formulas of the original mod 1.7.3 may be used (MIT, XxRonaldxX). Keep the credit: a header in files that take over code, and `licenses/SuperCoolCalculator-1.7.3-LICENSE.txt` listing the files copied. Nothing from a newer version.
- Do not start the game or a server: the reviewer does that. The computer is also running the game, so run one Gradle
  build at a time and prefer `./gradlew test --console=plain` while you work.
- At the end run `./gradlew spotlessApply build` in `versions/1.7.10` until it passes, and read
  `build/test-results/test/*.xml` for the number of tests that really ran. Do not commit `build`, `run`, `.gradle`.
- Tests must be able to fail: for each important rule, break the code on purpose, see the test fail, restore it.
- Commit on the current branch with a clear message.

## Final answer

What was done, the exact number of tests (run, failed, skipped), which defects you tried and which tests caught them,
bugs found, and an honest list of what you did NOT test. A passing build is not proof that it works in the game.