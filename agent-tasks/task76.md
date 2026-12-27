# Task: The bright sparks of the original

A Minecraft 1.7.10 mod for GT New Horizons 2.9.3, a port of Super Cool Calculator 1.7.3. Source of the original, decompiled, read only: `C:\Users\MIGUEL~1\AppData\Local\Temp\claude\s\983406654098\scratchpad\scc\fonte-1.7.3\de\scc\calculator`.

Films of both games side by side showed it: when a Star Forge or a Sky Harvester assembles, the original throws many big bright white sparks that float slowly and fade; ours shows small dark dots, because `ForgeSounds.burst` uses `enchantmenttable` and `portal`. 1.7.10 has no `END_ROD`, `ELECTRIC_SPARK`, `REVERSE_PORTAL`, `FLASH` particle.

1. Study with `grep -rnE "ParticleTypes\."` every particle of the original, with place, count, spread and speed. Write `docs/research/sparks.md`: a table original place, our place, what ours uses today, what it must use. Compare with every `spawnParticle` and `func_147487_a` of ours (`git grep`).
2. Four client particles as in Minecraft 1.21.1 (write them yourself from their known behaviour: life, size, gravity, friction, shrinking, fading from white to the end colour, full brightness, no collision where the original has none). `END_ROD` uses the spark frames that 1.7.10 has in its own `particles.png` (as `EntityFireworkSparkFX`): no picture of Mojang may be added to this repository. `REVERSE_PORTAL` moves away from its start and shrinks; `FLASH` is one big short light. Colours of `DustParticleOptions` with its size go through a small helper too, where the size of the original differs from `reddust`. `reddust` in 1.7.10 ignores speed: where the original gives dust a speed (`ForgeClient`, `HarvesterClient`: towards the focus or the lens) ours must move as well.
3. Common code calls one small class (`sparks` package, no client class in it, `ServerSideTest`); the server sends one message per burst with kind, place, count, spread and speed, only to players nearby in the same dimension (64 blocks as `StarBurstPayload`), and the client makes the particles. The client checks every number it receives (counts limited, no NaN). Respect the setting for star animations and the particle setting of the game (all, decreased, minimal).
4. Replace every place where ours differs, with exactly the original's kinds, counts, spreads and speeds. Start with `StarBurstPayload.handle` (kinds 0 to 4), then forge, harvester, quarry, anvil, gear (`BladeAbilities`, `BowAbilities`, `ExoEvents`, `GearEvents`, `ModuleEvents`, `PlasmaSickleEntity`, `ShieldEvents`, `StarArrowEntity`, `TimeStop`), upgrades and network sparks (`SccSparks`, `UpgradeFxClient`). Features not ported yet are only listed in the study.
5. Drawing restores all state of the game; particles draw with the game's own particle layers, no texture bound and left. Nothing per tick when nothing happens.
6. Tests: the table of kinds equals the original's numbers, the message round trip and its limits, movement and life of each particle as plain calculations without a game window, no server class loads a client class.
7. Write at the end what a reviewer has to look at in the real game, step by step.

Also learnt: `mergeItemStack` ignores the limit of a slot and loses the rest; work outside the main thread must run on a thread named exactly `Server thread` when it asks items of other mods.
Traps already met this night, do not repeat:
- a tile entity must not ask the world for a block in `validate` or `readFromNBT` before `World.blockExists` (`LoadingBlocksTest`);
- the tier must be known before the content is read after a restart (`VaultReloadTest`);
- no client class in common code (`ServerSideTest`); no own interface method with the signature of a Minecraft method (`RenamedMethodsTest`);
- `@SubscribeEvent` only on methods that take an Event; server starting and stopping are no such events (`SubscribedEventsTest`);
- `posY` of the player is the height of the eyes in his own game and of the feet on the server;
- a window laid out at its real place must not be translated again; long tooltips have to be wrapped; a window must not pause the game;
- two window numbers must never be the same: look at `SccPort` and `TerminalGuiHandler`; two recipes must not have the same ingredients;
- no setting, button or text without code behind it; drawing restores light, depth, blend and texture state.

Items, fluids and energy must never be lost or doubled: full output, broken block, chunk unload, restart in the middle of work. A test for each. Commit after each step, each step has to work by itself. Leave the packages of others alone.
Hard rules, each one broke the mod before: no client class in common code (`ServerSideTest`: the dedicated server crashed); no method in an interface of ours with the name and parameters of a Minecraft method (`RenamedMethodsTest`: chests were changed without being saved); in Forge's `ISpecialArmor`-like calls check whether answers of several objects are added up; windows are drawn in front of item icons (depth); no chunk loading, no work per tick when nothing happens, icons registered on every reload, items never lost or doubled when a window closes, a block breaks or a chunk unloads. An effect or button that is shown but does nothing is a bug. Keep changes to shared files small; other agents work at the same time.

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